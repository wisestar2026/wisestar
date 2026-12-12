package cn.wisestar.server.impl;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.core.constant.TagCategoryEnum;
import cn.wisestar.server.core.uitls.ContextHelper;
import cn.wisestar.server.core.uitls.EnglishDifficultyUtil;
import cn.wisestar.server.core.uitls.SecurityContextUtils;
import cn.wisestar.server.domain.dto.*;
import cn.wisestar.server.domain.dto.english.EnglishRecalibrateResultView;
import cn.wisestar.server.domain.mapper.TemplateViewMapper;
import cn.wisestar.server.domain.model.Chapter;
import cn.wisestar.server.domain.model.Repo;
import cn.wisestar.server.domain.model.Subject;
import cn.wisestar.server.domain.model.Tag;
import cn.wisestar.server.domain.model.Template;
import cn.wisestar.server.domain.model.UserBook;
import cn.wisestar.server.mapper.ChapterMapper;
import cn.wisestar.server.mapper.SubjectMapper;
import cn.wisestar.server.mapper.TagMapper;
import cn.wisestar.server.mapper.TemplateMapper;
import cn.wisestar.server.service.BaseService;
import cn.wisestar.server.service.TemplateService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import javax.validation.ValidationException;
import java.util.*;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.isNotEmpty;
import static org.springframework.util.StringUtils.hasText;

/**
 * 题目模板（Template）业务实现：题目 CRUD、四维筛选（学科/章节/知识点/难度）、
 * 分类/标签查询与错题本信息回填。
 *
 * 【类职责】
 * 1. 题目 CRUD：listTemplate 分页四维筛选、addTemplate/batchAddTemplate/updateTemplate/
 *    batchUpdateTemplate/deleteTemplate、getTemplate 详情（含错题本信息）、
 *    selectTemplate 按题库分组选择题目、listTemplateCategories 分类列表、getTags 标签集合
 * 2. 与题库（Repo）联动：题目挂在题库下（repoId），题库导出/批量导入委托本服务操作题目
 *
 * 【被谁调用】
 * - Controller：TemplateController（模板广场/题目管理）
 * - 业务层：RepoServiceImpl（批量添加/删除/导出题目、随机抽题 pickQuestionFromRepo）、
 *   UserBookServiceImpl/错题本相关（间接）
 *
 * 【依赖什么】
 * - TemplateMapper（BaseMapper CRUD）、TemplateViewMapper（MapStruct 转换）、
 *   RepoServiceImpl（selectTemplate 取题库列表，注意循环依赖用 ContextHelper 取 Bean）、
 *   UserBookServiceImpl（getTemplate 回填错题本 note/correctTimes/wrongTimes）
 *
 * 【核心数据流】
 * 管理端/模板广场 → TemplateController → TemplateServiceImpl → TemplateMapper（t_template）
 * → 列表/详情/标签/分类返回；出卷时题目经 RepoServiceImpl.pickQuestionFromRepo 转 SurveySchema。
 *
 * @author javahuang
 * @date 2021/9/23
 */
@Service
@Transactional
@RequiredArgsConstructor
public class TemplateServiceImpl extends BaseService<TemplateMapper, Template> implements TemplateService {

    /**
     * 多项填空题单题最大空位数：与题库导入/导出标准模板（正确答案1~12）保持一致。
     */
    private static final int MAX_BLANK_COUNT = 12;

    /**
     * 允许的题目难度取值：与前端下拉、难度筛选保持一致。
     */
    private static final Set<String> DIFFICULTY_LEVELS = Set.of("easy", "medium", "hard");

    /**
     * 知识点解析用的 JSON 解析器（线程安全，可复用）。
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /**
     * MapStruct 转换器：Template ↔ TemplateView ↔ TemplateRequest。
     */
    private final TemplateViewMapper templateViewMapper;

    /**
     * 标签表 Mapper：查询题目模板标签集合（题目管理页「按标签筛选」下拉选项）。
     */
    private final TagMapper tagMapper;

