package cn.wisestar.research.paper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.exam.ExamStatus;
import cn.wisestar.research.exam.ResearchExamPaper;
import cn.wisestar.research.exam.ResearchExamPaperMapper;
import cn.wisestar.research.exam.ResearchExamQuestion;
import cn.wisestar.research.exam.ResearchExamQuestionMapper;
import cn.wisestar.research.exam.dto.KpRef;
import cn.wisestar.research.paper.dto.PaperDetailView;
import cn.wisestar.research.paper.dto.PaperFromTemplateRequest;
import cn.wisestar.research.paper.dto.PaperItemRequest;
import cn.wisestar.research.paper.dto.PaperItemUpdateRequest;
import cn.wisestar.research.paper.dto.PaperItemView;
import cn.wisestar.research.paper.dto.PaperReorderRequest;
import cn.wisestar.research.paper.dto.PaperSaveRequest;
import cn.wisestar.research.paper.dto.PaperView;
import cn.wisestar.research.paper.dto.QuestionBankView;
import cn.wisestar.research.paper.dto.QuestionSnapshot;
import cn.wisestar.research.remote.RemoteResearchClient;
import cn.wisestar.research.remote.dto.RemoteOptionView;
import cn.wisestar.research.remote.dto.RemotePageView;
import cn.wisestar.research.remote.dto.RemoteQuestionView;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaperService {

	private static final TypeReference<List<KpRef>> KP_REF_TYPE = new TypeReference<>() {
	};

	private static final String STUDENT_VIEW = "STUDENT";

	private static final String TEACHER_VIEW = "TEACHER";

	private final ResearchPaperMapper paperMapper;

	private final ResearchPaperQuestionMapper itemMapper;

	private final ResearchExamPaperMapper examPaperMapper;

	private final ResearchExamQuestionMapper examQuestionMapper;

	private final RemoteResearchClient remoteClient;

	private final ObjectMapper objectMapper;

	public PageResult<PaperView> list(long current, long pageSize, String semester, String grade, String subject,
			String keyword, boolean template) {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchPaper> wrapper = Wrappers.lambdaQuery();
		if (!user.role().seesAllData()) {
			wrapper.eq(ResearchPaper::getCreateBy, user.id());
		}
		wrapper.eq(ResearchPaper::getIsTemplate, template ? 1 : 0)
				.eq(StringUtils.hasText(semester), ResearchPaper::getSemester, semester)
				.eq(StringUtils.hasText(grade), ResearchPaper::getGrade, grade)
				.eq(StringUtils.hasText(subject), ResearchPaper::getSubject, subject)
				.like(StringUtils.hasText(keyword), ResearchPaper::getName, keyword)
				.orderByDesc(ResearchPaper::getUpdateAt);
		return page(wrapper, current, pageSize);
	}

	public PageResult<PaperView> templates(long current, long pageSize, String grade, String subject, String keyword) {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchPaper> wrapper = Wrappers.lambdaQuery();
		if (!user.role().seesAllData()) {
			wrapper.eq(ResearchPaper::getCreateBy, user.id());
		}
		wrapper.eq(ResearchPaper::getIsTemplate, 1)
				.eq(StringUtils.hasText(grade), ResearchPaper::getGrade, grade)
				.eq(StringUtils.hasText(subject), ResearchPaper::getSubject, subject)
				.and(StringUtils.hasText(keyword), w -> w.like(ResearchPaper::getTemplateName, keyword).or()
						.like(ResearchPaper::getName, keyword))
				.orderByDesc(ResearchPaper::getUpdateAt);
		return page(wrapper, current, pageSize);
	}

	private PageResult<PaperView> page(LambdaQueryWrapper<ResearchPaper> wrapper, long current, long pageSize) {
		Page<ResearchPaper> page = paperMapper.selectPage(new Page<>(current, pageSize), wrapper);
		Map<String, Integer> counts = questionCounts(page.getRecords().stream().map(ResearchPaper::getId).toList());
		List<PaperView> list = page.getRecords().stream()
				.map(p -> PaperView.of(p, counts.getOrDefault(p.getId(), 0))).toList();
		return new PageResult<>(page.getTotal(), list, page.getCurrent(), page.getSize());
	}

	public PaperDetailView detail(String id) {
		ResearchPaper paper = requireAccessible(id);
		List<PaperItemView> items = itemsOf(id);
		return new PaperDetailView(PaperView.of(paper, items.size()), items);
	}

	public ResearchPaper requireAccessible(String id) {
		CurrentUser user = UserContext.require();
		ResearchPaper paper = paperMapper.selectById(id);
		if (paper == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "试卷不存在或已删除");
		}
		if (!user.role().seesAllData() && !user.id().equals(paper.getCreateBy())) {
			throw new BizException(HttpStatus.FORBIDDEN, "无权查看该试卷");
		}
		return paper;
	}

	@Transactional
	public PaperDetailView create(PaperSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchPaper paper = new ResearchPaper();
		apply(paper, request);
		paper.setIsTemplate(0);
		paper.setOwnerName(user.name());
		paperMapper.insert(paper);
		replaceItems(paper.getId(), request.items());
		recomputeTotal(paper.getId());
		return detail(paper.getId());
	}

	@Transactional
	public PaperDetailView update(String id, PaperSaveRequest request) {
		ResearchPaper paper = requireAccessible(id);
		apply(paper, request);
		paperMapper.updateById(paper);
		replaceItems(id, request.items());
		recomputeTotal(id);
		return detail(id);
	}

	@Transactional
	public void delete(String id) {
		requireAccessible(id);
		paperMapper.deleteById(id);
		itemMapper.delete(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
				.eq(ResearchPaperQuestion::getPaperId, id));
	}

	@Transactional
	public PaperDetailView addItems(String id, List<PaperItemRequest> requests) {
		requireAccessible(id);
		int start = itemsOf(id).size();
		insertItems(id, requests, start);
		recomputeTotal(id);
		return detail(id);
	}

	@Transactional
	public PaperDetailView updateItem(String id, String itemId, PaperItemUpdateRequest request) {
		requireAccessible(id);
		ResearchPaperQuestion item = requireItem(id, itemId);
		if (request.score() != null) {
			item.setScore(request.score());
		}
		if (request.snapshot() != null) {
			item.setQuestionSnapshot(writeJson(request.snapshot()));
		}
		itemMapper.updateById(item);
		recomputeTotal(id);
		return detail(id);
	}

	@Transactional
	public PaperDetailView deleteItem(String id, String itemId) {
		requireAccessible(id);
		requireItem(id, itemId);
		itemMapper.deleteById(itemId);
		resequence(id);
		recomputeTotal(id);
		return detail(id);
	}

	@Transactional
	public PaperDetailView reorder(String id, PaperReorderRequest request) {
		requireAccessible(id);
		List<PaperItemView> existing = itemsOf(id);
		Set<String> existingIds = existing.stream().map(PaperItemView::id).collect(Collectors.toSet());
		Set<String> incoming = new HashSet<>(request.itemIds());
		if (existingIds.size() != incoming.size() || !existingIds.equals(incoming)) {
			throw new BizException("题目顺序与当前试卷不一致，请刷新后重试");
		}
		int sort = 1;
		for (String itemId : request.itemIds()) {
			ResearchPaperQuestion item = requireItem(id, itemId);
			item.setSortNo(sort++);
			itemMapper.updateById(item);
		}
		return detail(id);
	}

	public PaperDetailView preview(String id, String view) {
		PaperDetailView detail = detail(id);
		if (!TEACHER_VIEW.equalsIgnoreCase(view)) {
			List<PaperItemView> masked = detail.items().stream()
					.map(item -> new PaperItemView(item.id(), item.sortNo(), item.sourceType(), item.sourceId(),
							item.score(), item.snapshot() == null ? null : item.snapshot().withoutAnswer()))
					.toList();
			return new PaperDetailView(detail.paper(), masked);
		}
		return detail;
	}

	@Transactional
	public PaperView saveTemplate(String id, String templateName) {
		CurrentUser user = UserContext.require();
		ResearchPaper source = requireAccessible(id);
		ResearchPaper template = new ResearchPaper();
		template.setName(source.getName());
		template.setSemester(source.getSemester());
		template.setGrade(source.getGrade());
		template.setSubject(source.getSubject());
		template.setTotalScore(source.getTotalScore());
		template.setDuration(source.getDuration());
		template.setAuthor(source.getAuthor());
		template.setRemark(source.getRemark());
		template.setViewType(source.getViewType());
		template.setIsTemplate(1);
		template.setTemplateName(templateName);
		template.setTemplateFrom(source.getId());
		template.setOwnerName(user.name());
		paperMapper.insert(template);
		copyItems(id, template.getId());
		recomputeTotal(template.getId());
		return PaperView.of(template, itemsOf(template.getId()).size());
	}

	@Transactional
	public PaperDetailView createFromTemplate(String templateId, PaperFromTemplateRequest request) {
		CurrentUser user = UserContext.require();
		ResearchPaper template = requireAccessible(templateId);
		if (template.getIsTemplate() == null || template.getIsTemplate() != 1) {
			throw new BizException("该记录不是试卷模板");
		}
		ResearchPaper paper = new ResearchPaper();
		paper.setName(request.name());
		paper.setSemester(StringUtils.hasText(request.semester()) ? request.semester() : template.getSemester());
		paper.setGrade(StringUtils.hasText(request.grade()) ? request.grade() : template.getGrade());
		paper.setSubject(StringUtils.hasText(request.subject()) ? request.subject() : template.getSubject());
		paper.setPlanId(request.planId());
		paper.setDuration(request.duration() == null ? template.getDuration() : request.duration());
		paper.setAuthor(request.author());
		paper.setRemark(request.remark());
		paper.setViewType(STUDENT_VIEW);
		paper.setIsTemplate(0);
		paper.setTemplateFrom(templateId);
		paper.setOwnerName(user.name());
		paperMapper.insert(paper);
		copyItems(templateId, paper.getId());
		recomputeTotal(paper.getId());
		return detail(paper.getId());
	}

	public PageResult<QuestionBankView> searchQuestions(long current, long pageSize, String semester, String grade,
			String subject, String type, String difficulty, String kp, String keyword) {
		LambdaQueryWrapper<ResearchExamPaper> paperWrapper = Wrappers.lambdaQuery();
		paperWrapper.eq(ResearchExamPaper::getStatus, ExamStatus.ARCHIVED)
				.eq(StringUtils.hasText(semester), ResearchExamPaper::getSemester, semester)
				.eq(StringUtils.hasText(grade), ResearchExamPaper::getGrade, grade)
				.eq(StringUtils.hasText(subject), ResearchExamPaper::getSubject, subject);
		List<ResearchExamPaper> papers = examPaperMapper.selectList(paperWrapper);
		if (papers.isEmpty()) {
			return new PageResult<>(0, List.of(), current, pageSize);
		}
		Map<String, ResearchExamPaper> paperMap = papers.stream()
				.collect(Collectors.toMap(ResearchExamPaper::getId, p -> p, (a, b) -> a, LinkedHashMap::new));
		LambdaQueryWrapper<ResearchExamQuestion> wrapper = Wrappers.lambdaQuery();
		wrapper.in(ResearchExamQuestion::getPaperId, paperMap.keySet())
				.eq(StringUtils.hasText(type), ResearchExamQuestion::getType, type)
				.eq(StringUtils.hasText(difficulty), ResearchExamQuestion::getDifficulty, difficulty)
				.like(StringUtils.hasText(keyword), ResearchExamQuestion::getStem, keyword)
				.like(StringUtils.hasText(kp), ResearchExamQuestion::getKpRefs, kp)
				.orderByDesc(ResearchExamQuestion::getPaperId)
				.orderByAsc(ResearchExamQuestion::getSortNo);
		Page<ResearchExamQuestion> page = examQuestionMapper.selectPage(new Page<>(current, pageSize), wrapper);
		List<QuestionBankView> list = page.getRecords().stream().map(q -> {
			ResearchExamPaper paper = paperMap.get(q.getPaperId());
			return new QuestionBankView(q.getId(), q.getPaperId(), paper == null ? null : paper.getName(),
					paper == null ? null : paper.getSemester(), paper == null ? null : paper.getGrade(),
					paper == null ? null : paper.getSubject(), q.getNo(), q.getType(),
					q.getScore() == null ? BigDecimal.ZERO : q.getScore(), q.getDifficulty(), q.getStem(),
					q.getAnswer(), q.getAnalysis(), parseKpRefs(q.getKpRefs()), "EXAM");
		}).toList();
		return new PageResult<>(page.getTotal(), list, page.getCurrent(), page.getSize());
	}

	public PageResult<QuestionBankView> searchRemoteQuestions(long current, long pageSize, String subject,
			String grade, String type, String difficulty, String knowledgePoint, String keyword) {
		RemotePageView<RemoteQuestionView> page = remoteClient.searchQuestions(current, pageSize, subject, grade, type,
				difficulty, knowledgePoint, keyword);
		List<QuestionBankView> list = page.getList().stream().map(q -> {
			List<KpRef> kpRefs = q.getKnowledgePoints() == null ? List.of()
					: q.getKnowledgePoints().stream().map(name -> new KpRef(name, name)).toList();
			String paperName = StringUtils.hasText(q.getRepoName()) ? q.getRepoName() : "远端题库";
			return new QuestionBankView(q.getId(), q.getRepoId(), paperName, null, q.getGrade(), q.getSubject(),
					null, q.getTypeName(), new BigDecimal("5"), q.getDifficultyName(), remoteStem(q), q.getAnswer(),
					q.getAnalysis(), kpRefs, "REMOTE");
		}).toList();
		return new PageResult<>(page.getTotal() == null ? 0 : page.getTotal(), list,
				page.getCurrent() == null ? current : page.getCurrent(),
				page.getPageSize() == null ? pageSize : page.getPageSize());
	}

	private static String remoteStem(RemoteQuestionView question) {
		StringBuilder stem = new StringBuilder(question.getTitle() == null ? "" : question.getTitle());
		List<RemoteOptionView> options = question.getOptions();
		if (options != null && !options.isEmpty()) {
			for (int i = 0; i < options.size(); i++) {
				RemoteOptionView option = options.get(i);
				if (option == null || !StringUtils.hasText(option.getTitle())) {
					continue;
				}
				stem.append('\n').append((char) ('A' + i)).append(". ").append(option.getTitle());
			}
		}
		return stem.toString();
	}

	public String printHtml(String id, String view) {
		PaperDetailView detail = preview(id, view);
		boolean teacher = TEACHER_VIEW.equalsIgnoreCase(view);
		PaperView paper = detail.paper();
		StringBuilder html = new StringBuilder();
		html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">");
		html.append("<title>").append(escape(paper.name())).append("</title><style>");
		html.append("@page{size:A4;margin:18mm}body{font-family:'Songti SC','SimSun',serif;color:#111;}")
				.append("h1{text-align:center;font-size:22px;margin:0 0 8px}")
				.append(".meta{text-align:center;font-size:13px;color:#444;margin-bottom:18px}")
				.append(".q{margin:0 0 16px;page-break-inside:avoid}")
				.append(".q .stem{font-size:15px;line-height:1.8;white-space:pre-wrap}")
				.append(".q .ans{margin-top:6px;font-size:13px;color:#0a5;background:#f4fbf6;padding:6px 8px;white-space:pre-wrap}")
				.append(".q .ana{margin-top:4px;font-size:13px;color:#555;white-space:pre-wrap}")
				.append(".tag{font-size:12px;color:#888;margin-right:8px}");
		html.append("</style></head><body>");
		html.append("<h1>").append(escape(paper.name())).append("</h1>");
		html.append("<div class=\"meta\">");
		List<String> meta = new ArrayList<>();
		if (StringUtils.hasText(paper.grade())) {
			meta.add(escape(paper.grade()));
		}
		if (StringUtils.hasText(paper.subject())) {
			meta.add(escape(paper.subject()));
		}
		meta.add("满分 " + plain(paper.totalScore()) + " 分");
		if (paper.duration() != null) {
			meta.add("时长 " + paper.duration() + " 分钟");
		}
		meta.add(teacher ? "教师卷" : "学生卷");
		html.append(String.join(" · ", meta)).append("</div>");
		int index = 1;
		for (PaperItemView item : detail.items()) {
			QuestionSnapshot snapshot = item.snapshot();
			html.append("<div class=\"q\"><div class=\"stem\">");
			html.append("<span class=\"tag\">").append(index++).append(".</span>");
			if (snapshot != null && StringUtils.hasText(snapshot.type())) {
				html.append("<span class=\"tag\">[").append(escape(snapshot.type())).append("]</span>");
			}
			html.append("<span class=\"tag\">").append(plain(item.score())).append(" 分</span>");
			html.append(escape(snapshot == null ? "" : snapshot.stem())).append("</div>");
			if (snapshot != null && StringUtils.hasText(snapshot.answer())) {
				html.append("<div class=\"ans\">答案：").append(escape(snapshot.answer())).append("</div>");
			}
			if (snapshot != null && StringUtils.hasText(snapshot.analysis())) {
				html.append("<div class=\"ana\">解析：").append(escape(snapshot.analysis())).append("</div>");
			}
			html.append("</div>");
		}
		html.append("</body></html>");
		return html.toString();
	}

	private void apply(ResearchPaper paper, PaperSaveRequest request) {
		paper.setName(request.name());
		paper.setSemester(request.semester());
		paper.setGrade(request.grade());
		paper.setSubject(request.subject());
		paper.setPlanId(request.planId());
		paper.setDuration(request.duration());
		paper.setAuthor(request.author());
		paper.setRemark(request.remark());
		paper.setViewType(StringUtils.hasText(request.viewType()) ? request.viewType() : STUDENT_VIEW);
	}

	private List<PaperItemView> itemsOf(String paperId) {
		return itemMapper.selectList(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
				.eq(ResearchPaperQuestion::getPaperId, paperId)
				.orderByAsc(ResearchPaperQuestion::getSortNo)).stream().map(item -> new PaperItemView(item.getId(),
						item.getSortNo() == null ? 0 : item.getSortNo(), item.getSourceType(), item.getSourceId(),
						item.getScore() == null ? BigDecimal.ZERO : item.getScore(), parseSnapshot(item)))
				.toList();
	}

	private Map<String, Integer> questionCounts(List<String> paperIds) {
		if (paperIds.isEmpty()) {
			return Map.of();
		}
		List<ResearchPaperQuestion> items = itemMapper
				.selectList(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
						.in(ResearchPaperQuestion::getPaperId, paperIds));
		return items.stream().collect(Collectors.groupingBy(ResearchPaperQuestion::getPaperId,
				Collectors.summingInt(i -> 1)));
	}

	private void replaceItems(String paperId, List<PaperItemRequest> requests) {
		itemMapper.delete(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
				.eq(ResearchPaperQuestion::getPaperId, paperId));
		insertItems(paperId, requests, 0);
	}

	private void insertItems(String paperId, List<PaperItemRequest> requests, int startSort) {
		if (requests == null) {
			return;
		}
		int sort = startSort + 1;
		for (PaperItemRequest request : requests) {
			ResearchPaperQuestion item = new ResearchPaperQuestion();
			item.setPaperId(paperId);
			item.setSortNo(sort++);
			item.setScore(request.score() == null ? BigDecimal.ZERO : request.score());
			item.setSourceId(request.sourceId());
			item.setSourceType(StringUtils.hasText(request.sourceType()) ? request.sourceType() : "TEMP");
			item.setQuestionSnapshot(writeJson(resolveSnapshot(request)));
			itemMapper.insert(item);
		}
	}

	private QuestionSnapshot resolveSnapshot(PaperItemRequest request) {
		if (request.snapshot() != null) {
			return request.snapshot();
		}
		if ("EXAM".equalsIgnoreCase(request.sourceType()) && StringUtils.hasText(request.sourceId())) {
			ResearchExamQuestion question = examQuestionMapper.selectById(request.sourceId());
			if (question == null) {
				throw new BizException("源真题不存在或已删除");
			}
			ResearchExamPaper examPaper = examPaperMapper.selectById(question.getPaperId());
			String label = (examPaper == null ? "真题" : "真题·" + examPaper.getName()) + " 第" + question.getNo()
					+ "题";
			return QuestionSnapshot.of(question.getType(), question.getDifficulty(), question.getStem(),
					question.getAnswer(), question.getAnalysis(), parseKpRefs(question.getKpRefs()), label);
		}
		return QuestionSnapshot.of("其他", "中等", "", null, null, List.of(), "临时题");
	}

	private void copyItems(String sourcePaperId, String targetPaperId) {
		List<ResearchPaperQuestion> source = itemMapper.selectList(
				Wrappers.lambdaQuery(ResearchPaperQuestion.class).eq(ResearchPaperQuestion::getPaperId, sourcePaperId)
						.orderByAsc(ResearchPaperQuestion::getSortNo));
		int sort = 1;
		for (ResearchPaperQuestion item : source) {
			ResearchPaperQuestion copy = new ResearchPaperQuestion();
			copy.setPaperId(targetPaperId);
			copy.setSortNo(sort++);
			copy.setSourceType(item.getSourceType());
			copy.setSourceId(item.getSourceId());
			copy.setScore(item.getScore());
			copy.setQuestionSnapshot(item.getQuestionSnapshot());
			itemMapper.insert(copy);
		}
	}

	private void resequence(String paperId) {
		List<ResearchPaperQuestion> items = itemMapper.selectList(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
				.eq(ResearchPaperQuestion::getPaperId, paperId).orderByAsc(ResearchPaperQuestion::getSortNo));
		int sort = 1;
		for (ResearchPaperQuestion item : items) {
			if (item.getSortNo() == null || item.getSortNo() != sort) {
				item.setSortNo(sort);
				itemMapper.updateById(item);
			}
			sort++;
		}
	}

	private void recomputeTotal(String paperId) {
		ResearchPaper paper = paperMapper.selectById(paperId);
		if (paper == null) {
			return;
		}
		BigDecimal total = itemMapper.selectList(Wrappers.lambdaQuery(ResearchPaperQuestion.class)
				.eq(ResearchPaperQuestion::getPaperId, paperId)).stream().map(ResearchPaperQuestion::getScore)
				.filter(score -> score != null).reduce(BigDecimal.ZERO, BigDecimal::add)
				.setScale(1, RoundingMode.HALF_UP);
		paper.setTotalScore(total);
		paperMapper.updateById(paper);
	}

	private ResearchPaperQuestion requireItem(String paperId, String itemId) {
		ResearchPaperQuestion item = itemMapper.selectById(itemId);
		if (item == null || !paperId.equals(item.getPaperId())) {
			throw new BizException(HttpStatus.NOT_FOUND, "试卷题目不存在或已删除");
		}
		return item;
	}

	private QuestionSnapshot parseSnapshot(ResearchPaperQuestion item) {
		if (!StringUtils.hasText(item.getQuestionSnapshot())) {
			return null;
		}
		try {
			return objectMapper.readValue(item.getQuestionSnapshot(), QuestionSnapshot.class);
		} catch (Exception e) {
			return null;
		}
	}

	private List<KpRef> parseKpRefs(String json) {
		if (!StringUtils.hasText(json)) {
			return List.of();
		}
		try {
			return objectMapper.readValue(json, KP_REF_TYPE);
		} catch (Exception e) {
			return List.of();
		}
	}

	private String writeJson(QuestionSnapshot snapshot) {
		try {
			return objectMapper.writeValueAsString(snapshot);
		} catch (Exception e) {
			throw new BizException("题目快照序列化失败");
		}
	}

	private static String plain(BigDecimal value) {
		if (value == null) {
			return "0";
		}
		return value.stripTrailingZeros().toPlainString();
	}

	private static String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

}
