package cn.wisestar.server.api;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.core.constant.AppConsts;
import cn.wisestar.server.core.constant.ErrorCode;
import cn.wisestar.server.core.exception.ErrorCodeException;
import cn.wisestar.server.core.security.PasswordEncoder;
import cn.wisestar.server.domain.dto.SurveySchema;
import cn.wisestar.server.domain.dto.TemplateQuery;
import cn.wisestar.server.domain.dto.TemplateView;
import cn.wisestar.server.domain.dto.UserInfo;
import cn.wisestar.server.domain.dto.knowledge.ChapterRequest;
import cn.wisestar.server.domain.dto.knowledge.ChapterView;
import cn.wisestar.server.domain.dto.knowledge.KnowledgeGraphQuery;
import cn.wisestar.server.domain.dto.knowledge.KnowledgeGraphView;
import cn.wisestar.server.domain.dto.knowledge.KnowledgePointQuery;
import cn.wisestar.server.domain.dto.knowledge.KnowledgePointView;
import cn.wisestar.server.domain.dto.knowledge.SectionRequest;
import cn.wisestar.server.domain.dto.knowledge.SectionView;
import cn.wisestar.server.domain.dto.knowledge.SubjectView;
import cn.wisestar.server.service.ChapterService;
import cn.wisestar.server.service.KnowledgeGraphService;
import cn.wisestar.server.service.KnowledgePointService;
import cn.wisestar.server.service.SectionService;
import cn.wisestar.server.service.SubjectService;
import cn.wisestar.server.service.TemplateService;
import cn.wisestar.server.service.UserService;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 教研平台只读开放接口（OpenResearchApi）。
 *
 * <p><b>所属模块</b>：api 模块（Web 接口层）。</p>
 * <p><b>类职责</b>：向独立部署的教研平台提供只读能力，全部接口挂在
 * {@code /open/research/v1/**} 下，不经过 JWT，改用服务令牌 {@code X-Research-Token}
 * 校验。只读接口不新增表、不写业务数据。</p>
 * <p><b>部署约束</b>：本前缀只在服务器回环/私网内暴露，nginx 不得把
 * {@code /open/} 转发到公网；令牌通过环境变量 {@code RESEARCH_OPEN_TOKEN} 配置。</p>
 *
 * @author wisestar
 */
@Slf4j
@RestController
@RequestMapping("/open/research/v1")
@RequiredArgsConstructor
public class OpenResearchApi {

	private final UserService userService;

	private final PasswordEncoder passwordEncoder;

	private final KnowledgeGraphService knowledgeGraphService;

	private final SubjectService subjectService;

	private final ChapterService chapterService;

	private final SectionService sectionService;

	private final KnowledgePointService knowledgePointService;

	private final TemplateService templateService;

	@Value("${research.open.token:${RESEARCH_OPEN_TOKEN:dev-research-token}}")
	private String openToken;

	/**
	 * 账号校验：供教研平台登录使用，返回角色编码列表供其映射为教研角色。
	 */
	@PostMapping("/auth/verify")
	public VerifyResult verify(@RequestHeader(value = "X-Research-Token", required = false) String token,
			@RequestBody VerifyRequest request) {
		assertToken(token);
		if (!StringUtils.hasText(request.getUsername()) || !StringUtils.hasText(request.getPassword())) {
			throw new ErrorCodeException(ErrorCode.UsernameOrPasswordError);
		}
		UserInfo user;
		try {
			user = (UserInfo) userService.loadUserByUsername(request.getUsername().trim());
		}
		catch (Exception e) {
			throw new ErrorCodeException(ErrorCode.UsernameOrPasswordError);
		}
		if (user == null || user.getPassword() == null
				|| !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
			throw new ErrorCodeException(ErrorCode.UsernameOrPasswordError);
		}
		if (AppConsts.USER_TYPE.Student.toString().equals(user.getUserType())) {
			throw new ErrorCodeException(ErrorCode.PermVerifyFailed);
		}
		if (!Integer.valueOf(1).equals(user.getStatus())) {
			throw new ErrorCodeException(ErrorCode.UsernameOrPasswordError);
		}
		if (user.getAuthorities() == null || user.getAuthorities().isEmpty()) {
			UserInfo withRoles = userService.loadUserById(user.getUserId());
			if (withRoles != null && withRoles.getAuthorities() != null) {
				user.setAuthorities(new java.util.HashSet<>(withRoles.getAuthorities()));
				if (!StringUtils.hasText(user.getName())) {
					user.setName(withRoles.getName());
				}
			}
		}
		List<String> roleCodes = roleCodes(user);
		if (roleCodes.isEmpty()) {
			throw new ErrorCodeException(ErrorCode.PermVerifyFailed);
		}
		log.info("教研平台账号校验通过: {} roles={}", user.getUserId(), roleCodes);
		return new VerifyResult(user.getUserId(), user.getUsername(), user.getName(), user.getUserType(), roleCodes);
	}

	/**
	 * 健康探针，供教研平台启动自检远端连通性。
	 */
	@GetMapping("/ping")
	public Map<String, Object> ping(@RequestHeader(value = "X-Research-Token", required = false) String token) {
		assertToken(token);
		return Map.of("ok", true, "version", "v1");
	}

	/**
	 * 学科列表（教研平台图谱页学科下拉用）。
	 */
	@GetMapping("/knowledge/subjects")
	public List<SubjectView> knowledgeSubjects(
			@RequestHeader(value = "X-Research-Token", required = false) String token) {
		assertToken(token);
		return subjectService.listSubjects();
	}

	/**
	 * 知识点关系图谱（教研平台只读展示用）。
	 *
	 * <p>按学科 + 可选年级/学期返回知识点节点与前置/相关边，结构与管理端一致；
	 * 仅读不写，编辑入口仍在 AI 自习室后台。</p>
	 */
	@GetMapping("/knowledge/graph")
	public KnowledgeGraphView knowledgeGraph(@RequestHeader(value = "X-Research-Token", required = false) String token,
			KnowledgeGraphQuery query) {
		assertToken(token);
		return knowledgeGraphService.loadGraph(query);
	}

	/**
	 * 章节列表（教研平台远端选题的教材树用）。
	 */
	@GetMapping("/knowledge/chapters")
	public List<RemoteChapter> knowledgeChapters(
			@RequestHeader(value = "X-Research-Token", required = false) String token,
			@RequestParam(value = "subjectId", required = false) String subjectId,
			@RequestParam(value = "grade", required = false) String grade,
			@RequestParam(value = "term", required = false) String term) {
		assertToken(token);
		ChapterRequest query = new ChapterRequest();
		query.setSubjectId(subjectId);
		query.setGrade(grade);
		query.setTerm(term);
		return chapterService.listChapters(query).stream()
				.map(chapter -> new RemoteChapter(chapter.getId(), chapter.getSubjectId(), chapter.getName(),
						chapter.getGrade(), chapter.getTerm(), chapter.getVersion(), chapter.getSectionCount()))
				.toList();
	}

	/**
	 * 小节列表（按章节）。
	 */
	@GetMapping("/knowledge/sections")
	public List<RemoteSection> knowledgeSections(
			@RequestHeader(value = "X-Research-Token", required = false) String token,
			@RequestParam(value = "chapterId", required = false) String chapterId,
			@RequestParam(value = "grade", required = false) String grade,
			@RequestParam(value = "term", required = false) String term) {
		assertToken(token);
		SectionRequest query = new SectionRequest();
		query.setChapterId(chapterId);
		query.setGrade(grade);
		query.setTerm(term);
		return sectionService.listSections(query).stream()
				.map(section -> new RemoteSection(section.getId(), section.getChapterId(), section.getName(),
						section.getGrade(), section.getTerm(), section.getImportance(),
						section.getKnowledgePointCount()))
				.toList();
	}

	/**
	 * 知识点列表（按小节/章节/学科）。
	 */
	@GetMapping("/knowledge/knowledge-points")
	public List<RemoteKnowledgePoint> knowledgePoints(
			@RequestHeader(value = "X-Research-Token", required = false) String token,
			@RequestParam(value = "sectionId", required = false) String sectionId,
			@RequestParam(value = "chapterId", required = false) String chapterId,
			@RequestParam(value = "subjectId", required = false) String subjectId,
			@RequestParam(value = "grade", required = false) String grade,
			@RequestParam(value = "term", required = false) String term) {
		assertToken(token);
		KnowledgePointQuery query = new KnowledgePointQuery();
		query.setSectionId(sectionId);
		query.setChapterId(chapterId);
		query.setSubjectId(subjectId);
		query.setGrade(grade);
		query.setTerm(term);
		query.setCurrent(1);
		query.setPageSize(1000);
		PaginationResponse<KnowledgePointView> page = knowledgePointService.listKnowledgePoints(query);
		return page.getList().stream()
				.map(point -> new RemoteKnowledgePoint(point.getId(), point.getSectionId(), point.getName(),
						point.getGrade(), point.getTerm(), point.getSubjectName(), point.getChapterName(),
						point.getSectionName()))
				.toList();
	}

	/**
	 * 远端题库检索（教研平台组卷「远端题库」来源）。
	 *
	 * <p>只返回题库中已存在的题目，答案/解析随题目返回；只读，不回写题库。</p>
	 */
	@GetMapping("/questions")
	public RemotePage<RemoteQuestion> questions(
			@RequestHeader(value = "X-Research-Token", required = false) String token,
			@RequestParam(value = "current", defaultValue = "1") Integer current,
			@RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize,
			@RequestParam(value = "type", required = false) String type,
			@RequestParam(value = "difficulty", required = false) String difficulty,
			@RequestParam(value = "subject", required = false) String subject,
			@RequestParam(value = "grade", required = false) String grade,
			@RequestParam(value = "knowledgePoint", required = false) String knowledgePoint,
			@RequestParam(value = "keyword", required = false) String keyword) {
		assertToken(token);
		TemplateQuery query = new TemplateQuery();
		query.setCurrent(current == null || current < 1 ? 1 : current);
		query.setPageSize(pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 50));
		query.setQuestionType(mapQuestionType(type));
		query.setDifficulty(mapDifficulty(difficulty));
		// 远端只读检索全量题库，跳过创建人/共享范围过滤
		query.setUnscoped(true);
		query.setSubject(blankToNull(subject));
		query.setGrade(blankToNull(grade));
		query.setKnowledgePoint(blankToNull(knowledgePoint));
		query.setName(blankToNull(keyword));
		PaginationResponse<TemplateView> page = templateService.listTemplate(query);
		List<RemoteQuestion> list = page.getList().stream().map(this::toRemoteQuestion).toList();
		return new RemotePage<>(page.getTotal(), list, query.getCurrent(), query.getPageSize());
	}

	/**
	 * 远端题目详情。
	 */
	@GetMapping("/questions/{id}")
	public RemoteQuestion question(@RequestHeader(value = "X-Research-Token", required = false) String token,
			@PathVariable("id") String id) {
		assertToken(token);
		TemplateQuery query = new TemplateQuery();
		query.setId(id);
		TemplateView view;
		try {
			view = templateService.getTemplate(query);
		}
		catch (RuntimeException e) {
			view = null;
		}
		if (view == null || view.getTemplate() == null) {
			throw new ErrorCodeException(ErrorCode.ProjectNotFound);
		}
		return toRemoteQuestion(view);
	}

	private RemoteQuestion toRemoteQuestion(TemplateView view) {
		SurveySchema schema = view.getTemplate();
		SurveySchema.Attribute attribute = schema.getAttribute() == null ? new SurveySchema.Attribute()
				: schema.getAttribute();
		List<SurveySchema> children = schema.getChildren() == null ? List.of() : schema.getChildren();
		List<RemoteOption> options = new ArrayList<>();
		List<String> correctIds = new ArrayList<>();
		for (SurveySchema child : children) {
			// 选项子题的 type 可能为空，带 type 的只接受 Option
			if (child.getType() != null && child.getType() != SurveySchema.QuestionType.Option) {
				continue;
			}
			options.add(new RemoteOption(child.getId(), child.getTitle()));
			SurveySchema.Attribute childAttribute = child.getAttribute();
			if (childAttribute != null && StringUtils.hasText(childAttribute.getExamCorrectAnswer())) {
				correctIds.add(child.getId());
			}
		}
		String answer = attribute.getExamCorrectAnswer();
		if (!StringUtils.hasText(answer) && !correctIds.isEmpty()) {
			answer = String.join("\n", correctIds);
		}
		if (!options.isEmpty() && StringUtils.hasText(answer)) {
			Set<String> answerIds = new LinkedHashSet<>();
			for (String part : answer.split("[\\n,|]")) {
				if (StringUtils.hasText(part)) {
					answerIds.add(part.trim());
				}
			}
			List<String> letters = new ArrayList<>();
			for (int i = 0; i < options.size(); i++) {
				if (answerIds.contains(options.get(i).getId())) {
					letters.add(String.valueOf((char) ('A' + i)));
				}
			}
			if (!letters.isEmpty()) {
				answer = String.join(",", letters);
			}
		}
		List<String> knowledgePoints = attribute.getKnowledgePoint() == null ? List.of()
				: attribute.getKnowledgePoint();
		String typeName = questionTypeName(schema.getType());
		String difficulty = attribute.getDifficulty();
		String chapter = StringUtils.hasText(attribute.getChapter()) ? attribute.getChapter() : view.getChapter();
		String section = StringUtils.hasText(attribute.getSection()) ? attribute.getSection() : view.getSection();
		String subject = StringUtils.hasText(attribute.getSubject()) ? attribute.getSubject() : view.getSubject();
		String grade = view.getGrade();
		return new RemoteQuestion(view.getId(), schema.getTitle(), schema.getType() == null ? null
				: schema.getType().name(), typeName, difficulty, difficultyName(difficulty), subject, grade, chapter,
				section, knowledgePoints, options, answer, attribute.getExamAnalysis(), view.getRepoId(),
				view.getRepoName());
	}

	private static SurveySchema.QuestionType mapQuestionType(String type) {
		if (!StringUtils.hasText(type)) {
			return null;
		}
		String value = type.trim();
		for (SurveySchema.QuestionType candidate : SurveySchema.QuestionType.values()) {
			if (candidate.name().equalsIgnoreCase(value)) {
				return candidate;
			}
		}
		switch (value) {
			case "单项选择":
			case "单选":
			case "选择题":
				return SurveySchema.QuestionType.Radio;
			case "多项选择":
			case "多选":
				return SurveySchema.QuestionType.Checkbox;
			case "填空":
			case "填空题":
				return SurveySchema.QuestionType.FillBlank;
			case "判断":
			case "判断题":
				return SurveySchema.QuestionType.Judge;
			case "解答":
			case "解答题":
			case "简答题":
				return SurveySchema.QuestionType.Textarea;
			default:
				return null;
		}
	}

	private static String questionTypeName(SurveySchema.QuestionType type) {
		if (type == null) {
			return "其他";
		}
		switch (type) {
			case Radio:
			case Select:
				return "单项选择";
			case Checkbox:
				return "多项选择";
			case FillBlank:
			case MultipleBlank:
			case HorzBlank:
				return "填空";
			case Judge:
				return "判断";
			case Textarea:
				return "解答";
			default:
				return "其他";
		}
	}

	private static String mapDifficulty(String difficulty) {
		if (!StringUtils.hasText(difficulty)) {
			return null;
		}
		switch (difficulty.trim()) {
			case "容易":
			case "简单":
			case "easy":
				return "easy";
			case "中等":
			case "medium":
				return "medium";
			case "困难":
			case "hard":
				return "hard";
			default:
				return null;
		}
	}

	private static String difficultyName(String difficulty) {
		if (!StringUtils.hasText(difficulty)) {
			return "中等";
		}
		switch (difficulty) {
			case "easy":
				return "容易";
			case "hard":
				return "困难";
			default:
				return "中等";
		}
	}

	private static String blankToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}

	private void assertToken(String token) {
		if (token == null || !token.equals(openToken)) {
			throw new ErrorCodeException(ErrorCode.PermVerifyFailed);
		}
	}

	private List<String> roleCodes(UserInfo user) {
		Set<String> codes = new LinkedHashSet<>();
		if (user.getAuthorities() != null) {
			user.getAuthorities().forEach(authority -> {
				String value = authority.getAuthority();
				if (value != null && value.startsWith("ROLE_")) {
					codes.add(value.substring(5));
				}
			});
		}
		return List.copyOf(codes);
	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class VerifyRequest {

		private String username;

		private String password;

	}

	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	public static class VerifyResult {

		private String userId;

		private String username;

		private String name;

		private String userType;

		private List<String> roleCodes;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemoteChapter {

		private String id;

		private String subjectId;

		private String name;

		private String grade;

		private String term;

		private String version;

		private Long sectionCount;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemoteSection {

		private String id;

		private String chapterId;

		private String name;

		private String grade;

		private String term;

		private String importance;

		private Long knowledgePointCount;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemoteKnowledgePoint {

		private String id;

		private String sectionId;

		private String name;

		private String grade;

		private String term;

		private String subjectName;

		private String chapterName;

		private String sectionName;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemoteOption {

		private String id;

		private String title;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemoteQuestion {

		private String id;

		private String title;

		private String type;

		private String typeName;

		private String difficulty;

		private String difficultyName;

		private String subject;

		private String grade;

		private String chapter;

		private String section;

		private List<String> knowledgePoints;

		private List<RemoteOption> options;

		private String answer;

		private String analysis;

		private String repoId;

		private String repoName;

	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class RemotePage<T> {

		private Long total;

		private List<T> list;

		private Integer current;

		private Integer pageSize;

	}


}