    /**
     * 学科 Mapper：筛选下拉选项按学科名称取学科 id。
     */
    private final SubjectMapper subjectMapper;

    /**
     * 章节 Mapper：筛选下拉选项的年级/学期/章节来源。
     */
    private final ChapterMapper chapterMapper;

    /**
     * 错题本服务：getTemplate 时回填当前用户对该题的错题信息（@Lazy 延迟注入，
     * 避免与 RepoServiceImpl 等形成构造器循环依赖）。
     */
    @Resource
    @Lazy
    private UserBookServiceImpl userBookService;

    /**
     * 分页查询题目模板列表（四维筛选：学科 subject / 章节 chapter / 知识点 knowledgePoint /
     * 难度 difficulty）。
     *
     * 【筛选条件说明】
     * - name 模糊、questionType（为空时排除 Survey 普通问卷题，默认只查考试题型）、
     *   category 分类、repoId 题库、mode 模式；
     * - 四维筛选：subject/chapter/difficulty 精确等值；knowledgePoint 用 like
     *   （因存储为 JSON 数组字符串，只能做包含匹配）；
     * - hasImage 图片筛选：配图存于 template JSON 的 attribute.examImages，
     *   true 时 template 文本包含 examImages，false 时取反（含 template 为空）；
     * - tag 标签：t_tag 表 exists 子查询（IN 匹配）；
     * - shared 权限：shared=0 只查本人；shared=null 且未指定 repoId 时也只查本人；
     *   排序按 priority 升序（值越小越靠前）。
     *
     * @param query 查询条件
     * @return 分页的 TemplateView 列表
     * @implNote 调用链：TemplateController.listTemplate → listTemplate → TemplateMapper 分页
     * → TemplateViewMapper.toView 转换。四维筛选同时被 AI 自习室"按知识点出题"场景使用。
     */
    @Override
    public PaginationResponse<TemplateView> listTemplate(TemplateQuery query) {
        String currentUserId = Boolean.TRUE.equals(query.getUnscoped()) ? null : SecurityContextUtils.getUserId();
        LambdaQueryWrapper<Template> wrapper = Wrappers.<Template>lambdaQuery()
                .like(isNotEmpty(query.getName()), Template::getName, query.getName())
                .eq(query.getQuestionType() != null, Template::getQuestionType, query.getQuestionType())
                // 默认查询额是普通题型
                .ne(query.getQuestionType() == null, Template::getQuestionType, SurveySchema.QuestionType.Survey)
                .in(!query.getCategories().isEmpty(), Template::getCategory, query.getCategories())
                .eq(query.getRepoId() != null, Template::getRepoId, query.getRepoId())
                .eq(query.getMode() != null, Template::getMode, query.getMode())
                .eq(query.getSubject() != null, Template::getSubject, query.getSubject())
                .eq(query.getChapter() != null, Template::getChapter, query.getChapter())
                .eq(query.getSection() != null, Template::getSection, query.getSection())
                .eq(query.getDifficulty() != null, Template::getDifficulty, query.getDifficulty())
                // 年级：题目顶层 grade 为空时回退按章节结构的年级判定（数学题多无顶层年级）
                .and(hasText(query.getGrade()), w -> w.eq(Template::getGrade, query.getGrade())
                        .or().apply("exists (select 1 from t_chapter c where c.is_deleted = 0"
                                + " and c.name = t_template.chapter and c.grade = {0})", query.getGrade()))
                .like(query.getKnowledgePoint() != null, Template::getKnowledgePoint, query.getKnowledgePoint())
                // 图片筛选：配图存于 template JSON 的 attribute.examImages，用文本包含匹配
                .apply(Boolean.TRUE.equals(query.getHasImage()), "template like {0}", "%\"examImages\"%")
                .apply(Boolean.FALSE.equals(query.getHasImage()), "(template is null or template not like {0})", "%\"examImages\"%")
                .exists(!query.getTag().isEmpty(),
                        String.format("select 1 from t_tag t where t.entity_id = t_template.id and t.name in (%s)",
                                query.getTag().stream().map(x -> "'" + x + "'").collect(Collectors.joining(","))))
                .eq(query.getShared() != null, Template::getShared, query.getShared())
                .eq(!Boolean.TRUE.equals(query.getUnscoped()) && query.getShared() != null && query.getShared() == 0,
                        Template::getCreateBy, currentUserId)
                .eq(!Boolean.TRUE.equals(query.getUnscoped()) && query.getShared() == null
                        && query.getRepoId() == null, Template::getCreateBy, currentUserId)
                .orderByAsc(Template::getPriority);
        // 册别：题目表无 term 列，按题目章节名称关联知识结构章节表的 term 判定
        applyTermFilter(wrapper, query);
        Page<Template> templatePage = pageByQuery(query, wrapper);
        return new PaginationResponse<>(templatePage.getTotal(),
                templatePage.getRecords().stream().map(templateViewMapper::toView).collect(Collectors.toList()));
    }

