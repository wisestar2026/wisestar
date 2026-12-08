package cn.wisestar.server.impl;

import cn.wisestar.server.domain.dto.SurveySchema;
import cn.wisestar.server.domain.dto.english.EnglishClozeView;
import cn.wisestar.server.domain.dto.english.EnglishPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishPaperStudentView;
import cn.wisestar.server.domain.dto.english.EnglishPaperView;
import cn.wisestar.server.domain.dto.english.EnglishReadingView;
import cn.wisestar.server.domain.dto.student.StudentQuery;
import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import cn.wisestar.server.domain.dto.student.StudentView;
import cn.wisestar.server.domain.model.EnglishWrongQuestion;
import cn.wisestar.server.domain.model.Student;
import cn.wisestar.server.mapper.EnglishWrongQuestionMapper;
import cn.wisestar.server.mapper.StudentMapper;
import cn.wisestar.server.service.EnglishClozeService;
import cn.wisestar.server.service.EnglishPaperService;
import cn.wisestar.server.service.EnglishReadingService;
import cn.wisestar.server.service.StudentService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import javax.validation.ValidationException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 英语错题针对性组卷实现（后台管理端）。
 *
 * <p><b>取题口径</b>：直接读取该学员未消灭的英语练习错题；阅读理解和完形填空
 * 按内容键解析出单元与篇号，取回整篇文章后一次性输出文章与全部小题，
 * 同一篇只出现一次，避免把短文拆成零散题目。</p>
 *
 * @author wisestar
 * @date 2026/12/07
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnglishPaperServiceImpl implements EnglishPaperService {

	private static final DateTimeFormatter GENERATED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private static final int DEFAULT_COUNT = 36;

	private static final int MAX_COUNT = 200;

	private static final String TYPE_READING = "reading";

	private static final String TYPE_CLOZE = "cloze";

	private static final Map<String, String> TYPE_LABELS = new LinkedHashMap<>();

	static {
		TYPE_LABELS.put("Radio", "单选题");
		TYPE_LABELS.put("Checkbox", "多选题");
		TYPE_LABELS.put("Select", "下拉选择");
		TYPE_LABELS.put("Judge", "判断题");
		TYPE_LABELS.put("FillBlank", "填空题");
		TYPE_LABELS.put("MultipleBlank", "多项填空");
		TYPE_LABELS.put("Textarea", "解答题");
		TYPE_LABELS.put("Text", "解答题");
		TYPE_LABELS.put("Score", "评分题");
	}

	private final EnglishWrongQuestionMapper wrongQuestionMapper;

	private final StudentMapper studentMapper;

	private final StudentService studentService;

	private final EnglishReadingService readingService;

	private final EnglishClozeService clozeService;

	private final ObjectMapper objectMapper;

	@Override
	public List<EnglishPaperStudentView> searchStudents(String keyword) {
		StudentQuery query = new StudentQuery();
		query.setCurrent(1);
		query.setPageSize(20);
		if (StringUtils.hasText(keyword)) {
			String trimmed = keyword.trim();
			if (trimmed.matches("^[a-zA-Z].*")) {
				query.setStudentNo(trimmed);
			}
			else {
				query.setName(trimmed);
			}
		}
		return studentService.pageStudents(query).getList().stream().map(student -> {
			EnglishPaperStudentView view = new EnglishPaperStudentView();
			view.setId(student.getId());
			view.setStudentNo(student.getStudentNo());
			view.setName(student.getName());
			view.setCampus(student.getCampus());
			return view;
		}).collect(java.util.stream.Collectors.toList());
	}

	@Override
	public EnglishPaperView generateWrongPaper(EnglishPaperRequest request) {
		EnglishPaperRequest req = request == null ? new EnglishPaperRequest() : request;
		Student student = resolveStudent(req);
		if (student == null) {
			throw new ValidationException("未找到对应学员");
		}

		EnglishPaperView view = new EnglishPaperView();
		view.setMode("student");
		view.setStudentId(student.getId());
		view.setStudentNo(student.getStudentNo());
		view.setStudentName(student.getName());
		view.setTitle(buildTitle(student));
		view.setGeneratedAt(LocalDateTime.now().format(GENERATED_AT));

		List<EnglishWrongQuestion> allWrongs = wrongQuestionMapper.selectList(
				Wrappers.<EnglishWrongQuestion>lambdaQuery()
						.eq(EnglishWrongQuestion::getUserId, student.getId())
						.eq(EnglishWrongQuestion::getEliminated, 0)
						.orderByDesc(EnglishWrongQuestion::getLastWrongTime));
		view.setWrongQuestionCount(allWrongs == null ? 0 : allWrongs.size());
		if (CollectionUtils.isEmpty(allWrongs)) {
			addWarning(view, "该学员暂无未消灭的英语错题，请先完成英语练习或复习。");
			view.setQuestionCount(0);
			return view;
		}

		int limit = req.getQuestionCount() == null ? DEFAULT_COUNT
				: Math.max(1, Math.min(req.getQuestionCount(), MAX_COUNT));
		List<EnglishWrongQuestion> wrongs = allWrongs.size() > limit
				? new ArrayList<>(allWrongs.subList(0, limit)) : allWrongs;
		if (allWrongs.size() > limit) {
			addWarning(view, "按最近做错时间选取前 " + limit + " 道错题；阅读/完形按整篇展开，卷面题量会多于错题数。");
		}

		Map<String, EnglishWrongQuestion> wrongByKey = new HashMap<>();
		for (EnglishWrongQuestion wrong : wrongs) {
			if (StringUtils.hasText(wrong.getQuestionId())) {
				wrongByKey.put(wrong.getQuestionId(), wrong);
			}
		}

		Map<String, List<EnglishReadingView>> readingCache = new HashMap<>();
		Map<String, List<EnglishClozeView>> clozeCache = new HashMap<>();
		Set<String> handledArticles = new HashSet<>();
		List<EnglishPaperView.Block> blocks = new ArrayList<>();

		int questionCount = 0;
		for (EnglishWrongQuestion wrong : wrongs) {
			if (!StringUtils.hasText(wrong.getQuestionId())) {
				continue;
			}
			String type = contentModule(wrong.getQuestionId());
			if (TYPE_READING.equals(type) || TYPE_CLOZE.equals(type)) {
				String articleKey = articleKey(wrong.getQuestionId());
				if (articleKey == null || handledArticles.contains(articleKey)) {
					continue;
				}
				handledArticles.add(articleKey);
				EnglishPaperView.Block block = TYPE_READING.equals(type)
						? buildReadingBlock(wrong, wrongByKey, readingCache)
						: buildClozeBlock(wrong, wrongByKey, clozeCache);
				if (block == null) {
					addWarning(view, "缺失整篇内容：" + wrong.getUnit() + " 的"
							+ (TYPE_READING.equals(type) ? "阅读" : "完形") + "文章，已跳过。");
					continue;
				}
				blocks.add(block);
				questionCount += block.getQuestions().size();
			}
			else {
				EnglishPaperView.Block block = buildQuestionBlock(wrong);
				if (block == null) {
					continue;
				}
				blocks.add(block);
				questionCount += 1;
			}
		}

		view.setBlocks(blocks);
		view.setQuestionCount(questionCount);
		if (questionCount == 0) {
			addWarning(view, "错题中没有可还原的题目。");
		}
		return view;
	}

	private void addWarning(EnglishPaperView view, String message) {
		if (view.getWarnings() == null) {
			view.setWarnings(new ArrayList<>());
		}
		if (!view.getWarnings().contains(message)) {
			view.getWarnings().add(message);
		}
	}

	private String buildTitle(Student student) {
		return student.getName() + " 英语错题针对性练习卷";
	}

	private Student resolveStudent(EnglishPaperRequest req) {
		if (StringUtils.hasText(req.getStudentId())) {
			Student student = studentMapper.selectById(req.getStudentId());
			if (student != null) {
				return student;
			}
		}
		if (StringUtils.hasText(req.getStudentNo())) {
			StudentQuery query = new StudentQuery();
			query.setCurrent(1);
			query.setPageSize(1);
			query.setStudentNo(req.getStudentNo().trim());
			List<StudentView> list = studentService.pageStudents(query).getList();
			if (!list.isEmpty()) {
				return studentMapper.selectById(list.get(0).getId());
			}
		}
		return null;
	}

	/**
	 * 内容模块：reading / cloze / 其它。
	 */
	private String contentModule(String questionId) {
		int split = questionId.indexOf(':');
		if (split <= 0) {
			return "";
		}
		return questionId.substring(0, split);
	}

	/**
	 * 文章键：reading:unit:articleNo:index 去掉最后一段，cloze 同理。
	 */
	private String articleKey(String questionId) {
		int split = questionId.lastIndexOf(':');
		return split <= 0 ? null : questionId.substring(0, split);
	}

	/**
	 * 从内容键解析单元、篇号与最后一段序号。
	 */
	private ArticleRef parseArticleRef(String questionId, String module) {
		if (!StringUtils.hasText(questionId)) {
			return null;
		}
		String[] parts = questionId.split(":");
		if (parts.length < 4 || !module.equals(parts[0])) {
			return null;
		}
		try {
			int questionNo = Integer.parseInt(parts[parts.length - 1]);
			int articleNo = Integer.parseInt(parts[parts.length - 2]);
			String unit = String.join(":", Arrays.copyOfRange(parts, 1, parts.length - 2));
			if (!StringUtils.hasText(unit)) {
				return null;
			}
			return new ArticleRef(unit, articleNo, questionNo);
		}
		catch (NumberFormatException e) {
			return null;
		}
	}

	private EnglishPaperView.Block buildReadingBlock(EnglishWrongQuestion wrong,
			Map<String, EnglishWrongQuestion> wrongByKey,
			Map<String, List<EnglishReadingView>> cache) {
		ArticleRef ref = parseArticleRef(wrong.getQuestionId(), TYPE_READING);
		if (ref == null) {
			return null;
		}
		String cacheKey = cacheKey(wrong);
		List<EnglishReadingView> articles = cache.computeIfAbsent(cacheKey,
				key -> safeReadings(wrong));
		EnglishReadingView article = findArticle(articles, ref.articleNo);
		if (article == null || article.getQuestions() == null || article.getQuestions().isEmpty()) {
			return null;
		}

		EnglishPaperView.Block block = new EnglishPaperView.Block();
		block.setType(TYPE_READING);
		block.setTitle(StringUtils.hasText(article.getTitle()) ? article.getTitle() : "阅读理解");
		block.setUnit(wrong.getUnit());
		block.setSource(article.getSource());
		block.setPassage(article.getPassage());
		block.setPassageZh(article.getPassageZh());
		for (int i = 0; i < article.getQuestions().size(); i++) {
			EnglishReadingView.Question source = article.getQuestions().get(i);
			String key = TYPE_READING + ":" + ref.unit + ":" + ref.articleNo + ":" + (i + 1);
			EnglishPaperView.Question question = new EnglishPaperView.Question();
			question.setId(key);
			question.setName(source.getStem());
			question.setQuestionType("Radio");
			question.setQuestionTypeLabel(TYPE_LABELS.get("Radio"));
			question.setOptions(source.getOptions() == null ? new ArrayList<>() : source.getOptions());
			question.setAnswerText(answerText(source.getOptions(), source.getAnswerIndex()));
			question.setAnalysis(source.getExplanation());
			EnglishWrongQuestion wrongRow = wrongByKey.get(key);
			question.setWrongCount(wrongRow == null ? 0
					: (wrongRow.getWrongCount() == null ? 1 : wrongRow.getWrongCount()));
			block.getQuestions().add(question);
		}
		return block;
	}

	private EnglishPaperView.Block buildClozeBlock(EnglishWrongQuestion wrong,
			Map<String, EnglishWrongQuestion> wrongByKey,
			Map<String, List<EnglishClozeView>> cache) {
		ArticleRef ref = parseArticleRef(wrong.getQuestionId(), TYPE_CLOZE);
		if (ref == null) {
			return null;
		}
		String cacheKey = cacheKey(wrong);
		List<EnglishClozeView> articles = cache.computeIfAbsent(cacheKey,
				key -> safeClozes(wrong));
		EnglishClozeView article = findCloze(articles, ref.articleNo);
		if (article == null || article.getBlanks() == null || article.getBlanks().isEmpty()) {
			return null;
		}

		EnglishPaperView.Block block = new EnglishPaperView.Block();
		block.setType(TYPE_CLOZE);
		block.setTitle(StringUtils.hasText(article.getTitle()) ? article.getTitle() : "完形填空");
		block.setUnit(wrong.getUnit());
		block.setSource(article.getSource());
		block.setPassage(article.getPassage());
		block.setPassageZh(article.getPassageZh());
		for (EnglishClozeView.Blank blank : article.getBlanks()) {
			String key = TYPE_CLOZE + ":" + ref.unit + ":" + ref.articleNo + ":" + blank.getNo();
			EnglishPaperView.Question question = new EnglishPaperView.Question();
			question.setId(key);
			question.setName("第 " + blank.getNo() + " 空");
			question.setQuestionType("Radio");
			question.setQuestionTypeLabel(TYPE_LABELS.get("Radio"));
			question.setOptions(blank.getOptions() == null ? new ArrayList<>() : blank.getOptions());
			question.setAnswerText(answerText(blank.getOptions(), blank.getAnswerIndex()));
			question.setAnalysis(blank.getExplanation());
			EnglishWrongQuestion wrongRow = wrongByKey.get(key);
			question.setWrongCount(wrongRow == null ? 0
					: (wrongRow.getWrongCount() == null ? 1 : wrongRow.getWrongCount()));
			block.getQuestions().add(question);
		}
		return block;
	}

	private EnglishPaperView.Block buildQuestionBlock(EnglishWrongQuestion wrong) {
		StudentQuestionView snapshot = readQuestion(wrong.getQuestionJson());
		if (snapshot == null && !StringUtils.hasText(wrong.getCorrectAnswer())) {
			return null;
		}
		EnglishPaperView.Block block = new EnglishPaperView.Block();
		block.setType("question");
		block.setUnit(wrong.getUnit());
		EnglishPaperView.Question question = new EnglishPaperView.Question();
		question.setId(wrong.getQuestionId());
		question.setQuestionType(wrong.getQuestionType());
		question.setQuestionTypeLabel(typeLabel(wrong.getQuestionType()));
		question.setAnswerText(wrong.getCorrectAnswer());
		question.setAnalysis(wrong.getAnswerAnalysis());
		question.setWrongCount(wrong.getWrongCount() == null ? 1 : wrong.getWrongCount());
		if (snapshot != null) {
			question.setName(snapshot.getName());
			question.setSchema(snapshot.getSchema());
			question.setOptions(optionTexts(snapshot.getSchema()));
			if (!StringUtils.hasText(question.getAnswerText())) {
				question.setAnswerText(schemaAnswer(snapshot.getSchema()));
			}
			if (!StringUtils.hasText(question.getAnalysis()) && snapshot.getSchema() != null
					&& snapshot.getSchema().getAttribute() != null) {
				question.setAnalysis(snapshot.getSchema().getAttribute().getExamAnalysis());
			}
		}
		block.getQuestions().add(question);
		return block;
	}

	private List<String> optionTexts(SurveySchema schema) {
		List<String> options = new ArrayList<>();
		if (schema == null || schema.getChildren() == null) {
			return options;
		}
		for (SurveySchema child : schema.getChildren()) {
			if (child.getType() != null && child.getType() != SurveySchema.QuestionType.Option) {
				continue;
			}
			options.add(child.getTitle());
		}
		return options;
	}

	private String schemaAnswer(SurveySchema schema) {
		if (schema == null || schema.getAttribute() == null) {
			return null;
		}
		return schema.getAttribute().getExamCorrectAnswer();
	}

	private StudentQuestionView readQuestion(String json) {
		if (!StringUtils.hasText(json)) {
			return null;
		}
		try {
			return objectMapper.readValue(json, StudentQuestionView.class);
		}
		catch (Exception e) {
			log.warn("english paper: parse wrong question snapshot failed: {}", e.getMessage());
			return null;
		}
	}

	private List<EnglishReadingView> safeReadings(EnglishWrongQuestion wrong) {
		try {
			List<EnglishReadingView> list = readingService.getReadings(wrong.getVersion(), wrong.getGrade(),
					wrong.getTerm(), wrong.getUnit());
			return list == null ? Collections.emptyList() : list;
		}
		catch (Exception e) {
			log.warn("english paper: load reading failed, unit={}: {}", wrong.getUnit(), e.getMessage());
			return Collections.emptyList();
		}
	}

	private List<EnglishClozeView> safeClozes(EnglishWrongQuestion wrong) {
		try {
			List<EnglishClozeView> list = clozeService.getClozes(wrong.getVersion(), wrong.getGrade(),
					wrong.getTerm(), wrong.getUnit());
			return list == null ? Collections.emptyList() : list;
		}
		catch (Exception e) {
			log.warn("english paper: load cloze failed, unit={}: {}", wrong.getUnit(), e.getMessage());
			return Collections.emptyList();
		}
	}

	private EnglishReadingView findArticle(List<EnglishReadingView> articles, int articleNo) {
		for (EnglishReadingView article : articles) {
			if (article.getArticleNo() != null && article.getArticleNo() == articleNo) {
				return article;
			}
		}
		return null;
	}

	private EnglishClozeView findCloze(List<EnglishClozeView> articles, int articleNo) {
		for (EnglishClozeView article : articles) {
			if (article.getArticleNo() != null && article.getArticleNo() == articleNo) {
				return article;
			}
		}
		return null;
	}

	private String cacheKey(EnglishWrongQuestion wrong) {
		return String.join("|", nullToEmpty(wrong.getVersion()), nullToEmpty(wrong.getGrade()),
				nullToEmpty(wrong.getTerm()), nullToEmpty(wrong.getUnit()));
	}

	private String answerText(List<String> options, Integer answerIndex) {
		if (answerIndex == null || answerIndex < 0 || options == null || answerIndex >= options.size()) {
			return null;
		}
		return (char) ('A' + answerIndex) + ". " + options.get(answerIndex);
	}

	private String typeLabel(String type) {
		return TYPE_LABELS.getOrDefault(type, type);
	}

	private String nullToEmpty(String value) {
		return value == null ? "" : value;
	}

	private static class ArticleRef {

		private final String unit;

		private final int articleNo;

		@SuppressWarnings("unused")
		private final int questionNo;

		private ArticleRef(String unit, int articleNo, int questionNo) {
			this.unit = unit;
			this.articleNo = articleNo;
			this.questionNo = questionNo;
		}

	}

}