    /**
     * 追加册别（学期）筛选：题目章节名匹配章节结构，且学期以 上/下 开头（兼容 上/上册）。
     *
     * @param wrapper 题目查询条件
     * @param query   查询参数（term 必填，subject/grade 可选用于消歧）
     */
    private void applyTermFilter(LambdaQueryWrapper<Template> wrapper, TemplateQuery query) {
        String term = normalizeTerm(query.getTerm());
        if (term == null) {
            return;
        }
        StringBuilder sql = new StringBuilder("exists (select 1 from t_chapter c"
                + " join t_subject s on s.id = c.subject_id where c.is_deleted = 0"
                + " and c.name = t_template.chapter and c.term like {0}");
        List<Object> args = new ArrayList<>();
        args.add("上册".equals(term) ? "上%" : "下%");
        if (hasText(query.getSubject())) {
            sql.append(" and s.name = {").append(args.size()).append("}");
            args.add(query.getSubject().trim());
        }
        if (hasText(query.getGrade())) {
            sql.append(" and c.grade = {").append(args.size()).append("}");
            args.add(query.getGrade().trim());
        }
        sql.append(")");
        wrapper.apply(sql.toString(), args.toArray());
    }

    /**
     * 归一化册别：上/上册 → 上册，下/下册 → 下册，其余返回 null。
     *
     * @param term 原始册别
     * @return 归一化后的册别
     */
    private String normalizeTerm(String term) {
        if (!hasText(term)) {
            return null;
        }
        String value = term.trim();
        if (value.startsWith("上")) {
            return "上册";
        }
        if (value.startsWith("下")) {
            return "下册";
        }
        return null;
    }

    @Override
    public TemplateFilterOptionsView listFilterOptions(TemplateQuery query) {
        TemplateFilterOptionsView view = new TemplateFilterOptionsView();
        String subjectName = trimToNull(query.getSubject());
        String grade = trimToNull(query.getGrade());
        String term = normalizeTerm(query.getTerm());
        String chapter = trimToNull(query.getChapter());
        String section = trimToNull(query.getSection());

        // 学科：题库中已存在的学科，按学科表排序字段输出
        List<String> existingSubjects = selectStrings(baseMapper, templateScope(null)
                .select("distinct subject").isNotNull("subject").ne("subject", ""));
        List<String> orderedSubjects = subjectMapper.selectList(Wrappers.<Subject>lambdaQuery()
                        .orderByAsc(Subject::getSort)).stream().map(Subject::getName)
                .filter(existingSubjects::contains).distinct().collect(Collectors.toList());
        existingSubjects.stream().filter(name -> !orderedSubjects.contains(name)).forEach(orderedSubjects::add);
        view.setSubjects(orderedSubjects);
        if (subjectName != null && !existingSubjects.contains(subjectName)) {
            return view;
        }

        String subjectId = resolveSubjectId(subjectName);
        if (subjectName != null && subjectId == null) {
            return view;
        }

        // 题库中已有题目的章节（限定学科）
        List<String> subjectChapters = selectStrings(baseMapper, templateScope(subjectName)
                .select("distinct chapter").isNotNull("chapter").ne("chapter", "").orderByAsc("chapter"));
        if (subjectChapters.isEmpty()) {
            return view;
        }

        // 章节结构元数据：同一章节名可能对应多个年级/学期
        Map<String, List<Chapter>> chapterMeta = chapterMapper.selectList(Wrappers.<Chapter>query()
                        .eq("is_deleted", 0).in("name", subjectChapters)
                        .eq(subjectId != null, "subject_id", subjectId)).stream()
                .collect(Collectors.groupingBy(Chapter::getName));

        // 年级：仅保留有题目的章节对应年级，并随册别联动
        view.setGrades(sortGrades(chapterMeta.values().stream().flatMap(List::stream)
                .filter(c -> term == null || termMatches(c.getTerm(), term))
                .map(Chapter::getGrade).filter(Objects::nonNull).distinct().collect(Collectors.toList())));

        // 学期：仅保留有题目的章节对应学期，并随年级联动，统一 上册/下册
        view.setTerms(chapterMeta.values().stream().flatMap(List::stream)
                .filter(c -> grade == null || grade.equals(c.getGrade()))
                .map(c -> normalizeTerm(c.getTerm())).filter(Objects::nonNull)
                .distinct().sorted().collect(Collectors.toList()));

        // 章节：按学科/年级/学期联动，且题库中确有题目
        List<String> chapterOptions = subjectChapters.stream().filter(name -> {
            List<Chapter> entries = chapterMeta.get(name);
            if (grade == null && term == null) {
                return true;
            }
            if (entries == null) {
                return false;
            }
            return entries.stream().anyMatch(c -> (grade == null || grade.equals(c.getGrade()))
                    && (term == null || termMatches(c.getTerm(), term)));
        }).collect(Collectors.toList());
        if (chapter != null) {
            chapterOptions = chapterOptions.stream().filter(chapter::equals).collect(Collectors.toList());
        }
        view.setChapters(chapterOptions);
        if (chapterOptions.isEmpty()) {
            return view;
        }

        // 小节：题库中已存在的小节（限定当前章节范围）
        view.setSections(selectStrings(baseMapper, templateScope(subjectName)
                .in("chapter", chapterOptions)
                .select("distinct section").isNotNull("section").ne("section", "").orderByAsc("section")));

        // 知识点：解析题目 knowledge_point JSON 数组列后去重
        QueryWrapper<Template> knowledgeWrapper = templateScope(subjectName)
                .in("chapter", chapterOptions)
                .select("distinct knowledge_point").isNotNull("knowledge_point");
        if (section != null) {
            knowledgeWrapper.eq("section", section);
        }
        view.setKnowledgePoints(parseKnowledgePoints(selectStrings(baseMapper, knowledgeWrapper)));
        return view;
    }

    /**
     * 题目查询基础条件：未删除，可选学科。
     *
     * @param subjectName 学科名称
     * @return 查询条件
     */
    private QueryWrapper<Template> templateScope(String subjectName) {
        QueryWrapper<Template> wrapper = Wrappers.query();
        wrapper.eq("is_deleted", 0);
        if (subjectName != null) {
            wrapper.eq("subject", subjectName);
        }
        return wrapper;
    }

    /**
     * 判断章节结构的学期是否命中目标册别。
     *
     * @param chapterTerm 章节 term（上/上册/下/下册）
     * @param term        归一化册别
     * @return 是否命中
     */
    private boolean termMatches(String chapterTerm, String term) {
        return term.equals(normalizeTerm(chapterTerm));
    }

    /**
     * 解析 knowledge_point JSON 数组列为去重知识点名称。
     *
     * @param rawValues 原始 JSON 文本列表
     * @return 去重排序后的知识点名称
     */
    private List<String> parseKnowledgePoints(List<String> rawValues) {
        Set<String> values = new TreeSet<>();
        for (String raw : rawValues) {
            if (!hasText(raw)) {
                continue;
            }
            try {
                JsonNode node = OBJECT_MAPPER.readTree(raw);
                if (node.isArray()) {
                    node.forEach(item -> {
                        if (item != null && hasText(item.asText())) {
                            values.add(item.asText().trim());
                        }
                    });
                } else if (node.isTextual() && hasText(node.asText())) {
                    values.add(node.asText().trim());
                }
            } catch (Exception ignored) {
                // 非 JSON 文本按原值兜底
                values.add(raw.trim());
            }
        }
        return new ArrayList<>(values);
    }

    /**
     * 按名称解析学科 id（学科名在题库与知识结构中保持一致）。
     *
     * @param subjectName 学科名称
     * @return 学科 id；未传学科返回 null
     */
    private String resolveSubjectId(String subjectName) {
        if (subjectName == null) {
            return null;
        }
        Subject subject = subjectMapper.selectOne(Wrappers.<Subject>lambdaQuery()
                .eq(Subject::getName, subjectName).last("limit 1"));
        return subject == null ? null : subject.getId();
    }

    /**
     * 查询去重后的单列字符串值。
     *
     * @param mapper  对应 Mapper
     * @param wrapper 查询条件（需已 select 目标列）
     * @param <M>     Mapper 类型
     * @param <T>     实体类型
     * @return 去重字符串列表（保持查询排序）
     */
    private <M extends BaseMapper<T>, T> List<String> selectStrings(M mapper, QueryWrapper<T> wrapper) {
        return mapper.selectObjs(wrapper).stream().filter(Objects::nonNull)
                .map(String::valueOf).distinct().collect(Collectors.toList());
    }

    /**
     * 年级按 一~九 中文数字顺序排序。
     *
     * @param grades 年级列表
     * @return 排序后的年级列表
     */
    private List<String> sortGrades(List<String> grades) {
        String order = "一二三四五六七八九";
        return grades.stream().sorted(Comparator.comparingInt(value -> {
            int index = value.isEmpty() ? -1 : order.indexOf(value.charAt(0));
            return index < 0 ? order.length() : index;
        })).collect(Collectors.toList());
    }

    /**
     * 去除首尾空白；空串返回 null。
     *
     * @param value 原始值
     * @return 处理后的值
     */
    private String trimToNull(String value) {
        return hasText(value) ? value.trim() : null;
    }

    /**
     * 新增单个题目模板。
     *
     * @param request 模板请求（含完整题目 JSON template）
     * @return 新模板 ID
     * @implNote 被 TemplateController.addTemplate 调用；id 由 BaseModel 雪花算法生成。
     */
    @Override
    public String addTemplate(TemplateRequest request) {
        validateMultipleBlank(request);
        Template template = templateViewMapper.fromRequest(request);
        save(template);
        return template.getId();
    }

    /**
     * 批量新增题目模板。
     *
     * @param templateRequests 模板请求列表
     * @implNote 被 RepoServiceImpl.batchAddRepoTemplate（Excel 导入新增分支）调用。
     */
    @Override
    public void batchAddTemplate(List<TemplateRequest> templateRequests) {
        saveBatch(templateViewMapper.fromRequest(templateRequests));
    }

    /**
     * 批量更新题目模板。
     *
     * @param templateRequests 模板请求列表
     * @implNote 被 RepoServiceImpl.batchAddRepoTemplate（Excel 导入更新分支）调用。
     */
    @Override
    public void batchUpdateTemplate(List<TemplateRequest> templateRequests) {
        updateBatchById(templateViewMapper.fromRequest(templateRequests));
    }

    /**
     * 更新单个题目模板。
     *
     * @param request 模板请求（须含 id）
     * @implNote 被 TemplateController.updateTemplate 调用。
     */
    @Override
    public void updateTemplate(TemplateRequest request) {
        validateMultipleBlank(request);
        updateById(templateViewMapper.fromRequest(request));
    }

    /**
     * 校验多项填空题的空位数量不超过 {@link #MAX_BLANK_COUNT}。
     *
     * @param request 模板请求
     * @throws javax.validation.ValidationException 空位数量超过上限时抛出，由
     *         GlobalExceptionHandler 统一转为错误响应
     * @implNote 与题库导入/导出标准模板（正确答案1~12）保持一致；批量导入在
     *         RepoServiceImpl.parseStandardQuestions 中已先行校验。
     */
    private void validateMultipleBlank(TemplateRequest request) {
        if (request == null || request.getQuestionType() != SurveySchema.QuestionType.MultipleBlank
                || request.getTemplate() == null) {
            return;
        }
        List<SurveySchema> children = request.getTemplate().getChildren();
        int blankCount = children == null ? 0 : children.size();
        if (blankCount > MAX_BLANK_COUNT) {
            throw new ValidationException("多项填空题最多支持 " + MAX_BLANK_COUNT + " 个空");
        }
    }

    /**
     * 删除题目模板（批量逻辑删除）。
     *
     * @param request 含 ids 列表
     * @implNote 被 TemplateController.deleteTemplate 调用。
     */
    @Override
    public void deleteTemplate(TemplateRequest request) {
        removeBatchByIds(request.getIds());
    }

    /**
     * 按题库分组选择题目（出卷界面按题库浏览题目）。
     *
     * @param request 含 mode（问卷/考试模式），题库范围：共享 OR 本人创建
     * @return Map<题库名称, 该题库下题目列表>（保持题库顺序）
     * @implNote 通过 ContextHelper.getBean 取 RepoServiceImpl（本类与 RepoServiceImpl
     * 互相引用，避免构造器循环依赖）。
     */
    @Override
    public Map<String, List<TemplateView>> selectTemplate(SelectTemplateRequest request) {
        RepoServiceImpl repoService = ContextHelper.getBean(RepoServiceImpl.class);
        List<Repo> repos = repoService.list(Wrappers.<Repo>lambdaQuery().eq(Repo::getMode, request.getMode().name())
                .and(x -> x.eq(Repo::getShared, 1).or(y -> y.eq(Repo::getCreateBy, SecurityContextUtils.getUserId()))));
        Map<String, List<TemplateView>> result = new LinkedHashMap<>();
        repos.forEach(repo -> {
            List<TemplateView> templateViews = templateViewMapper
                    .toView(list(Wrappers.<Template>lambdaQuery().eq(Template::getRepoId, repo.getId())));
            result.put(repo.getName(), templateViews);
        });
        return result;
    }

    /**
     * 查询模板分类集合（模板广场分类导航）。
     *
     * @param query 含名称模糊、shared、questionType 条件
     * @return 去重后的分类名集合
     * @implNote 用 QueryWrapper 原生 SQL select DISTINCT category 查询。
     */
    public Set<String> listTemplateCategories(CategoryQuery query) {
        QueryWrapper<Template> queryWrapper = new QueryWrapper<>();
        queryWrapper.select("DISTINCT category");
        queryWrapper.like(hasText(query.getName()), "category", query.getName());
        queryWrapper.eq("shared", query.getShared());
        queryWrapper.eq("question_type", query.getQuestionType());
        return list(queryWrapper).stream().filter(x -> x != null).map(x -> x.getCategory()).collect(Collectors.toSet());
    }

    /**
     * 查询模板标签集合（问卷题模板广场标签筛选）。
     *
     * @param query 含 shared 与共享归属条件
     * @return 去重后的标签集合
     * @implNote 仅查询 questionType=Survey（问卷题）的模板，聚合其 tag 数组。
     */
    @Override
    public Set<String> getTags(TagQuery query) {
        Set<String> tags = new HashSet<>();
        list(Wrappers.<Template>lambdaQuery().select(Template::getTag)
                .eq(Template::getQuestionType, SurveySchema.QuestionType.Survey)
                .eq(query.getShared() == 0, Template::getCreateBy, SecurityContextUtils.getUserId())
                .eq(Template::getShared, query.getShared())).forEach(x -> {
            if (x.getTag() != null) {
                tags.addAll(Arrays.asList(x.getTag()));
            }
        });
        return tags;
    }

    /**
     * 查询题目模板的全部标签（题目管理页「按标签筛选」下拉选项）。
     *
     * @return 去重后的模板标签集合（按字典序）
     * @implNote 数据源为 t_tag 且 category=template，与 listTemplate 的 tag 过滤一致
     * （该过滤通过 t_tag exists 子查询实现），保证下拉选项都能筛到题目。
     */
    @Override
    public Set<String> listTemplateTags() {
        Set<String> tags = new TreeSet<>();
        tagMapper.selectList(Wrappers.<Tag>lambdaQuery()
                .select(Tag::getName)
                .eq(Tag::getCategory, TagCategoryEnum.template.name())).forEach(t -> {
                    if (hasText(t.getName())) {
                        tags.add(t.getName());
                    }
                });
        return tags;
    }

    @Override
    public EnglishRecalibrateResultView recalibrateEnglishDifficulty() {
        EnglishRecalibrateResultView summary = new EnglishRecalibrateResultView();
        List<Template> templates = list(Wrappers.<Template>lambdaQuery().eq(Template::getSubject, "英语"));
        for (Template template : templates) {
            try {
                if (isBlankEnglishContent(template)) {
                    // 缺少英文题干与答案的题目无法评分，跳过并计数，便于管理端排查
                    summary.setSkipped(summary.getSkipped() + 1);
                    continue;
                }
                String level = englishDifficulty(template);
                boolean changed = !level.equals(template.getDifficulty());
                SurveySchema schema = template.getTemplate();
                if (schema != null && schema.getAttribute() != null
                        && !level.equals(schema.getAttribute().getDifficulty())) {
                    schema.getAttribute().setDifficulty(level);
                    template.setTemplate(schema);
                    changed = true;
                }
                if (changed) {
                    template.setDifficulty(level);
                    updateById(template);
                }
                summary.setUpdated(summary.getUpdated() + 1);
            } catch (Exception e) {
                summary.setFailed(summary.getFailed() + 1);
                log.warn("英语题目难度重算失败 template=" + template.getId() + " " + e.getMessage());
            }
        }
        log.debug("英语题目难度重算完成 updated=" + summary.getUpdated() + " skipped=" + summary.getSkipped()
                + " failed=" + summary.getFailed());
        return summary;
    }

    @Override
    public TemplateDifficultyBatchView batchUpdateDifficulty(TemplateDifficultyBatchRequest request) {
        TemplateDifficultyBatchView result = new TemplateDifficultyBatchView();
        if (request == null || request.getIds() == null || request.getIds().isEmpty()) {
            throw new ValidationException("请先选择要调整的题目");
        }
        String difficulty = request.getDifficulty();
        if (!DIFFICULTY_LEVELS.contains(difficulty)) {
            throw new ValidationException("难度只能是 easy / medium / hard");
        }
        for (String id : request.getIds()) {
            try {
                Template template = getById(id);
                if (template == null) {
                    result.setFailed(result.getFailed() + 1);
                    continue;
                }
                template.setDifficulty(difficulty);
                // 同步入卷快照，保证题目转入问卷时难度与列表筛选一致
                SurveySchema schema = template.getTemplate();
                if (schema != null && schema.getAttribute() != null) {
                    schema.getAttribute().setDifficulty(difficulty);
                    template.setTemplate(schema);
                }
                updateById(template);
                result.setUpdated(result.getUpdated() + 1);
            } catch (Exception e) {
                result.setFailed(result.getFailed() + 1);
                log.warn("批量调整题目难度失败 template=" + id + " " + e.getMessage());
            }
        }
        log.debug("批量调整题目难度完成 difficulty=" + difficulty + " updated=" + result.getUpdated()
                + " failed=" + result.getFailed());
        return result;
    }

    /** 题干、答案与选项都没有英文内容时视为缺少标签，无法评分 */
    private boolean isBlankEnglishContent(Template template) {
        if (EnglishDifficultyUtil.words(template.getName()).isEmpty()) {
            return true;
        }
        SurveySchema schema = template.getTemplate();
        if (schema == null) {
            return false;
        }
        if (schema.getAttribute() != null && !EnglishDifficultyUtil
                .words(schema.getAttribute().getExamCorrectAnswer()).isEmpty()) {
            return false;
        }
        if (schema.getChildren() != null) {
            for (SurveySchema child : schema.getChildren()) {
                if (!EnglishDifficultyUtil.words(child.getTitle()).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 英语题目难度：识别类按选项与英文内容判断，产出类按答案词数、空位数与句子复杂度叠加。
     * 统一委托 {@link EnglishDifficultyUtil}，与句子内容包、融合题保持同一口径。
     */
    private String englishDifficulty(Template template) {
        SurveySchema schema = template.getTemplate();
        SurveySchema.QuestionType type = schema == null ? null : schema.getType();
        String answer = schema == null || schema.getAttribute() == null ? null
                : schema.getAttribute().getExamCorrectAnswer();
        Set<String> correct = new HashSet<>();
        if (answer != null) {
            for (String part : answer.split("[^A-Za-z]+")) {
                if (part.length() > 0) {
                    correct.add(part.toLowerCase(Locale.ROOT));
                }
            }
        }
        List<String> options = new ArrayList<>();
        List<String> correctOptions = new ArrayList<>();
        if (schema != null && schema.getChildren() != null) {
            for (SurveySchema child : schema.getChildren()) {
                if (isNotEmpty(child.getTitle())) {
                    options.add(child.getTitle());
                    if (child.getId() != null && correct.contains(child.getId().toLowerCase(Locale.ROOT))) {
                        correctOptions.add(child.getTitle());
                    }
                }
            }
        }
        Integer blankCount = schema == null || schema.getAttribute() == null ? null
                : schema.getAttribute().getBlankCount();
        int blanks = blankCount != null && blankCount > 0 ? blankCount
                : EnglishDifficultyUtil.countBlanks(template.getName());
        EnglishDifficultyUtil.Result result = EnglishDifficultyUtil.evaluate(template.getName(), answer,
                template.getGrade(), demandOf(type), blanks, options, String.join(" ", correctOptions));
        return result.getLabel();
    }

    private EnglishDifficultyUtil.Demand demandOf(SurveySchema.QuestionType type) {
        if (type == SurveySchema.QuestionType.FillBlank
                || type == SurveySchema.QuestionType.MultipleBlank) {
            return EnglishDifficultyUtil.Demand.CUED;
        }
        if (type == SurveySchema.QuestionType.Textarea) {
            return EnglishDifficultyUtil.Demand.FULL;
        }
        return EnglishDifficultyUtil.Demand.RECOGNITION;
    }

    /**
     * 查询单个题目模板详情（含当前用户的错题本信息回填）。
     *
     * @param query 含 id
     * @return 模板视图；若当前用户在该题上有错题本记录，则回填 note/correctTimes/wrongTimes
     * @implNote 调用链：TemplateController.getTemplate → getTemplate →
     * getById + userBookService 按 templateId+createBy 查错题本。
     */
    @Override
    public TemplateView getTemplate(TemplateQuery query) {
        Template template = this.getById(query.getId());
        TemplateView templateView = templateViewMapper.toView(template);
        SurveySchema schema = template.getTemplate();
        schema.setId(query.getId());

        UserBook userBook = userBookService.getOne(Wrappers.<UserBook>lambdaQuery().eq(UserBook::getTemplateId, query.getId())
                .eq(UserBook::getCreateBy, SecurityContextUtils.getUserId()));
        if (userBook != null) {
            templateView.setNote(userBook.getNote());
            templateView.setCorrectTimes(userBook.getCorrectTimes());
            templateView.setWrongTimes(userBook.getWrongTimes());
        }
        return templateView;
    }
}
