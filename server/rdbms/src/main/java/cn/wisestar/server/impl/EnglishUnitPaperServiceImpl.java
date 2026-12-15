package cn.wisestar.server.impl;

import cn.wisestar.server.core.constant.StudentRewardConstants;
import cn.wisestar.server.core.uitls.EnglishDifficultyUtil;
import cn.wisestar.server.core.uitls.EnglishExplainHint;
import cn.wisestar.server.core.uitls.SecurityContextUtils;
import cn.wisestar.server.domain.dto.SurveySchema;
import cn.wisestar.server.domain.dto.detect.DetectReportView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnosePaperView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseRequest;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectPaperView;
import cn.wisestar.server.domain.dto.english.EnglishDetectRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishClozeView;
import cn.wisestar.server.domain.dto.english.EnglishSentenceExercise;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperView;
import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import cn.wisestar.server.domain.model.Chapter;
import cn.wisestar.server.domain.model.DetectRecord;
import cn.wisestar.server.domain.model.EnglishContentTag;
import cn.wisestar.server.domain.model.EnglishScenarioPack;
import cn.wisestar.server.domain.model.EnglishSentencePack;
import cn.wisestar.server.domain.model.EnglishWord;
import cn.wisestar.server.domain.model.KnowledgePoint;
import cn.wisestar.server.domain.model.Subject;
import cn.wisestar.server.domain.model.UserWeakKnowledge;
import cn.wisestar.server.mapper.ChapterMapper;
import cn.wisestar.server.mapper.DetectRecordMapper;
import cn.wisestar.server.mapper.EnglishContentTagMapper;
import cn.wisestar.server.mapper.EnglishScenarioPackMapper;
import cn.wisestar.server.mapper.EnglishSentencePackMapper;
import cn.wisestar.server.mapper.EnglishWordMapper;
import cn.wisestar.server.mapper.KnowledgePointMapper;
import cn.wisestar.server.mapper.SubjectMapper;
import cn.wisestar.server.mapper.UserWeakKnowledgeMapper;
import cn.wisestar.server.service.EnglishUnitPaperService;
import cn.wisestar.server.service.EnglishUnitService;
import cn.wisestar.server.service.EnglishPracticeRecordService;
import cn.wisestar.server.service.EnglishLearningRuleService;
import cn.wisestar.server.service.MemoryReviewService;
import cn.wisestar.server.core.constant.ReviewConsts;
import cn.wisestar.server.domain.dto.review.ReviewAnswerCommand;
import cn.wisestar.server.impl.fsrs.ReviewDemand;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 英语单元练习组卷实现（内容包阶梯卷）。
 *
 * <p><b>组卷</b>：按标签表的知识点分组，组内按 D1→D3 递进取题；缺失难度用最近难度补位，
 * 题量不足继续从下一知识点取题，并优先覆盖学员当前薄弱的模块。</p>
 *
 * <p><b>交卷</b>：按内容键回读句子包/情景包复核答案，逐题生成解析，
 * 并按「单元·模块」把作答结果纳入学情评价。</p>
 *
 * @author wisestar
 * @date 2026/10/17
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnglishUnitPaperServiceImpl implements EnglishUnitPaperService {

	private static final int DEFAULT_COUNT = 36;

	private static final int MAX_COUNT = 40;

	/** 单次组卷最多带上的中考真题数，避免真题库扩容后一次练习上百题。 */
	private static final int MAX_EXAM_PER_UNIT = 30;

	/** 诊断卷每档题量（三档共 24 题，覆盖更多单元与知识点） */
	private static final int DIAGNOSE_DEFAULT_COUNT = 24;

	private static final Map<String, String> LEVEL_LABELS = Map.of(
			"D1", "入门", "D2", "基础", "D3", "提高", "D4", "进阶", "D5", "挑战");

	private static final DateTimeFormatter TREND_DATE = DateTimeFormatter.ofPattern("MM-dd");

	private static final List<String> LEVELS = List.of("D1", "D2", "D3", "D4", "D5");

	/** 诊断默认难度（基础→进阶→挑战）。 */
	private static final List<String> DIAGNOSE_DEFAULT_LEVELS = List.of("D1", "D2", "D3");

	/** 诊断默认参与模块。 */
	private static final List<String> DIAGNOSE_DEFAULT_MODULES = List.of("单词", "句式", "语法");

	private static final List<String> MODULES = List.of("单词", "句式", "语法");

	/** 小学（外研版三至六年级）章节练习追加语音辨析。 */
	private static final List<String> PRIMARY_GRADES = List.of("三年级", "四年级", "五年级", "六年级");

	/**
	 * 小学语音辨析的字母组合与读音池：按音标从本册单词里挑「同组异音」的最小对立。
	 * 读音按长度排序后做包含匹配，避免 /e/ 抢先命中 /eɪ/。
	 */
	private static final List<PronPattern> PRON_PATTERNS = List.of(
			new PronPattern("ee", List.of("iː", "ɪə")),
			new PronPattern("ea", List.of("iː", "eɪ", "e", "ɪə")),
			new PronPattern("oo", List.of("uː", "ʊ", "ʌ")),
			new PronPattern("ow", List.of("aʊ", "əʊ", "ɒ")),
			new PronPattern("ou", List.of("aʊ", "uː", "əʊ", "ɔː", "ʌ", "ʊ", "ɒ")),
			new PronPattern("ai", List.of("eɪ", "aɪ")),
			new PronPattern("ay", List.of("eɪ", "aɪ")),
			new PronPattern("oa", List.of("əʊ", "ɔː")),
			new PronPattern("ar", List.of("ɑː", "ɔː")),
			new PronPattern("er", List.of("ɜː", "ə", "ɪə")),
			new PronPattern("ir", List.of("ɜː", "aɪ")),
			new PronPattern("ur", List.of("ɜː", "ʌ", "ə")),
			new PronPattern("or", List.of("ɔː", "ɜː", "ə")),
			new PronPattern("au", List.of("ɔː", "aʊ", "ɒ")),
			new PronPattern("ew", List.of("juː", "uː")),
			new PronPattern("ie", List.of("iː", "aɪ")),
			new PronPattern("oe", List.of("əʊ", "uː")),
			new PronPattern("al", List.of("ɔː", "æ")),
			new PronPattern("th", List.of("θ", "ð")),
			new PronPattern("ch", List.of("tʃ", "k")),
			new PronPattern("wh", List.of("w", "h")));

	/** 音标切分用的音素表：按长度降序匹配，避免 /eɪ/ 被拆成 /e/ + /ɪ/。 */
	private static final List<String> PHONEME_TOKENS = List.of(
			"tʃ", "dʒ", "juː", "iː", "uː", "ɑː", "ɔː", "ɜː", "eɪ", "aɪ", "ɔɪ", "aʊ", "əʊ", "ɪə", "eə", "ʊə",
			"ɪ", "e", "æ", "ɒ", "ʊ", "ʌ", "ə", "i", "u", "ɑ", "ɔ", "ɜ", "ɛ",
			"p", "b", "t", "d", "k", "ɡ", "f", "v", "θ", "ð", "s", "z", "ʃ", "ʒ", "h",
			"m", "n", "ŋ", "l", "r", "j", "w").stream()
			.sorted(Comparator.comparingInt(String::length).reversed())
			.collect(Collectors.toList());


	private static final Pattern BLANK = Pattern.compile("_{3,}");

	private final EnglishContentTagMapper tagMapper;

	private final EnglishSentencePackMapper sentencePackMapper;

	private final EnglishScenarioPackMapper scenarioPackMapper;

	private final ChapterMapper chapterMapper;

	private final UserWeakKnowledgeMapper userWeakKnowledgeMapper;

	private final KnowledgePointMapper knowledgePointMapper;

	private final EnglishPracticeEvaluator practiceEvaluator;

	private final ObjectMapper objectMapper;

	private final DetectRecordMapper detectRecordMapper;

	private final SubjectMapper subjectMapper;

	private final EnglishFusionQuestionFactory fusionQuestionFactory;

	private final EnglishPracticeRecordService practiceRecordService;
	private final EnglishLearningRuleService englishLearningRuleService;
	private final MemoryReviewService memoryReviewService;

	private final EnglishUnitService englishUnitService;

	private final EnglishVocabScope vocabScope;

	private final EnglishWordMapper wordMapper;

	/** 中考真题题库（classpath: english/exam-questions.json）首次加载后缓存。 */
	private volatile JsonNode examBank;

	/** 初中单元测评技能题库（classpath: english/skill-questions/{7a,7b,8a,8b,9a}.json）按册缓存。 */
	private final Map<String, JsonNode> skillBankCache = new ConcurrentHashMap<>();

	@Override
	public List<StudentQuestionView> generate(EnglishUnitPaperRequest request) {
		if (request == null || !StringUtils.hasText(request.getUnit())) {
			return Collections.emptyList();
		}
		List<Q> all = loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(), request.getUnit());
		// 九年级章节练习只保留语法题：单词/句式通关不再进入章节练习，语法真题统一并入语法模块。
		boolean grade9Chapter = "九年级".equals(request.getGrade())
				&& (!StringUtils.hasText(request.getModule()) || "语法".equals(request.getModule()));
		// 真题单独追加，不参与普通题量的模块配额，也不因 base 选题被挤掉；九年级章节练习例外，真题随语法题一起选。
		List<Q> exams = new ArrayList<>();
		if (grade9Chapter) {
			all.removeIf(q -> !"语法".equals(q.module));
		} else {
			all.removeIf(q -> {
				if (q.tag != null && q.tag.getContentKey() != null && q.tag.getContentKey().startsWith("exam:")) {
					exams.add(q);
					return true;
				}
				return false;
			});
		}
		// 小学语音辨析单独追加：不占普通题量配额，也不参与单词/句式/语法模块配额。
		boolean primary = isPrimary(request.getVersion(), request.getGrade());
		boolean keepPron = primary
				&& (!StringUtils.hasText(request.getModule()) || "单词".equals(request.getModule()));
		List<Q> pronunciations = new ArrayList<>();
		if (keepPron) {
			all.removeIf(q -> {
				if (q.tag != null && q.tag.getContentKey() != null
						&& q.tag.getContentKey().startsWith("pron:")) {
					pronunciations.add(q);
					return true;
				}
				return false;
			});
		}
		if (StringUtils.hasText(request.getModule())) {
			all.removeIf(q -> !request.getModule().equals(q.module));
			exams.removeIf(q -> !request.getModule().equals(q.module));
		}
		// 难度筛选：D1~D5 精确档；easy= D1、medium = D2~D3、hard = D4~D5
		if (StringUtils.hasText(request.getDifficulty())) {
			Set<String> allowed = difficultyLevels(request.getDifficulty());
			all.removeIf(q -> !allowed.contains(normalizeDifficulty(q.tag.getDifficultySeed())));
			exams.removeIf(q -> !allowed.contains(normalizeDifficulty(q.tag.getDifficultySeed())));
			pronunciations.removeIf(q -> !allowed.contains(normalizeDifficulty(q.tag.getDifficultySeed())));
		}
		if (all.isEmpty() && exams.isEmpty() && pronunciations.isEmpty()) {
			return Collections.emptyList();
		}
		int limit = request.getQuestionCount() == null ? DEFAULT_COUNT
				: Math.max(1, Math.min(request.getQuestionCount(), MAX_COUNT));
		// 九年级章节练习累计约 30 题（语法普通题 + 语法真题），不再叠加 30 条真题。
		if (grade9Chapter) {
			limit = Math.min(30, limit);
		}
		Map<String, Integer> groupPriority = groupPriority(request, all);
		Map<String, Deque<Group>> queues = groupQueues(all, groupPriority);
		List<Q> paper = new ArrayList<>(limit);
		// 单元测试按「单词 → 句式 → 语法」固定路径组卷；模块内部仍按薄弱点与 D1~D3 阶梯取题。
		List<String> order = new ArrayList<>(MODULES);
		order.retainAll(queues.keySet());
		// 小学以单词、课本原句为主，语法只保留少量；初中三模块均分。
		List<Integer> moduleSlots = allocateModuleSlots(order, limit, primary);
		int carry = 0;
		for (int i = 0; i < order.size() && paper.size() < limit; i++) {
			Deque<Group> queue = queues.get(order.get(i));
			if (queue == null || queue.isEmpty()) {
				continue;
			}
			int slots = moduleSlots.get(i) + carry;
			List<Q> picked = takeModule(queue, slots);
			paper.addAll(picked);
			carry = Math.max(0, slots - picked.size());
		}
		// 某模块题量不足时，用后置模块或同模块剩余题目补足。
		while (paper.size() < limit) {
			boolean added = false;
			for (String module : order) {
				Deque<Group> queue = queues.get(module);
				if (queue == null || queue.isEmpty()) {
					continue;
				}
				List<Q> picked = takeModule(queue, limit - paper.size());
				if (!picked.isEmpty()) {
					paper.addAll(picked);
					added = true;
				}
				if (paper.size() >= limit) {
					break;
				}
			}
			if (!added) {
				break;
			}
		}
		// takeModule 在知识点很少时会按组内全部题量分配，这里按模块轮转收敛到目标题量。
		if (paper.size() > limit) {
			Map<String, Deque<Q>> byModule = new LinkedHashMap<>();
			for (Q q : paper) {
				byModule.computeIfAbsent(q.module, key -> new ArrayDeque<>()).add(q);
			}
			List<Q> trimmed = new ArrayList<>(limit);
			while (trimmed.size() < limit) {
				boolean picked = false;
				for (Deque<Q> queue : byModule.values()) {
					Q q = queue.poll();
					if (q != null) {
						trimmed.add(q);
						picked = true;
						if (trimmed.size() >= limit) {
							break;
						}
					}
				}
				if (!picked) {
					break;
				}
			}
			paper = trimmed;
		}
		// 中考真题按单元追加，不占普通题量上限；阅读理解/完形填空走独立模块，不在此处追加。
		// 九年级章节练习的语法真题已随普通题一起参与选择，避免总量超限。
		if (!grade9Chapter) {
			for (Q exam : exams) {
				if (paper.stream().noneMatch(q -> q.tag.getContentKey().equals(exam.tag.getContentKey()))) {
					paper.add(exam);
				}
			}
		}
		// 小学语音辨析追加在普通题之后，交卷按内容键回读同一批题目。
		for (Q pron : pronunciations) {
			if (paper.stream().noneMatch(q -> q.tag.getContentKey().equals(pron.tag.getContentKey()))) {
				paper.add(pron);
			}
		}
		Map<String, List<String>> kpPoints = loadKpPoints(paper);
		return paper.stream().map(q -> toViewWithKp(q, kpPoints)).collect(Collectors.toList());
	}

	@Override
	public EnglishUnitPaperView generatePaper(EnglishUnitPaperRequest request) {
		EnglishUnitPaperView paper = new EnglishUnitPaperView();
		if (request == null || !StringUtils.hasText(request.getUnit())) {
			return paper;
		}
		paper.setTitle(request.getUnit() + " 单元测评");
		List<Q> questions = loadSkillQuestions(request.getVersion(), request.getGrade(), request.getTerm(),
				request.getUnit());
		if (questions.isEmpty()) {
			return paper;
		}
		Map<String, List<Q>> grouped = new LinkedHashMap<>();
		for (Q q : questions) {
			grouped.computeIfAbsent(q.sectionKey, key -> new ArrayList<>()).add(q);
		}
		Map<String, List<String>> kpPoints = loadKpPoints(questions);
		int total = 0;
		for (List<Q> group : grouped.values()) {
			Q first = group.get(0);
			EnglishUnitPaperView.Section section = new EnglishUnitPaperView.Section();
			section.setSectionKey(first.sectionKey);
			section.setKind(first.skillKind);
			section.setOrder(first.sectionOrder);
			section.setTitle(first.sectionTitle);
			section.setInstruction(first.sectionInstruction);
			section.setWordBank(first.wordBank);
			section.setPassage(first.passage);
			section.setPassageTitle(first.passageTitle);
			section.setQuestionCount(group.size());
			section.setQuestions(group.stream().map(q -> toViewWithKp(q, kpPoints))
					.collect(Collectors.toList()));
			paper.getSections().add(section);
			total += group.size();
		}
		paper.setTotal(total);
		return paper;
	}

	/**
	 * 加载初中单元测评技能题库中当前单元的题目。
	 */
	private List<Q> loadSkillQuestions(String version, String grade, String term, String unit) {
		List<Q> result = new ArrayList<>();
		JsonNode book = readSkillBank(grade, term);
		if (book == null || !book.path("units").isArray()) {
			return result;
		}
		for (JsonNode unitNode : book.path("units")) {
			if (!unit.equals(unitNode.path("unit").asText())) {
				continue;
			}
			for (JsonNode sectionNode : unitNode.path("sections")) {
				String sectionKey = sectionNode.path("sectionKey").asText("");
				String sectionTitle = sectionNode.path("title").asText("");
				String sectionInstruction = sectionNode.path("instruction").asText("");
				String skillKind = sectionNode.path("kind").asText("");
				int sectionOrder = sectionNode.path("order").asInt(result.size() + 1);
				List<String> wordBank = toStringList(sectionNode.path("wordBank"));
				String passage = sectionNode.path("passage").asText(null);
				String passageTitle = sectionNode.path("passageTitle").asText(null);
				JsonNode questionNodes = sectionNode.path("questions");
				int sectionQuestionCount = questionNodes.isArray() ? questionNodes.size() : 0;
				int index = 0;
				for (JsonNode qNode : questionNodes) {
					index++;
					Q q = toSkillQuestion(qNode, skillKind, version, grade, term, unit, sectionKey,
							sectionTitle, sectionInstruction, sectionOrder, index, sectionQuestionCount,
							wordBank, passage, passageTitle);
					if (q != null) {
						result.add(q);
					}
				}
			}
			break;
		}
		return result;
	}

	/**
	 * 读取技能题库文件：七年级上册 7a、七年级下册 7b、八年级上册 8a、八年级下册 8b、九年级上册 9a。
	 */
	private JsonNode readSkillBank(String grade, String term) {
		String file;
		if ("七年级".equals(grade) && "上册".equals(term)) {
			file = "7a";
		}
		else if ("七年级".equals(grade) && "下册".equals(term)) {
			file = "7b";
		}
		else if ("八年级".equals(grade) && "上册".equals(term)) {
			file = "8a";
		}
		else if ("八年级".equals(grade) && "下册".equals(term)) {
			file = "8b";
		}
		else if ("九年级".equals(grade) && "上册".equals(term)) {
			file = "9a";
		}
		else {
			return null;
		}
		JsonNode cached = skillBankCache.get(file);
		if (cached != null) {
			return cached;
		}
		try (java.io.InputStream in = new org.springframework.core.io.ClassPathResource(
				"english/skill-questions/" + file + ".json").getInputStream()) {
			JsonNode bank = objectMapper.readTree(in);
			skillBankCache.put(file, bank);
			return bank;
		}
		catch (Exception e) {
			log.warn("英语技能题库加载失败: {}", file, e);
			return null;
		}
	}

	/**
	 * 把技能题库中的一道小题转换为统一组卷结构。
	 */
	private Q toSkillQuestion(JsonNode qNode, String skillKind, String version, String grade, String term,
			String unit, String sectionKey, String sectionTitle, String sectionInstruction, int sectionOrder,
			int sectionQuestionIndex, int sectionQuestionCount, List<String> wordBank, String passage,
			String passageTitle) {
		String rawId = qNode.path("id").asText("");
		if (!StringUtils.hasText(rawId)) {
			return null;
		}
		String key = rawId.startsWith("skill:") ? rawId : "skill:" + rawId;
		int no = qNode.path("no").asInt(sectionQuestionIndex);
		List<String> options = toStringList(qNode.path("options"));
		List<String> underlines = toStringList(qNode.path("underlines"));
		List<String> blanks = toStringList(qNode.path("blanks"));
		List<String> accepts = toStringList(qNode.path("accepts"));
		String answer = qNode.path("answer").asText("");
		if (blanks.isEmpty() && StringUtils.hasText(answer)) {
			blanks = new ArrayList<>(List.of(answer));
		}
		Q q = new Q();
		q.skillKind = skillKind;
		q.sectionKey = sectionKey;
		q.sectionTitle = sectionTitle;
		q.sectionInstruction = sectionInstruction;
		q.sectionOrder = sectionOrder;
		q.sectionQuestionIndex = sectionQuestionIndex;
		q.sectionQuestionCount = sectionQuestionCount;
		q.questionOrder = no;
		q.wordBank = wordBank;
		q.passage = passage;
		q.passageTitle = passageTitle;
		q.optionUnderlines = underlines;
		if ("wordform".equals(skillKind) || "translation".equals(skillKind) || "wordbank".equals(skillKind)) {
			q.blankLabels = blankLabels(qNode, no, blanks.size());
		}
		q.kind = skillKind;
		q.options = options;
		q.answer = answer;
		q.answers = blanks;
		q.analysis = qNode.path("analysis").asText("");
		if ("pronunciation".equals(skillKind)) {
			q.type = SurveySchema.QuestionType.Radio;
		}
		else if ("rewrite".equals(skillKind)) {
			// 句型转换按单词逐个方框作答，交卷仍按整句比较。
			q.type = SurveySchema.QuestionType.FillBlank;
			q.answers = accepts;
		}
		else if ("translation".equals(skillKind)) {
			q.type = SurveySchema.QuestionType.MultipleBlank;
		}
		else if ("wordform".equals(skillKind) || "wordbank".equals(skillKind)) {
			q.type = blanks.size() > 1 ? SurveySchema.QuestionType.MultipleBlank
					: SurveySchema.QuestionType.FillBlank;
		}
		else {
			q.type = SurveySchema.QuestionType.FillBlank;
		}
		if (SurveySchema.QuestionType.FillBlank.equals(q.type)) {
			q.answer = blanks.isEmpty() ? "" : blanks.get(0);
		}
		String stem = qNode.path("stem").asText("");
		if ("rewrite".equals(skillKind)) {
			String requirement = qNode.path("requirement").asText("");
			q.title = (StringUtils.hasText(requirement) ? "（" + requirement + "）\n" : "") + stem;
		}
		else if ("translation".equals(skillKind)) {
			String stemZh = qNode.path("stemZh").asText("");
			q.title = (StringUtils.hasText(stemZh) ? stemZh + "\n" : "") + stem;
		}
		else {
			q.title = StringUtils.hasText(stem) ? stem : "第 " + no + " 题";
		}
		EnglishContentTag tag = new EnglishContentTag();
		tag.setContentKey(key);
		tag.setVersion(version);
		tag.setGrade(grade);
		tag.setTerm(term);
		tag.setUnit(unit);
		tag.setModule(moduleOf(skillKind));
		tag.setQuestionType(questionTypeLabel(skillKind));
		tag.setKnowledgePoint(qNode.path("knowledgePoint").asText(sectionTitle));
		tag.setLanguageSkill(languageSkillOf(skillKind));
		tag.setCognitiveLevel("应用");
		tag.setDistractorStrength("无");
		tag.setDifficultySeed(qNode.path("difficulty").asText("D2"));
		tag.setIsExamQuestion(1);
		q.tag = tag;
		q.module = tag.getModule();
		return q;
	}

	private List<Integer> blankLabels(JsonNode qNode, int no, int blankCount) {
		List<Integer> labels = new ArrayList<>();
		JsonNode node = qNode.path("blankLabels");
		if (node.isArray()) {
			for (JsonNode item : node) {
				labels.add(item.asInt());
			}
			return labels;
		}
		for (int i = 0; i < Math.max(1, blankCount); i++) {
			labels.add(no + i);
		}
		return labels;
	}

	private String moduleOf(String skillKind) {
		if ("pronunciation".equals(skillKind) || "wordbank".equals(skillKind)) {
			return "单词";
		}
		if ("wordform".equals(skillKind)) {
			return "语法";
		}
		return "句式";
	}

	private String questionTypeLabel(String skillKind) {
		if ("pronunciation".equals(skillKind)) {
			return "语音辨析";
		}
		if ("wordform".equals(skillKind)) {
			return "词形填空";
		}
		if ("rewrite".equals(skillKind)) {
			return "句型转换";
		}
		if ("translation".equals(skillKind)) {
			return "汉译英";
		}
		if ("wordbank".equals(skillKind)) {
			return "选词填空";
		}
		return "单元测评";
	}

	private String languageSkillOf(String skillKind) {
		if ("pronunciation".equals(skillKind)) {
			return "语音";
		}
		if ("rewrite".equals(skillKind)) {
			return "语法";
		}
		if ("translation".equals(skillKind)) {
			return "翻译";
		}
		return "词汇";
	}

	private List<String> toStringList(JsonNode node) {
		List<String> result = new ArrayList<>();
		if (node != null && node.isArray()) {
			for (JsonNode item : node) {
				String text = item.asText("");
				if (StringUtils.hasText(text)) {
					result.add(text.trim());
				}
			}
		}
		return result;
	}


	/** 批量加载题目涉及知识点的要点（按名称匹配，缺失时为空 Map）。 */
	private Map<String, List<String>> loadKpPoints(Collection<Q> questions) {
		Set<String> names = questions.stream().map(q -> q.tag.getKnowledgePoint())
				.filter(StringUtils::hasText).map(String::trim).collect(Collectors.toSet());
		if (names.isEmpty()) {
			return Collections.emptyMap();
		}
		Map<String, List<String>> map = new HashMap<>();
		for (KnowledgePoint kp : knowledgePointMapper.selectList(Wrappers.<KnowledgePoint>lambdaQuery()
				.in(KnowledgePoint::getName, names))) {
			map.putIfAbsent(kp.getName(), parseKpPoints(kp.getContent()));
		}
		return map;
	}

	/** 解析知识点 content（{"points":[...]}），异常时返回空列表。 */
	private List<String> parseKpPoints(String content) {
		if (!StringUtils.hasText(content)) {
			return Collections.emptyList();
		}
		try {
			JsonNode points = objectMapper.readTree(content).path("points");
			if (!points.isArray()) {
				return Collections.emptyList();
			}
			List<String> list = new ArrayList<>();
			for (JsonNode node : points) {
				String text = node.asText("");
				if (StringUtils.hasText(text)) {
					list.add(text.trim());
				}
			}
			return list;
		}
		catch (Exception e) {
			log.warn("知识点内容解析失败: {}", content, e);
			return Collections.emptyList();
		}
	}

	/** 题目视图 + 知识点名称与要点（供解析展示）。 */
	private StudentQuestionView toViewWithKp(Q q, Map<String, List<String>> kpPoints) {
		StudentQuestionView view = toView(q);
		String name = q.tag.getKnowledgePoint();
		if (StringUtils.hasText(name)) {
			String key = name.trim();
			view.setKnowledgePointName(key);
			view.setKnowledgePointPoints(kpPoints.getOrDefault(key, Collections.emptyList()));
		}
		return view;
	}

	@Override
	public DetectReportView submit(EnglishUnitPaperSubmitRequest request) {
		if (request == null || !StringUtils.hasText(request.getUnit())
				|| request.getItems() == null || request.getItems().isEmpty()) {
			return new DetectReportView();
		}
		boolean skillPaper = request.getItems().stream()
				.anyMatch(item -> item.getContentKey() != null && item.getContentKey().startsWith("skill:"));
		List<Q> loaded = skillPaper
				? loadSkillQuestions(request.getVersion(), request.getGrade(), request.getTerm(), request.getUnit())
				: loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(), request.getUnit());
		Map<String, Q> questions = loaded.stream()
				.collect(Collectors.toMap(q -> q.tag.getContentKey(), q -> q, (a, b) -> a));
		DetectReportView report = buildReport(request.getVersion(), request.getGrade(), request.getTerm(), questions,
				request.getItems(), Collections.emptyMap(), request.getUnit(), true);
		// 练习结果另存一份：保留最高分、上次答题与错题本；诊断报告仍由学习诊断单独产出
		String userId = SecurityContextUtils.getUserId();
		if (StringUtils.hasText(userId)) {
			// 语法题按单元整体回写「语法单选 / 变形 / 改写」角度，语法通关进度据此计算。
			recordGrammarAnswers(userId, request, questions, report);
			String module = StringUtils.hasText(request.getModule()) ? request.getModule().trim().toLowerCase() : "unit";
			try {
				practiceRecordService.recordFromReport(userId, module, request.getVersion(), request.getGrade(),
						request.getTerm(), request.getUnit(), report);
			}
			catch (Exception e) {
				log.warn("英语练习记录保存失败: {}", e.getMessage());
			}
		}
		return report;
	}

	/**
	 * 语法作答回写：同一单元的语法题共享一个知识点 ID，按题型换算成考察角度。
	 */
	private void recordGrammarAnswers(String userId, EnglishUnitPaperSubmitRequest request, Map<String, Q> questions,
			DetectReportView report) {
		if (report.getDetails() == null || report.getDetails().isEmpty()) {
			return;
		}
		String unitKey = EnglishExamAngle.unitGrammarKey(request.getVersion(), request.getGrade(), request.getTerm(),
				request.getUnit());
		Map<String, DetectReportView.Detail> detailByKey = new HashMap<>();
		for (DetectReportView.Detail detail : report.getDetails()) {
			if (detail.getQuestionId() != null) {
				detailByKey.put(detail.getQuestionId(), detail);
			}
		}
		for (EnglishUnitPaperSubmitRequest.Item item : request.getItems()) {
			Q q = questions.get(item.getContentKey());
			DetectReportView.Detail detail = detailByKey.get(item.getContentKey());
			if (q == null || detail == null || !"语法".equals(q.tag.getModule())) {
				continue;
			}
			boolean correct = Integer.valueOf(1).equals(detail.getCorrect());
			String angle = grammarAngleOf(q.tag.getQuestionType());
			try {
				englishLearningRuleService.recordAnswer(userId, EnglishExamAngle.MODULE_GRAMMAR, unitKey, angle, correct,
						"practice", true);
				ReviewAnswerCommand review = new ReviewAnswerCommand();
				review.setModule(ReviewConsts.MODULE_GRAMMAR);
				review.setKnowledgeId(unitKey);
				review.setAngle(angle);
				review.setDemand(ReviewDemand.of(angle, "practice"));
				review.setCorrect(correct);
				review.setFirstAttempt(true);
				memoryReviewService.recordAnswer(userId, review);
			}
			catch (Exception e) {
				log.warn("语法作答回写失败 unit={} key={}: {}", request.getUnit(), item.getContentKey(), e.getMessage());
			}
		}
	}

	/** 语法题型 → 考察角度。 */
	private String grammarAngleOf(String questionType) {
		String type = questionType == null ? "" : questionType;
		if (type.contains("连词成句") || type.contains("改写")) {
			return EnglishExamAngle.GRAMMAR_REWRITE;
		}
		if (type.contains("变形") || type.contains("填空")) {
			return EnglishExamAngle.GRAMMAR_TRANSFORM;
		}
		if (type.contains("判断")) {
			return EnglishExamAngle.GRAMMAR_JUDGE;
		}
		if (type.contains("规则")) {
			return EnglishExamAngle.GRAMMAR_RULE_ID;
		}
		return EnglishExamAngle.GRAMMAR_CHOICE;
	}

	@Override
	public EnglishDiagnosePaperView diagnosePaper(EnglishDiagnoseRequest request) {
		EnglishDiagnosePaperView paper = new EnglishDiagnosePaperView();
		if (request == null) {
			return paper;
		}
		List<String> units = diagnoseUnits(request);
		if (units.isEmpty()) {
			return paper;
		}
		List<Q> all = new ArrayList<>(loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(), units));
		if (all.isEmpty()) {
			return paper;
		}
		paper.setTitle("英语学习诊断");
		// 诊断只考单词、句式、语法；阅读与完形属专项，不进入诊断。
		List<String> modules = request.getModules() == null || request.getModules().isEmpty()
				? DIAGNOSE_DEFAULT_MODULES : request.getModules();
		all.removeIf(q -> modules.stream().noneMatch(m -> m.equals(q.module)));
		List<String> levels = request.getDifficulties() == null || request.getDifficulties().isEmpty()
				? new ArrayList<>(DIAGNOSE_DEFAULT_LEVELS) : request.getDifficulties().stream()
						.map(this::normalizeDifficulty).distinct().sorted().collect(Collectors.toList());
		levels.retainAll(LEVELS);
		if (all.isEmpty() || levels.isEmpty()) {
			return paper;
		}
		int limit = request.getQuestionCount() == null ? DIAGNOSE_DEFAULT_COUNT
				: Math.max(8, Math.min(request.getQuestionCount(), 40));
		String userId = SecurityContextUtils.getUserId();
		long seed = (userId == null ? 0 : userId.hashCode()) * 31L
				+ java.time.LocalDate.now().toString().hashCode();
		Set<String> used = new LinkedHashSet<>();
		Map<String, List<Q>> byLevel = new LinkedHashMap<>();
		int quota = Math.max(1, limit / levels.size());
		for (String level : levels) {
			List<Q> picked = pickLevel(all, level, quota, used, seed);
			byLevel.put(level, picked);
		}
		// 各档题量不足时，从剩余题目补足总题量。
		int pickedTotal = byLevel.values().stream().mapToInt(List::size).sum();
		if (pickedTotal < limit) {
			List<Q> rest = all.stream().filter(q -> !used.contains(q.tag.getContentKey()))
					.collect(Collectors.toList());
			Collections.shuffle(rest, new Random(seed));
			for (Q q : rest) {
				if (pickedTotal >= limit) {
					break;
				}
				byLevel.computeIfAbsent(normalizeDifficulty(q.tag.getDifficultySeed()), key -> new ArrayList<>()).add(q);
				used.add(q.tag.getContentKey());
				pickedTotal++;
			}
		}
		for (String level : levels) {
			List<Q> picked = byLevel.getOrDefault(level, Collections.emptyList());
			if (picked.isEmpty()) {
				continue;
			}
			EnglishDiagnosePaperView.Section section = new EnglishDiagnosePaperView.Section();
			section.setLevel(level);
			section.setLabel(LEVEL_LABELS.getOrDefault(level, level));
			section.setQuestions(picked.stream().map(this::toView).collect(Collectors.toList()));
			paper.getSections().add(section);
		}
		return paper;
	}

	@Override
	public DetectReportView diagnoseSubmit(EnglishDiagnoseSubmitRequest request) {
		DetectReportView report = new DetectReportView();
		if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
			return report;
		}
		List<String> keys = request.getItems().stream()
				.map(EnglishUnitPaperSubmitRequest.Item::getContentKey)
				.filter(StringUtils::hasText).distinct().collect(Collectors.toList());
		if (keys.isEmpty()) {
			return report;
		}
		Map<String, String> chapterByKey = new LinkedHashMap<>();
		List<EnglishContentTag> tags = tagMapper.selectList(Wrappers.<EnglishContentTag>lambdaQuery()
				.in(EnglishContentTag::getContentKey, keys));
		for (EnglishContentTag tag : tags) {
			if (StringUtils.hasText(tag.getContentKey()) && StringUtils.hasText(tag.getUnit())) {
				chapterByKey.put(tag.getContentKey(), tag.getUnit());
			}
		}
		List<String> units = new ArrayList<>(chapterByKey.values());
		units = units.stream().filter(StringUtils::hasText).distinct().collect(Collectors.toList());
		if (units.isEmpty()) {
			units = unitsFromKeys(keys, request.getTerm());
		}
		if (units.isEmpty()) {
			units = allContentUnits(request.getVersion(), request.getGrade(), request.getTerm());
		}
		Map<String, Q> questions = loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(),
				units).stream().collect(Collectors.toMap(q -> q.tag.getContentKey(), q -> q, (a, b) -> a));
		report = buildReport(request.getVersion(), request.getGrade(), request.getTerm(), questions,
				request.getItems(), chapterByKey, null, true);
		try {
			String userId = SecurityContextUtils.getUserId();
			persistDiagnose(request, report, units, userId);
			report.setTrend(diagnoseTrend(userId));
		}
		catch (Exception e) {
			log.warn("english diagnose: persist record failed, ignored", e);
		}
		return report;
	}

	@Override
	public EnglishDetectPaperView detectPaper(EnglishDetectRequest request) {
		EnglishDetectPaperView paper = new EnglishDetectPaperView();
		if (request == null) {
			return paper;
		}
		List<String> units = request.getUnits() == null || request.getUnits().isEmpty()
				? allContentUnits(request.getVersion(), request.getGrade(), request.getTerm())
				: request.getUnits().stream().filter(StringUtils::hasText).map(String::trim)
						.distinct().collect(Collectors.toList());
		if (units.isEmpty()) {
			return paper;
		}
		List<Q> all = loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(), units);
		// 检测只考单词、句式、语法；阅读属专项练习。
		all.removeIf(q -> !MODULES.contains(q.module));
		if (StringUtils.hasText(request.getDifficulty())) {
			Set<String> allowed = difficultyLevels(request.getDifficulty());
			all.removeIf(q -> !allowed.contains(normalizeDifficulty(q.tag.getDifficultySeed())));
		}
		int limit = request.getQuestionCount() == null ? 10
				: Math.max(1, Math.min(request.getQuestionCount(), 40));
		long seed = (SecurityContextUtils.getUserId() == null ? 0 : SecurityContextUtils.getUserId().hashCode())
				* 31L + java.time.LocalDate.now().toString().hashCode();
		Collections.shuffle(all, new Random(seed));
		// 单元轮转取题，尽量覆盖不同单元
		List<Q> picked = new ArrayList<>(limit);
		Set<String> pickedUnits = new LinkedHashSet<>();
		for (int round = 0; round < 2 && picked.size() < limit; round++) {
			for (Q q : all) {
				if (picked.size() >= limit) {
					break;
				}
				if (picked.contains(q)) {
					continue;
				}
				if (round == 0 && !pickedUnits.add(q.tag.getUnit())) {
					continue;
				}
				picked.add(q);
			}
		}
		paper.setQuestions(picked.stream().map(this::toView).collect(Collectors.toList()));
		// 完形：仅在已有缓存时附加，整篇作为一道大题。
		if (!Boolean.FALSE.equals(request.getIncludeCloze())) {
			for (String unit : units) {
				EnglishClozeView cloze = cachedCloze(request.getVersion(), request.getGrade(), request.getTerm(), unit);
				if (cloze == null) {
					continue;
				}
				EnglishClozeView paperCloze = objectMapper.convertValue(cloze, EnglishClozeView.class);
				if (paperCloze.getBlanks() != null) {
					for (EnglishClozeView.Blank blank : paperCloze.getBlanks()) {
						blank.setAnswerIndex(null);
						blank.setExplanation(null);
					}
				}
				paper.setCloze(paperCloze);
				paper.setClozeUnit(unit);
				break;
			}
		}
		return paper;
	}

	@Override
	public DetectReportView detectSubmit(EnglishDetectSubmitRequest request) {
		DetectReportView report = new DetectReportView();
		if (request == null) {
			return report;
		}
		List<EnglishUnitPaperSubmitRequest.Item> items = request.getItems() == null
				? Collections.emptyList() : request.getItems();
		if (!items.isEmpty()) {
			List<String> keys = items.stream().map(EnglishUnitPaperSubmitRequest.Item::getContentKey)
					.filter(StringUtils::hasText).distinct().collect(Collectors.toList());
			Map<String, String> chapterByKey = new LinkedHashMap<>();
			List<EnglishContentTag> tags = tagMapper.selectList(Wrappers.<EnglishContentTag>lambdaQuery()
					.in(EnglishContentTag::getContentKey, keys));
			for (EnglishContentTag tag : tags) {
				if (StringUtils.hasText(tag.getContentKey()) && StringUtils.hasText(tag.getUnit())) {
					chapterByKey.put(tag.getContentKey(), tag.getUnit());
				}
			}
			List<String> units = request.getUnits() == null || request.getUnits().isEmpty()
					? unitsFromKeys(keys, request.getTerm()) : request.getUnits().stream().filter(StringUtils::hasText).map(String::trim)
							.distinct().collect(Collectors.toList());
			if (units.isEmpty()) {
				units = allContentUnits(request.getVersion(), request.getGrade(), request.getTerm());
			}
			Map<String, Q> questions = loadQuestions(request.getVersion(), request.getGrade(), request.getTerm(), units)
					.stream().collect(Collectors.toMap(q -> q.tag.getContentKey(), q -> q, (a, b) -> a));
			report = buildReport(request.getVersion(), request.getGrade(), request.getTerm(), questions,
					items, chapterByKey, null, false);
		}
		appendClozeReport(report, request);
		report.setDetectType("STAGE");
		return report;
	}

	/**
	 * 完形整篇判分：15 空计入报告总题数与逐题解析。
	 */
	private void appendClozeReport(DetectReportView report, EnglishDetectSubmitRequest request) {
		if (!StringUtils.hasText(request.getClozeUnit())) {
			return;
		}
		EnglishClozeView cloze = cachedCloze(request.getVersion(), request.getGrade(), request.getTerm(),
				request.getClozeUnit());
		if (cloze == null || cloze.getBlanks() == null || cloze.getBlanks().isEmpty()) {
			return;
		}
		String title = StringUtils.hasText(cloze.getTitle()) ? cloze.getTitle() : "完形填空";
		Map<String, Integer> clozeAnswers = request.getClozeAnswers() == null ? Collections.emptyMap()
				: request.getClozeAnswers();
		int correctCount = 0;
		int total = 0;
		for (EnglishClozeView.Blank blank : cloze.getBlanks()) {
			if (blank.getNo() == null || blank.getOptions() == null || blank.getOptions().isEmpty()) {
				continue;
			}
			Integer student = clozeAnswers.get(String.valueOf(blank.getNo()));
			int answer = blank.getAnswerIndex() == null ? -1 : blank.getAnswerIndex();
			boolean right = student != null && student == answer;
			total++;
			if (right) {
				correctCount++;
			}
			DetectReportView.Detail detail = new DetectReportView.Detail();
			detail.setQuestionId("cloze:" + request.getClozeUnit() + ":" + blank.getNo());
			detail.setChapter("完形填空");
			detail.setKnowledgePoint(title);
			detail.setQuestionType("Radio");
			detail.setCorrect(right ? 1 : 0);
			detail.setMastery(right ? "掌握" : "漏洞");
			detail.setScore(right ? 100 : 0);
			if (answer >= 0 && answer < blank.getOptions().size()) {
				detail.setCorrectAnswers(List.of(blank.getOptions().get(answer)));
			}
			detail.setStudentAnswer(student != null && student >= 0 && student < blank.getOptions().size()
					? blank.getOptions().get(student) : "（未作答）");
			detail.setAnalysis(blank.getExplanation());
			detail.setTip(EnglishExplainHint.cloze(blank.getOptions(), blank.getExplanation())[1]);
			report.getDetails().add(detail);
		}
		if (total == 0) {
			return;
		}
		DetectReportView.ChapterStat chapter = new DetectReportView.ChapterStat();
		chapter.setName("完形填空");
		chapter.setCorrect(correctCount);
		chapter.setTotal(total);
		chapter.setAccuracy(Math.round(correctCount * 100f / total));
		report.getChapterStats().add(chapter);
		report.setTotal(report.getTotal() + total);
		report.setCorrect(report.getCorrect() + correctCount);
		report.setMastered(report.getMastered() + correctCount);
		report.setFlawed(report.getFlawed() + (total - correctCount));
		if (report.getTotal() > 0) {
			report.setAccuracy(Math.round(report.getCorrect() * 100f / report.getTotal()));
		}
	}

	/** 读取指定单元已缓存的完形（带答案，选项顺序与完形页一致）；无缓存返回 null。 */
	private EnglishClozeView cachedCloze(String version, String grade, String term, String unit) {
		EnglishScenarioPack pack = scenarioPackMapper.selectOne(Wrappers.<EnglishScenarioPack>lambdaQuery()
				.eq(EnglishScenarioPack::getVersion, version)
				.eq(EnglishScenarioPack::getGrade, grade)
				.eq(EnglishScenarioPack::getTerm, term)
				.eq(EnglishScenarioPack::getUnit, unit)
				.last("limit 1"));
		if (pack == null || !StringUtils.hasText(pack.getClozeContent())) {
			return null;
		}
		try {
			JsonNode root = objectMapper.readTree(pack.getClozeContent());
			JsonNode article = root.path("articles");
			if (article.isArray() && article.size() > 0) {
				article = article.get(0);
			}
			else if (!article.isObject()) {
				article = root;
			}
			EnglishClozeView view = objectMapper.treeToValue(article, EnglishClozeView.class);
			if (view.getBlanks() == null) {
				return null;
			}
			for (EnglishClozeView.Blank blank : view.getBlanks()) {
				if (blank.getOptions() == null) {
					blank.setOptions(new ArrayList<>());
				}
				String key = "cloze:" + view.getTitle() + ":" + blank.getNo() + ":"
						+ String.join("|", blank.getOptions());
				blank.setAnswerIndex(EnglishOptionShuffler.shuffle(blank.getOptions(), blank.getAnswerIndex(), key));
			}
			return view;
		}
		catch (Exception e) {
			log.warn("english detect cloze parse failed: {}", e.getMessage());
			return null;
		}
	}

	/**
	 * 内容键里的单元：format = 模块:版本:年级:册别:单元:...，模块名自身可能带冒号，
	 * 因此按册别定位单元，取不到时再找 Unit/Module/Welcome/Starter 开头的片段。
	 */
	private List<String> unitsFromKeys(List<String> keys, String term) {
		Set<String> units = new LinkedHashSet<>();
		for (String key : keys) {
			if (!StringUtils.hasText(key)) {
				continue;
			}
			String[] parts = key.split(":");
			String unit = null;
			if (StringUtils.hasText(term)) {
				for (int i = 0; i + 1 < parts.length; i++) {
					if (term.trim().equals(parts[i])) {
						unit = parts[i + 1];
						break;
					}
				}
			}
			if (!StringUtils.hasText(unit)) {
				for (String part : parts) {
					String lower = part.toLowerCase(java.util.Locale.ROOT);
					if (lower.startsWith("unit ") || lower.startsWith("module ")
							|| lower.startsWith("welcome") || lower.startsWith("starter")) {
						unit = part;
						break;
					}
				}
			}
			if (StringUtils.hasText(unit)) {
				units.add(unit.trim());
			}
		}
		return new ArrayList<>(units);
	}

	/** 当前版本/年级/册别下全部有内容的单元。 */
	private List<String> allContentUnits(String version, String grade, String term) {
		List<EnglishContentTag> tags = tagMapper.selectList(Wrappers.<EnglishContentTag>lambdaQuery()
				.select(EnglishContentTag::getUnit)
				.eq(StringUtils.hasText(version), EnglishContentTag::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishContentTag::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishContentTag::getTerm, term));
		List<String> units = tags.stream().map(EnglishContentTag::getUnit).filter(StringUtils::hasText)
				.map(String::trim).distinct().sorted().collect(Collectors.toList());
		// 标签表只覆盖部分历史内容，缺失时从词库/句库/语法目录反推真实单元。
		if (units.isEmpty() && StringUtils.hasText(version) && StringUtils.hasText(grade)
				&& StringUtils.hasText(term)) {
			units = englishUnitService.listByBook(version, grade, term).stream()
					.map(cn.wisestar.server.domain.dto.english.EnglishUnitView::getUnit)
					.filter(StringUtils::hasText).map(String::trim).distinct().sorted()
					.collect(Collectors.toList());
		}
		return units;
	}

	/**
	 * 诊断卷可选单元：显式指定优先，否则取当前版本/年级/册别的全部单元。
	 */
	private List<String> diagnoseUnits(EnglishDiagnoseRequest request) {
		if (request.getUnits() != null && !request.getUnits().isEmpty()) {
			return request.getUnits().stream().filter(StringUtils::hasText).map(String::trim)
					.distinct().collect(Collectors.toList());
		}
		return allContentUnits(request.getVersion(), request.getGrade(), request.getTerm());
	}

	/**
	 * 按难度档取题：优先命中该档，题量不足用最近难度补位；同档内按单元轮转，
	 * 让诊断卷覆盖更多单元，避免集中在同一单元。
	 */
	private List<Q> pickLevel(List<Q> all, String level, int count, Set<String> used, long seed) {
		List<Q> pool = all.stream()
				.filter(q -> !used.contains(q.tag.getContentKey()))
				.filter(q -> level.equalsIgnoreCase(q.tag.getDifficultySeed()))
				.collect(Collectors.toList());
		Collections.shuffle(pool, new Random(seed + level.hashCode()));
		List<Q> ordered = new ArrayList<>(pool);
		List<Q> rest = all.stream()
				.filter(q -> !used.contains(q.tag.getContentKey()) && !ordered.contains(q))
				.sorted((a, b) -> Integer.compare(
						Math.abs(difficultyRank(a.tag.getDifficultySeed()) - difficultyRank(level)),
						Math.abs(difficultyRank(b.tag.getDifficultySeed()) - difficultyRank(level))))
				.collect(Collectors.toList());
		ordered.addAll(rest);
		List<Q> picked = new ArrayList<>(count);
		Set<String> pickedUnits = new LinkedHashSet<>();
		// 第一轮优先取未出现过的单元，第二轮放开单元限制补足题量
		for (int round = 0; round < 2 && picked.size() < count; round++) {
			for (Q q : ordered) {
				if (picked.size() >= count) {
					break;
				}
				if (picked.contains(q)) {
					continue;
				}
				String unit = q.tag.getUnit();
				if (round == 0 && !pickedUnits.add(unit)) {
					continue;
				}
				picked.add(q);
			}
		}
		picked.forEach(q -> used.add(q.tag.getContentKey()));
		return picked;
	}

	/**
	 * 统一报告聚合：逐题三态判分，输出章节/知识点/模块/能力维度统计，并按需入账学情。
	 */
	private DetectReportView buildReport(String version, String grade, String term, Map<String, Q> questions,
			List<EnglishUnitPaperSubmitRequest.Item> items, Map<String, String> chapterByKey,
			String defaultChapter, boolean recordEvaluation) {
		DetectReportView report = new DetectReportView();
		Map<String, int[]> chapterAgg = new LinkedHashMap<>();
		Map<String, int[]> kpAgg = new LinkedHashMap<>();
		Map<String, String> kpChapter = new LinkedHashMap<>();
		Map<String, int[]> moduleAgg = new LinkedHashMap<>();
		Map<String, List<Integer>> evalScores = new LinkedHashMap<>();
		Map<String, int[]> skillAgg = new LinkedHashMap<>();
		Map<String, int[]> cognitiveAgg = new LinkedHashMap<>();
		Map<String, int[]> typeAgg = new LinkedHashMap<>();
		Map<String, int[]> difficultyAgg = new LinkedHashMap<>();
		Map<String, List<String>> kpPoints = loadKpPoints(questions.values());
		for (EnglishUnitPaperSubmitRequest.Item item : items) {
			Q q = questions.get(item.getContentKey());
			if (q == null) {
				continue;
			}
			String chapter = chapterByKey.getOrDefault(q.tag.getContentKey(), defaultChapter);
			if (!StringUtils.hasText(chapter)) {
				chapter = q.tag.getUnit();
			}
			EnglishBehaviorJudge.Mastery mastery = behavior(q, item);
			int score = mastery.getScore();
			DetectReportView.Detail detail = new DetectReportView.Detail();
			detail.setQuestionId(q.tag.getContentKey());
			detail.setChapter(chapter);
			detail.setKnowledgePoint(q.tag.getKnowledgePoint());
			detail.setQuestionType(q.type.name());
			detail.setMastery(mastery.getLabel());
			detail.setScore(score);
			detail.setCorrect(mastery == EnglishBehaviorJudge.Mastery.MASTERED ? 1 : 0);
			detail.setQuestion(toViewWithKp(q, kpPoints));
			detail.setCorrectAnswers(q.correctAnswers());
			detail.setStudentAnswer(formatStudentAnswer(q, item.getAnswer()));
			detail.setAnalysis(q.analysis);
			detail.setTip(EnglishExplainHint.questionTip(q.module, q.type == null ? null : q.type.name()));
			report.getDetails().add(detail);

			int[] ch = chapterAgg.computeIfAbsent(chapter, k -> new int[3]);
			ch[0] += 1;
			ch[2] += score;
			if (mastery == EnglishBehaviorJudge.Mastery.MASTERED) {
				ch[1] += 1;
			}
			String kpKey = chapter + "|" + q.tag.getKnowledgePoint();
			int[] kp = kpAgg.computeIfAbsent(kpKey, k -> new int[3]);
			kp[0] += 1;
			kp[2] += score;
			if (mastery == EnglishBehaviorJudge.Mastery.MASTERED) {
				kp[1] += 1;
			}
			kpChapter.put(kpKey, chapter);
			int[] module = moduleAgg.computeIfAbsent(q.tag.getModule(), k -> new int[3]);
			module[0] += 1;
			module[2] += score;
			if (mastery == EnglishBehaviorJudge.Mastery.MASTERED) {
				module[1] += 1;
			}
			evalScores.computeIfAbsent(chapter + "|" + q.tag.getModule(), k -> new ArrayList<>()).add(score);
			accumulate(skillAgg, q.tag.getLanguageSkill(), mastery, score);
			accumulate(cognitiveAgg, q.tag.getCognitiveLevel(), mastery, score);
			accumulate(typeAgg, q.tag.getQuestionType(), mastery, score);
			accumulate(difficultyAgg, q.tag.getDifficultySeed(), mastery, score);
		}
		int total = report.getDetails().size();
		int correctCount = (int) report.getDetails().stream()
				.filter(d -> d.getCorrect() != null && d.getCorrect() == 1).count();
		report.setTotal(total);
		report.setCorrect(correctCount);
		report.setAccuracy(total == 0 ? 0 : Math.round(correctCount * 100f / total));
		report.setMastered((int) report.getDetails().stream()
				.filter(d -> "掌握".equals(d.getMastery())).count());
		report.setUnstable((int) report.getDetails().stream()
				.filter(d -> "不稳定".equals(d.getMastery())).count());
		report.setFlawed((int) report.getDetails().stream()
				.filter(d -> "漏洞".equals(d.getMastery())).count());
		report.setMasteryScore(total == 0 ? 0
				: (int) Math.round(report.getDetails().stream()
						.mapToInt(d -> d.getScore() == null ? 0 : d.getScore()).sum() / (double) total));

		chapterAgg.forEach((name, stat) -> {
			DetectReportView.ChapterStat chapterStat = new DetectReportView.ChapterStat();
			chapterStat.setName(name);
			chapterStat.setTotal(stat[0]);
			chapterStat.setCorrect(stat[1]);
			chapterStat.setAccuracy(stat[0] == 0 ? 0 : Math.round(stat[1] * 100f / stat[0]));
			report.getChapterStats().add(chapterStat);
		});

		List<DetectReportView.WeakPoint> weakPoints = new ArrayList<>();
		kpAgg.forEach((key, stat) -> {
			int wrong = stat[0] - stat[1];
			// 与薄弱阈值对齐：加权得分（掌握 100 / 不稳定 60 / 漏洞 0）低于阈值才列为薄弱
			if (wrong <= 0 || stat[2] >= EvaluationServiceImpl.WEAK_THRESHOLD * stat[0]) {
				return;
			}
			DetectReportView.WeakPoint wp = new DetectReportView.WeakPoint();
			wp.setName(key.substring(key.indexOf('|') + 1));
			wp.setChapter(kpChapter.get(key));
			wp.setTotal(stat[0]);
			wp.setCorrect(stat[1]);
			wp.setWrong(wrong);
			wp.setAccuracy(stat[0] == 0 ? 0 : Math.round(stat[1] * 100f / stat[0]));
			weakPoints.add(wp);
		});
		weakPoints.sort((a, b) -> Integer.compare(a.getAccuracy(), b.getAccuracy()));
		report.setWeakPoints(weakPoints);
		report.setModuleStats(dimensionStats(moduleAgg));
		report.setSkillStats(dimensionStats(skillAgg));
		report.setCognitiveStats(dimensionStats(cognitiveAgg));
		report.setTypeStats(dimensionStats(typeAgg));
		report.setDifficultyStats(dimensionStats(difficultyAgg));

		if (recordEvaluation) {
			String userId = SecurityContextUtils.getUserId();
			evalScores.forEach((key, scores) -> {
				int split = key.indexOf('|');
				if (split <= 0 || split >= key.length() - 1) {
					return;
				}
				practiceEvaluator.recordScores(userId, version, grade, term,
						key.substring(0, split), key.substring(split + 1), scores);
			});
		}
		return report;
	}

	/**
	 * 落学习诊断记录（detect_type=DIAG），学习趋势据此聚合。
	 */
	private void persistDiagnose(EnglishDiagnoseSubmitRequest request, DetectReportView report,
			List<String> units, String userId) {
		if (!StringUtils.hasText(userId)) {
			return;
		}
		String clientToken = request.getClientToken();
		if (StringUtils.hasText(clientToken)) {
			DetectRecord existing = detectRecordMapper.selectOne(Wrappers.<DetectRecord>lambdaQuery()
					.eq(DetectRecord::getStudentId, userId)
					.eq(DetectRecord::getClientToken, clientToken).last("limit 1"));
			if (existing != null) {
				report.setRecordId(existing.getId());
				return;
			}
		}
		Subject subject = subjectMapper.selectOne(Wrappers.<Subject>lambdaQuery()
				.eq(Subject::getCode, "ENGLISH").last("limit 1"));
		DetectRecord record = new DetectRecord();
		record.setStudentId(userId);
		record.setSubjectId(subject == null ? null : subject.getId());
		record.setSubjectName(subject == null ? "英语" : subject.getName());
		record.setGrade(request.getGrade());
		record.setTerm(request.getTerm());
		record.setSemester(StudentRewardConstants.currentSemester());
		record.setDetectType("DIAG");
		record.setIsBaseline(false);
		record.setChapterNames(toJson(units));
		record.setQuestionCount(request.getItems() == null ? report.getTotal() : request.getItems().size());
		record.setTotal(report.getTotal());
		record.setCorrectCount(report.getCorrect());
		record.setAccuracy(report.getAccuracy());
		record.setDurationMs(request.getDurationMs());
		record.setWeakPoints(toJson(report.getWeakPoints()));
		record.setDetails(toJson(report.getDetails()));
		record.setClientToken(clientToken);
		detectRecordMapper.insert(record);
		report.setRecordId(record.getId());
		report.setDetectType("DIAG");
	}

	/**
	 * 学习趋势：最近 8 次诊断的加权得分与正确率（按时间升序）。
	 */
	private List<DetectReportView.TrendPoint> diagnoseTrend(String userId) {
		if (!StringUtils.hasText(userId)) {
			return Collections.emptyList();
		}
		Subject subject = subjectMapper.selectOne(Wrappers.<Subject>lambdaQuery()
				.eq(Subject::getCode, "ENGLISH").last("limit 1"));
		if (subject == null) {
			return Collections.emptyList();
		}
		List<DetectRecord> records = detectRecordMapper.selectList(Wrappers.<DetectRecord>lambdaQuery()
				.eq(DetectRecord::getStudentId, userId)
				.eq(DetectRecord::getSubjectId, subject.getId())
				.eq(DetectRecord::getDetectType, "DIAG")
				.orderByDesc(DetectRecord::getCreateAt)
				.last("limit 8"));
		Collections.reverse(records);
		List<DetectReportView.TrendPoint> trend = new ArrayList<>(records.size());
		for (DetectRecord record : records) {
			DetectReportView.TrendPoint point = new DetectReportView.TrendPoint();
			point.setAccuracy(record.getAccuracy() == null ? 0 : record.getAccuracy());
			point.setTotal(record.getTotal() == null ? 0 : record.getTotal());
			point.setMasteryScore(masteryScore(record.getDetails()));
			Date createAt = record.getCreateAt();
			point.setDate(createAt == null ? ""
					: createAt.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().format(TREND_DATE));
			trend.add(point);
		}
		return trend;
	}

	/**
	 * 序列化为 JSON，失败时返回 null（落库失败不阻断报告返回）。
	 */
	private String toJson(Object value) {
		if (value == null) {
			return null;
		}
		try {
			return objectMapper.writeValueAsString(value);
		}
		catch (Exception e) {
			log.warn("english diagnose: serialize json failed, ignored", e);
			return null;
		}
	}

	/**
	 * 从历史诊断明细中重算加权得分（掌握 100 / 不稳定 60 / 漏洞 0）。
	 */
	private int masteryScore(String detailsJson) {
		if (!StringUtils.hasText(detailsJson)) {
			return 0;
		}
		try {
			List<DetectReportView.Detail> details = objectMapper.readValue(detailsJson,
					new TypeReference<List<DetectReportView.Detail>>() {
					});
			if (details.isEmpty()) {
				return 0;
			}
			int sum = details.stream().mapToInt(d -> d.getScore() == null ? 0 : d.getScore()).sum();
			return Math.round(sum / (float) details.size());
		}
		catch (Exception e) {
			log.warn("english diagnose: parse trend details failed, ignored", e);
			return 0;
		}
	}

	/**
	 * 维度聚合：total / 全对数 / 三态得分。
	 */
	private void accumulate(Map<String, int[]> agg, String name, EnglishBehaviorJudge.Mastery mastery,
			int score) {
		if (!StringUtils.hasText(name)) {
			return;
		}
		int[] stat = agg.computeIfAbsent(name.trim(), k -> new int[3]);
		stat[0] += 1;
		stat[2] += score;
		if (mastery == EnglishBehaviorJudge.Mastery.MASTERED) {
			stat[1] += 1;
		}
	}

	/**
	 * 维度聚合结果按题量降序输出。
	 */
	private List<DetectReportView.DimensionStat> dimensionStats(Map<String, int[]> agg) {
		List<DetectReportView.DimensionStat> stats = new ArrayList<>(agg.size());
		agg.forEach((name, stat) -> {
			DetectReportView.DimensionStat item = new DetectReportView.DimensionStat();
			item.setName(name);
			item.setTotal(stat[0]);
			item.setCorrect(stat[1]);
			item.setAccuracy(stat[0] == 0 ? 0 : Math.round(stat[1] * 100f / stat[0]));
			item.setMasteryScore(stat[0] == 0 ? 0 : Math.round(stat[2] / (float) stat[0]));
			stats.add(item);
		});
		stats.sort((a, b) -> Integer.compare(b.getTotal(), a.getTotal()));
		return stats;
	}

	/**
	 * 跨单元加载题目：诊断卷按单元循环读取后合并，供三档难度抽题。
	 */
	private List<Q> loadQuestions(String version, String grade, String term, List<String> units) {
		List<Q> result = new ArrayList<>();
		for (String unit : units) {
			result.addAll(loadQuestions(version, grade, term, unit));
		}
		return result;
	}

	/**
	 * 按内容键回读句子包/情景包，组装成可组卷的题目。
	 */
	private List<Q> loadQuestions(String version, String grade, String term, String unit) {
		Set<String> scope = vocabScope.allowed(version, grade, term, unit);
		Map<String, Q> sentence = loadSentenceQuestions(version, grade, term, unit, scope);
		Map<String, Q> all = new HashMap<>(sentence);
		List<EnglishContentTag> tags = tagMapper.selectList(Wrappers.<EnglishContentTag>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishContentTag::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishContentTag::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishContentTag::getTerm, term)
				.eq(EnglishContentTag::getUnit, unit)
				.eq(EnglishContentTag::getIsExamQuestion, 1)
				.orderByAsc(EnglishContentTag::getContentKey));
		List<Q> result = new ArrayList<>(tags.size());
		for (EnglishContentTag tag : tags) {
			Q q = all.get(tag.getContentKey());
			if (q != null) {
				// 打标文件个别情景标题带「情景标题N：」前缀或「情景标题(X)」包裹，
				// 统一收敛为纯标题，避免同一情景被拆成多个知识点。
				tag.setKnowledgePoint(normalizeKnowledgePoint(tag.getKnowledgePoint()));
				// 句子包统一归入「句式」板块，与句式改写、情景选原句一起组成句型路径。
				if ("句子".equals(tag.getModule())) {
					tag.setModule("句式");
				}
				q.tag = tag;
				q.module = tag.getModule();
				result.add(q);
			}
		}
		// 在前三板块之外补充由单元句子/语法例句即时派生的融合题：
		// 单词选词填空、句式原句挖空/换人称/情景选原句、语法变形。
		for (EnglishFusionQuestionFactory.DerivedQuestion item : fusionQuestionFactory.build(
				version, grade, term, unit)) {
			if (!all.containsKey(item.key()) && result.stream()
					.noneMatch(q -> item.key().equals(q.tag.getContentKey()))) {
				result.add(derivedQuestion(item, version, grade, term, unit));
			}
		}
		// 追加中考真题题库中命中本单元的题目（来源见 exam-questions.json 的 source 字段）。
		for (Q exam : loadExamQuestions(version, grade, term, unit)) {
			if (result.stream().noneMatch(q -> q.tag.getContentKey().equals(exam.tag.getContentKey()))) {
				result.add(exam);
			}
		}
		// 小学（外研版）章节练习追加语音辨析：题型池按本册单词音标即时生成，不落库。
		if (isPrimary(version, grade)) {
			result.addAll(buildPrimaryPronunciations(version, grade, term, unit));
		}
		return result;
	}

	/**
	 * 模块题量配额：初中均分；小学按「单词 2 : 句式 2 : 语法 1」加权，突出单词与课本原句。
	 */
	private List<Integer> allocateModuleSlots(List<String> order, int limit, boolean primary) {
		List<Integer> slots = new ArrayList<>(Collections.nCopies(order.size(), 0));
		if (order.isEmpty()) {
			return slots;
		}
		if (!primary) {
			int base = limit / order.size();
			int remainder = limit % order.size();
			for (int i = 0; i < order.size(); i++) {
				slots.set(i, base + (i < remainder ? 1 : 0));
			}
			return slots;
		}
		int totalWeight = 0;
		for (String module : order) {
			totalWeight += moduleWeight(module);
		}
		int assigned = 0;
		for (int i = 0; i < order.size(); i++) {
			int value = totalWeight == 0 ? 0
					: (int) Math.floor(limit * (double) moduleWeight(order.get(i)) / totalWeight);
			slots.set(i, value);
			assigned += value;
		}
		for (int i = 0; assigned < limit; i = (i + 1) % order.size()) {
			slots.set(i, slots.get(i) + 1);
			assigned++;
		}
		return slots;
	}

	private int moduleWeight(String module) {
		return "语法".equals(module) ? 1 : 2;
	}

	private static boolean isPrimary(String version, String grade) {
		return "外研版".equals(version) && PRIMARY_GRADES.contains(grade);
	}

	/**
	 * 小学语音辨析：从本册单词音标里按字母组合找「同组异音」，组成 3:1 的最小对立选择题。
	 * 同一单元多次组卷/交卷必须得到同一批题，随机数固定用单元维度种子。
	 */
	private List<Q> buildPrimaryPronunciations(String version, String grade, String term, String unit) {
		List<EnglishWord> words = wordMapper.selectList(Wrappers.<EnglishWord>lambdaQuery()
				.eq(EnglishWord::getVersion, version)
				.eq(EnglishWord::getGrade, grade)
				.eq(EnglishWord::getTerm, term)
				.orderByAsc(EnglishWord::getId));
		if (words.isEmpty()) {
			return Collections.emptyList();
		}
		Set<String> unitWords = new HashSet<>();
		List<WordPhon> pool = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (EnglishWord word : words) {
			if (word == null) {
				continue;
			}
			String spell = word.getSpell() == null ? "" : word.getSpell().trim();
			// 只收纯小写单词：专有名词、缩写与短语不适合做语音辨析。
			if (!spell.matches("[a-z]{2,}")) {
				continue;
			}
			String phonetic = word.getPhonetic() == null ? "" : word.getPhonetic().trim();
			if (phonetic.length() < 3) {
				continue;
			}
			if (unit.equals(word.getUnit())) {
				unitWords.add(spell);
			}
			if (seen.add(spell)) {
				pool.add(new WordPhon(spell, phonetic));
			}
		}
		if (pool.size() < 4) {
			return Collections.emptyList();
		}
		List<Q> result = new ArrayList<>();
		Set<String> used = new HashSet<>();
		Set<String> usedOptionSets = new HashSet<>();
		Random random = new Random(Objects.hash(version, grade, term, unit));
		int index = 0;
		for (int round = 0; round < 6 && result.size() < 6; round++) {
			for (PronPattern pattern : PRON_PATTERNS) {
				Map<String, List<String>> buckets = new LinkedHashMap<>();
				for (WordPhon item : pool) {
					if (countOccurrences(item.spell(), pattern.letters()) != 1) {
						continue;
					}
					String symbol = matchedSound(item.spell(), item.phonetic(), pattern);
					if (symbol != null) {
						buckets.computeIfAbsent(symbol, key -> new ArrayList<>()).add(item.spell());
					}
				}
				if (buckets.size() < 2) {
					continue;
				}
				List<String> symbols = new ArrayList<>(buckets.keySet());
				symbols.sort((a, b) -> Integer.compare(buckets.get(b).size(), buckets.get(a).size()));
				String major = symbols.get(0);
				if (buckets.get(major).size() < 3) {
					continue;
				}
				for (int i = 1; i < symbols.size() && result.size() < 6; i++) {
					String minor = symbols.get(i);
					List<String> majorWords = pickUnused(buckets.get(major), used, unitWords, random, 3);
					List<String> minorWords = pickUnused(buckets.get(minor), used, unitWords, random, 1);
					if (majorWords.size() < 3 || minorWords.isEmpty()) {
						continue;
					}
					List<String> chosen = new ArrayList<>(majorWords);
					chosen.add(minorWords.get(0));
					// 首轮优先本单元单词，保证章节练习跟当前单元强相关。
					if (round == 0 && chosen.stream().filter(unitWords::contains).count() < 2) {
						continue;
					}
					String answer = minorWords.get(0);
					List<String> options = new ArrayList<>(chosen);
					Collections.shuffle(options, random);
					if (!usedOptionSets.add(String.join("|", options))) {
						continue;
					}
					used.addAll(chosen);
					result.add(pronQuestion(version, grade, term, unit, index++, pattern.letters(), major, minor,
							options, answer));
				}
			}
		}
		return result;
	}

	private List<String> pickUnused(List<String> words, Set<String> used, Set<String> unitWords, Random random,
			int count) {
		List<String> candidates = words.stream().filter(word -> !used.contains(word))
				.collect(Collectors.toCollection(ArrayList::new));
		Collections.shuffle(candidates, random);
		// 稳定排序会把本单元单词提前，同时保留同组内的随机顺序。
		candidates.sort((a, b) -> Boolean.compare(unitWords.contains(b), unitWords.contains(a)));
		return candidates.subList(0, Math.min(count, candidates.size()));
	}

	private int countOccurrences(String text, String letters) {
		int first = text.indexOf(letters);
		if (first < 0) {
			return 0;
		}
		return text.indexOf(letters, first + letters.length()) >= 0 ? 2 : 1;
	}

	/**
	 * 解析单词音标，按「字母组合恰好只对应一个允许读音」判定；出现多个读音说明该词不适合
	 * 做辨析（如 with 的 /ð/ 与 /θ/、again 的 /e/），直接跳过，保证答案唯一。
	 * 带 r 的字母组合只认「元音 + r」中的元音，避免 tomorrow 的 /ɑːr/ 被当成 or。
	 */
	private String matchedSound(String spell, String phonetic, PronPattern pattern) {
		if (!spell.contains(pattern.letters())) {
			return null;
		}
		if (!StringUtils.hasText(phonetic) || spell.equals(pattern.letters())
				|| phonetic.contains(";") || phonetic.contains("/") || phonetic.contains(",")) {
			return null;
		}
		if (!validPatternPosition(spell, pattern)) {
			return null;
		}
		List<String> tokens = parsePhonemes(phonetic);
		Set<String> found = new LinkedHashSet<>();
		boolean rPattern = pattern.letters().endsWith("r");
		for (int i = 0; i < tokens.size(); i++) {
			String token = tokens.get(i);
			if (!pattern.sounds().contains(token)) {
				continue;
			}
			if (rPattern && !(i + 1 < tokens.size() && "r".equals(tokens.get(i + 1)))) {
				continue;
			}
			// real 的 ea 是 /iːə/，跨两个音节，不按 /iː/ 归组。
			if ("ea".equals(pattern.letters()) && "iː".equals(token)
					&& i + 1 < tokens.size() && "ə".equals(tokens.get(i + 1))) {
				continue;
			}
			found.add(token);
		}
		return found.size() == 1 ? found.iterator().next() : null;
	}

	/**
	 * 只看字母组合独立成组的词：board 的 ar、colour 的 ur、door 的 or 是更大元音组合的一部分，
	 * 画线会误导，直接跳过。
	 */
	private boolean validPatternPosition(String spell, PronPattern pattern) {
		int pos = spell.indexOf(pattern.letters());
		if (pos < 0) {
			return false;
		}
		char prev = pos > 0 ? spell.charAt(pos - 1) : 0;
		int after = pos + pattern.letters().length();
		char next = after < spell.length() ? spell.charAt(after) : 0;
		boolean rPattern = pattern.letters().endsWith("r");
		// our/four 的 ur、board 的 ar、door 的 or 都是更大元音组合的尾巴，画线会误导。
		if (rPattern && isVowelLetter(prev)) {
			return false;
		}
		if ("ur".equals(pattern.letters()) && next == 'e') {
			return false;
		}
		if ("oo".equals(pattern.letters()) && next == 'r') {
			return false;
		}
		if ("ou".equals(pattern.letters()) && (next == 'r' || spell.startsWith("gh", after))) {
			return false;
		}
		return true;
	}

	private boolean isVowelLetter(char ch) {
		return ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u';
	}

	private List<String> parsePhonemes(String phonetic) {
		List<String> result = new ArrayList<>();
		int i = 0;
		while (i < phonetic.length()) {
			char ch = phonetic.charAt(i);
			if (!Character.isLetter(ch)) {
				i++;
				continue;
			}
			String token = null;
			for (String candidate : PHONEME_TOKENS) {
				if (phonetic.startsWith(candidate, i)) {
					token = candidate;
					break;
				}
			}
			if (token == null) {
				i++;
				continue;
			}
			result.add(token);
			i += token.length();
		}
		return result;
	}

	private Q pronQuestion(String version, String grade, String term, String unit, int index, String letters,
			String major, String minor, List<String> options, String answer) {
		EnglishContentTag tag = new EnglishContentTag();
		tag.setContentKey("pron:" + version + ":" + grade + ":" + term + ":" + unit + ":" + index);
		tag.setModule("单词");
		tag.setVersion(version);
		tag.setGrade(grade);
		tag.setTerm(term);
		tag.setUnit(unit);
		tag.setQuestionType("单项选择");
		tag.setKnowledgePoint("语音·字母组合 " + letters + " 的发音");
		tag.setLanguageSkill("语音");
		tag.setCognitiveLevel("识记");
		tag.setDistractorStrength("无");
		tag.setDifficultySeed(letters.length() > 1 ? "D1" : "D2");
		tag.setIsExamQuestion(1);
		Q q = new Q();
		q.tag = tag;
		q.module = "单词";
		q.title = "找出画线部分读音与其他三个不同的选项。";
		q.type = SurveySchema.QuestionType.Radio;
		q.options = options;
		q.answer = answer;
		q.optionUnderlines = new ArrayList<>(Collections.nCopies(options.size(), letters));
		q.analysis = answer + " 中 " + letters + " 读 /" + minor + "/；其余三项中 " + letters + " 读 /" + major + "/。";
		return q;
	}

	/** 字母组合 + 该组合的读音池。 */
	private static final class PronPattern {

		private final String letters;

		private final List<String> sounds;

		private PronPattern(String letters, List<String> sounds) {
			this.letters = letters;
			this.sounds = sounds;
		}

		private String letters() {
			return letters;
		}

		private List<String> sounds() {
			return sounds;
		}

	}

	/** 单词 + 音标（小学语音辨析取词用）。 */
	private static final class WordPhon {

		private final String spell;

		private final String phonetic;

		private WordPhon(String spell, String phonetic) {
			this.spell = spell;
			this.phonetic = phonetic;
		}

		private String spell() {
			return spell;
		}

		private String phonetic() {
			return phonetic;
		}

	}

	/** 读取 exam-questions.json 中命中当前单元的真题，首次访问后缓存。 */
	private List<Q> loadExamQuestions(String version, String grade, String term, String unit) {
		JsonNode bank = examBank;
		if (bank == null) {
			synchronized (this) {
				bank = examBank;
				if (bank == null) {
					bank = readExamBank();
					examBank = bank;
				}
			}
		}
		if (bank == null || !bank.isArray()) {
			return Collections.emptyList();
		}
		List<Q> result = new ArrayList<>();
		for (JsonNode node : bank) {
			if (!matches(node.path("version"), version) || !matches(node.path("grade"), grade)
					|| !matches(node.path("term"), term)) {
				continue;
			}
			if (!containsUnit(node.path("units"), unit)) {
				continue;
			}
			Q q = toExamQuestion(node);
			if (q != null) {
				result.add(q);
			}
		}
		if (result.size() > MAX_EXAM_PER_UNIT) {
			// 必须按稳定顺序截断：交卷会重新读取同一单元真题，随机子集会导致部分题目找不到而漏判。
			result.sort(Comparator.comparing(q -> q.tag.getContentKey()));
			return new ArrayList<>(result.subList(0, MAX_EXAM_PER_UNIT));
		}
		return result;
	}

	private JsonNode readExamBank() {
		try (java.io.InputStream in = new org.springframework.core.io.ClassPathResource(
				"english/exam-questions.json").getInputStream()) {
			return objectMapper.readTree(in);
		}
		catch (Exception e) {
			log.warn("英语真题题库加载失败: {}", e.getMessage());
			return null;
		}
	}

	private boolean matches(JsonNode node, String value) {
		return !StringUtils.hasText(value) || !node.isTextual() || !StringUtils.hasText(node.asText())
				|| node.asText().equals(value);
	}

	private boolean containsUnit(JsonNode units, String unit) {
		if (!StringUtils.hasText(unit)) {
			return false;
		}
		if (units.isTextual()) {
			return units.asText().equals(unit);
		}
		if (units.isArray()) {
			for (JsonNode node : units) {
				if (unit.equals(node.asText())) {
					return true;
				}
			}
		}
		return false;
	}

	private Q toExamQuestion(JsonNode node) {
		List<String> options = new ArrayList<>();
		for (JsonNode option : node.path("options")) {
			options.add(option.asText());
		}
		String answer = node.path("answer").asText("");
		boolean fill = "FillBlank".equals(node.path("type").asText("Radio"));
		String contentKey = "exam:" + node.path("id").asText();
		String title = node.path("title").asText("");
		int blankCount = countBlanks(title);
		List<String> answers = new ArrayList<>();
		if (fill) {
			if (!StringUtils.hasText(answer) || !answer.matches(".*[A-Za-z].*") || answer.contains("【")) {
				return null;
			}
			// 汉译英等题用 ; 分空；单个空内有 / 时取第一个可接受答案，避免练习端无法判分。
			for (String part : answer.split(";")) {
				String value = firstAlternative(part);
				if (StringUtils.hasText(value)) {
					answers.add(value);
				}
			}
			if (answers.isEmpty()) {
				return null;
			}
			if (blankCount > 1 && answers.size() == blankCount) {
				answer = answers.get(0);
			}
			else if (blankCount == 1) {
				answer = answers.get(0);
				answers.clear();
			}
			else {
				return null;
			}
		}
		else if (options.size() < 2 || !StringUtils.hasText(answer) || !options.contains(answer)) {
			return null;
		}
		String unit = node.path("unit").asText("");
		if (!StringUtils.hasText(unit) && node.path("units").isArray() && node.path("units").size() > 0) {
			unit = node.path("units").get(0).asText("");
		}
		EnglishContentTag tag = new EnglishContentTag();
		tag.setContentKey(contentKey);
		tag.setModule(node.path("module").asText("语法"));
		tag.setVersion(node.path("version").asText(""));
		tag.setGrade(node.path("grade").asText(""));
		tag.setTerm(node.path("term").asText(""));
		tag.setUnit(unit);
		tag.setQuestionType(fill ? "填空题" : "单项选择");
		tag.setKnowledgePoint(node.path("knowledgePoint").asText(unit + "·真题"));
		tag.setLanguageSkill(node.path("languageSkill").asText("语法"));
		tag.setCognitiveLevel(node.path("cognitiveLevel").asText("应用"));
		tag.setDistractorStrength("无");
		tag.setIsExamQuestion(1);
		Q q = new Q();
		q.tag = tag;
		q.module = tag.getModule();
		String source = node.path("source").asText("");
		// 题干前缀如实反映来源：明确标注为模拟卷的不能冒充真题。
		String label = source.contains("模拟") ? "【中考模拟】" : "【真题】";
		q.title = StringUtils.hasText(source) ? label + source + "\n" + title : label + title;
		q.type = !fill ? SurveySchema.QuestionType.Radio
				: answers.size() > 1 ? SurveySchema.QuestionType.MultipleBlank : SurveySchema.QuestionType.FillBlank;
		q.options = options;
		q.answer = answer;
		q.answers = answers;
		q.analysis = node.path("analysis").asText("");
		// 难度按黄冈考情标准用四维度加权即时定级（旧数据统一 D2，不再直接沿用 JSON 占位值）。
		boolean radio = q.type == SurveySchema.QuestionType.Radio;
		EnglishDifficultyUtil.Demand demand = radio ? EnglishDifficultyUtil.Demand.RECOGNITION
				: EnglishDifficultyUtil.Demand.CUED;
		EnglishDifficultyUtil.QuestionType qtype = radio ? EnglishDifficultyUtil.QuestionType.SINGLE_CHOICE
				: EnglishDifficultyUtil.QuestionType.FILL_BLANK;
		int blanks = radio ? 0 : Math.max(1, countBlanks(title));
		tag.setDifficultySeed(EnglishDifficultyUtil.evaluate(title, answer, tag.getGrade(), demand, qtype, blanks,
				options, radio ? answer : null).getDLevel());
		return q;
	}

	private int countBlanks(String title) {
		Matcher matcher = java.util.regex.Pattern.compile("_{2,}").matcher(title == null ? "" : title);
		int count = 0;
		while (matcher.find()) {
			count++;
		}
		return count;
	}

	private String firstAlternative(String value) {
		String text = value == null ? "" : value.trim();
		if (!StringUtils.hasText(text)) {
			return "";
		}
		// big/large company -> big company；win/get -> win
		return text.replaceAll("([A-Za-z]+)/[A-Za-z]+", "$1");
	}


	private Q derivedQuestion(EnglishFusionQuestionFactory.DerivedQuestion item, String version, String grade,
			String term, String unit) {
		Q q = new Q();
		EnglishContentTag tag = new EnglishContentTag();
		tag.setContentKey(item.key());
		tag.setModule(item.module());
		tag.setVersion(version);
		tag.setGrade(grade);
		tag.setTerm(term);
		tag.setUnit(unit);
		tag.setQuestionType(item.questionType());
		tag.setKnowledgePoint(item.knowledgePoint());
		tag.setLanguageSkill(item.languageSkill());
		tag.setCognitiveLevel(item.cognitiveLevel());
		tag.setDistractorStrength("无");
		tag.setDifficultySeed(item.difficulty());
		tag.setIsExamQuestion(1);
		q.tag = tag;
		q.module = item.module();
		q.title = item.title();
		q.type = item.type();
		q.answer = item.answer();
		q.answers = item.answers();
		q.options = item.options();
		q.analysis = item.analysis();
		return q;
	}

	private Map<String, Q> loadSentenceQuestions(String version, String grade, String term, String unit,
			Set<String> scope) {
		EnglishSentencePack pack = sentencePackMapper.selectOne(Wrappers.<EnglishSentencePack>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishSentencePack::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishSentencePack::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishSentencePack::getTerm, term)
				.eq(EnglishSentencePack::getUnit, unit)
				.last("limit 1"));
		Map<String, Q> result = new HashMap<>();
		if (pack == null || !StringUtils.hasText(pack.getContent())) {
			return result;
		}
		try {
			List<EnglishSentenceExercise> items = objectMapper.readValue(pack.getContent(),
					new TypeReference<List<EnglishSentenceExercise>>() {
					});
			for (EnglishSentenceExercise item : items) {
				if (item == null || !StringUtils.hasText(item.getKind()) || !StringUtils.hasText(item.getEn())) {
					continue;
				}
				// 内容包里的改写句可能引入超纲词，答案不在「本单元及之前所学」范围内则不入卷
				String answerText = StringUtils.hasText(item.getAnswer()) ? item.getAnswer() : item.getEn();
				if (!vocabScope.inScope(answerText, scope)) {
					log.info("english unit paper: 跳过超纲句子题 unit={} kind={} answer={}", unit, item.getKind(),
							answerText);
					continue;
				}
				String key = sentenceKey(version, grade, term, unit, item);
				Q q = new Q();
				q.kind = item.getKind();
				q.answer = item.getEn();
				q.analysis = StringUtils.hasText(item.getExplanation()) ? item.getExplanation() : item.getZh();
				if ("choice".equals(item.getKind())) {
					List<String> options = item.getOptions() == null || item.getOptions().isEmpty()
							? new ArrayList<>() : new ArrayList<>(item.getOptions());
					if (options.isEmpty()) {
						options.add(item.getEn());
					}
					q.type = SurveySchema.QuestionType.Radio;
					q.title = item.getZh() + "（选择正确的英文表达）";
					q.answer = StringUtils.hasText(item.getAnswer()) ? item.getAnswer() : item.getEn();
					// 内容包把正确项固定在首位，按题目内容稳定打乱后再入卷
					int correct = options.indexOf(q.answer);
					EnglishOptionShuffler.shuffle(options, correct, "sentence:" + version + ":" + grade + ":"
							+ term + ":" + unit + ":" + item.getEn() + ":" + item.getZh());
					q.options = options;
				}
				else if ("build".equals(item.getKind())) {
					q.type = SurveySchema.QuestionType.FillBlank;
					q.title = "连词成句，用所给单词连成句子\n"
							+ item.getZh() + "（" + wordBank(item) + "）";
				}
				else {
					q.type = SurveySchema.QuestionType.FillBlank;
					q.title = item.getZh() + "（请写出英文句子）";
				}
				result.put(key, q);
			}
		}
		catch (Exception e) {
			log.warn("english unit paper: parse sentence pack failed, unit={}", unit, e);
		}
		return result;
	}

	private Map<String, Q> loadWordQuestions(String version, String grade, String term, String unit) {
		EnglishScenarioPack pack = scenarioPackMapper.selectOne(Wrappers.<EnglishScenarioPack>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishScenarioPack::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishScenarioPack::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishScenarioPack::getTerm, term)
				.eq(EnglishScenarioPack::getUnit, unit)
				.last("limit 1"));
		Map<String, Q> result = new HashMap<>();
		if (pack == null || !StringUtils.hasText(pack.getWordContent())) {
			return result;
		}
		try {
			JsonNode root = objectMapper.readTree(pack.getWordContent());
			for (JsonNode group : root.path("groups")) {
				String groupNo = group.path("groupNo").asText();
				for (JsonNode scene : group.path("scenarios")) {
					String title = normalizeKnowledgePoint(scene.path("title").asText());
					// 情景对话题干带上完整上下文：情景标题 + 本轮之前的全部台词（中英对照），
					// 否则只给作答轮会出现「He's very ___」这类无法判断所指的孤立句子。
					StringBuilder context = new StringBuilder("情景：").append(title);
					int turn = 0;
					for (JsonNode line : scene.path("lines")) {
						turn++;
						String speaker = line.path("speaker").asText("A");
						String en = line.path("en").asText();
						String zh = line.path("zh").asText();
						List<String> answers = new ArrayList<>();
						for (JsonNode answer : line.path("answers")) {
							String value = answer.asText();
							if (StringUtils.hasText(value)) {
								answers.add(value.trim());
							}
						}
						if (!answers.isEmpty()) {
							// 每个答案按单词拆成一个空位：多词短语（如 sit down）也逐词展示，
							// 学员能直接看出答案由几个单词组成，判分时逐词命中。
							List<String> blankWords = new ArrayList<>();
							List<Integer> wordCounts = new ArrayList<>();
							for (String answer : answers) {
								String[] words = answer.split("\\s+");
								wordCounts.add(words.length);
								Collections.addAll(blankWords, words);
							}
							String blanked = expandBlankMarkers(blankify(en, answers.size()), wordCounts);
							if (StringUtils.hasText(blanked)) {
								Q q = new Q();
								// 单空按单项填空展示，多空按多项填空展示；空位一律用「_____」，
								// 答案有几个单词就出现几个空，不再使用 __①__ 编号标记。
								q.type = blankWords.size() == 1 ? SurveySchema.QuestionType.FillBlank
										: SurveySchema.QuestionType.MultipleBlank;
								q.answers = blankWords;
								if (blankWords.size() == 1) {
									q.answer = blankWords.get(0);
								}
								// 前文空位统一弱化为「……」，只有本轮作答行保留「_____」并用【作答】标出，
								// 避免整段对话里出现多个下划线、学员找不到该填哪一处。
								q.title = context + "\n【作答】" + speaker + ": " + blanked + "（" + maskContext(zh) + "）";
								q.analysis = zh;
								String key = "word:" + version + ":" + grade + ":" + term + ":" + unit + ":"
										+ groupNo + ":" + title + ":" + turn;
								result.put(key, q);
							}
						}
						// 已作答轮也以完整台词进入后续轮的上下文，保证对话连贯；
						// 其中历史空位统一显示为「……」，把下划线留给本轮真正要作答的空。
						context.append("\n").append(speaker).append(": ").append(maskContext(en));
						if (StringUtils.hasText(zh)) {
							context.append("（").append(maskContext(zh)).append("）");
						}
					}
				}
			}
		}
		catch (Exception e) {
			log.warn("english unit paper: parse word scenarios failed, unit={}", unit, e);
		}
		return result;
	}

	private Map<String, Q> loadPatternQuestions(String version, String grade, String term, String unit) {
		EnglishScenarioPack pack = scenarioPackMapper.selectOne(Wrappers.<EnglishScenarioPack>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishScenarioPack::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishScenarioPack::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishScenarioPack::getTerm, term)
				.eq(EnglishScenarioPack::getUnit, unit)
				.last("limit 1"));
		Map<String, Q> result = new HashMap<>();
		if (pack == null || !StringUtils.hasText(pack.getPatternContent())) {
			return result;
		}
		try {
			JsonNode root = objectMapper.readTree(pack.getPatternContent());
			for (JsonNode group : root.path("groups")) {
				String groupNo = group.path("groupNo").asText();
				for (JsonNode scene : group.path("scenarios")) {
					String title = scene.path("title").asText();
					int turn = 0;
					for (JsonNode node : scene.path("turns")) {
						turn++;
						int answerIndex = node.path("answerIndex").asInt(-1);
						List<String> options = new ArrayList<>();
						for (JsonNode option : node.path("options")) {
							options.add(option.asText());
						}
						if (answerIndex < 0 || answerIndex >= options.size()) {
							continue;
						}
						Q q = new Q();
						q.type = SurveySchema.QuestionType.Radio;
						String cue = node.path("cue").asText();
						q.title = (StringUtils.hasText(cue) ? cue : title) + "（选择符合情景的句子）";
						// 正确答案不再固定放在首位：按内容稳定打乱候选项
						String key = "pattern:" + version + ":" + grade + ":" + term + ":" + unit + ":"
								+ groupNo + ":" + title + ":" + turn;
						String correct = options.get(answerIndex);
						int size = options.size();
						int offset = 1 + Math.floorMod((key + "|" + String.join("|", options)).hashCode(),
								size - 1);
						Collections.rotate(options, -offset);
						q.options = options;
						q.answer = correct;
						q.analysis = node.path("explanation").asText();
						result.put(key, q);
					}
				}
			}
		}
		catch (Exception e) {
			log.warn("english unit paper: parse pattern scenarios failed, unit={}", unit, e);
		}
		return result;
	}

	/**
	 * 知识点分组：优先精细知识点命中，其次薄弱模块，最后普通分组。
	 */
	private Map<String, Integer> groupPriority(EnglishUnitPaperRequest request, List<Q> questions) {
		Set<String> weakNames = weakKnowledgeNames(request);
		Map<String, Integer> result = new HashMap<>();
		for (Q q : questions) {
			String kp = q.tag.getKnowledgePoint();
			int priority = 2;
			if (weakNames.contains(kp)) {
				priority = 0;
			}
			else if (weakNames.contains(request.getUnit() + "·" + q.tag.getModule())) {
				priority = 1;
			}
			result.merge(groupKey(q), priority, Math::min);
		}
		return result;
	}

	private Set<String> weakKnowledgeNames(EnglishUnitPaperRequest request) {
		String userId = SecurityContextUtils.getUserId();
		if (!StringUtils.hasText(userId)) {
			return Collections.emptySet();
		}
		String subjectId = null;
		if (StringUtils.hasText(request.getChapterId())) {
			Chapter chapter = chapterMapper.selectById(request.getChapterId());
			subjectId = chapter == null ? null : chapter.getSubjectId();
		}
		if (!StringUtils.hasText(subjectId)) {
			return Collections.emptySet();
		}
		List<UserWeakKnowledge> weak = userWeakKnowledgeMapper.selectList(Wrappers.<UserWeakKnowledge>lambdaQuery()
				.eq(UserWeakKnowledge::getUserId, userId)
				.eq(UserWeakKnowledge::getSubjectId, subjectId)
				.eq(UserWeakKnowledge::getStatus, "active"));
		if (weak.isEmpty()) {
			return Collections.emptySet();
		}
		Set<String> ids = weak.stream().map(UserWeakKnowledge::getKnowledgePointId)
				.filter(StringUtils::hasText).collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return Collections.emptySet();
		}
		return knowledgePointMapper.selectBatchIds(ids).stream().map(KnowledgePoint::getName)
				.filter(StringUtils::hasText).collect(Collectors.toSet());
	}

	private List<String> moduleOrder(Map<String, Integer> priorities) {
		Set<String> weakModules = new LinkedHashSet<>();
		MODULES.forEach(module -> {
			if (priorities.entrySet().stream().anyMatch(e -> e.getKey().startsWith(module + "|") && e.getValue() < 2)) {
				weakModules.add(module);
			}
		});
		List<String> order = new ArrayList<>(weakModules);
		MODULES.stream().filter(module -> !weakModules.contains(module)).forEach(order::add);
		return order;
	}

	private Map<String, Deque<Group>> groupQueues(List<Q> questions, Map<String, Integer> priorities) {
		Map<String, List<Q>> grouped = new LinkedHashMap<>();
		for (Q q : questions) {
			grouped.computeIfAbsent(groupKey(q), k -> new ArrayList<>()).add(q);
		}
		Map<String, List<Group>> byModule = new LinkedHashMap<>();
		grouped.forEach((key, items) -> {
			Group group = new Group();
			group.key = key;
			group.items = items;
			group.priority = priorities.getOrDefault(key, 2);
			byModule.computeIfAbsent(items.get(0).module, k -> new ArrayList<>()).add(group);
		});
		Map<String, Deque<Group>> result = new LinkedHashMap<>();
		byModule.forEach((module, groups) -> {
			groups.sort((a, b) -> {
				if (!a.priority.equals(b.priority)) {
					return Integer.compare(a.priority, b.priority);
				}
				if (a.items.size() != b.items.size()) {
					return Integer.compare(b.items.size(), a.items.size());
				}
				return a.key.compareTo(b.key);
			});
			result.put(module, new ArrayDeque<>(groups));
		});
		return result;
	}

	/**
	 * 按知识点权重从一个模块中取题：薄弱知识点权重 2，其余权重 1。
	 * 先按权重分配名额，再用阶梯顺序从每个知识点取题，避免薄弱点因排在最前而吃掉整个模块。
	 */
	private List<Q> takeModule(Deque<Group> queue, int slots) {
		List<Group> groups = new ArrayList<>(queue);
		queue.clear();
		if (groups.isEmpty() || slots <= 0) {
			return Collections.emptyList();
		}
		int totalWeight = groups.stream().mapToInt(this::groupWeight).sum();
		Map<Group, Integer> quotas = new LinkedHashMap<>();
		int assigned = 0;
		for (Group group : groups) {
			int quota = Math.min(group.items.size(), slots * groupWeight(group) / totalWeight);
			quotas.put(group, quota);
			assigned += quota;
		}
		// 余数名额按权重从高到低补，仍受知识点题量上限约束；补不完说明总题量不足。
		List<Group> byWeight = new ArrayList<>(groups);
		byWeight.sort((a, b) -> {
			int weightCompare = Integer.compare(groupWeight(b), groupWeight(a));
			return weightCompare != 0 ? weightCompare : a.key.compareTo(b.key);
		});
		while (assigned < slots) {
			boolean added = false;
			for (Group group : byWeight) {
				int quota = quotas.get(group);
				if (quota >= group.items.size()) {
					continue;
				}
				quotas.put(group, quota + 1);
				assigned++;
				added = true;
				if (assigned >= slots) {
					break;
				}
			}
			if (!added) {
				break;
			}
		}
		List<Q> result = new ArrayList<>(assigned);
		for (Group group : groups) {
			int quota = quotas.get(group);
			if (quota > 0) {
				result.addAll(ladder(group, quota));
			}
		}
		return result;
	}

	/** 薄弱知识点（priority=0）取题权重 2，其余知识点权重 1。 */
	private int groupWeight(Group group) {
		return group.priority != null && group.priority == 0 ? 2 : 1;
	}

	/**
	 * 组内阶梯：D1→D2→D3 逐级取题，缺失难度取最近且未用过的题目。
	 */
	private List<Q> ladder(Group group, int slots) {
		List<Q> used = new ArrayList<>(Math.min(slots, group.items.size()));
		// 先按 D1→D2→D3 各取一道；同一知识点题量超过 3 道时继续按同一顺序补足，
		// 避免一个知识点只出 3 题导致整卷题量不足。
		while (used.size() < slots) {
			boolean added = false;
			for (String level : LEVELS) {
				Q best = null;
				int bestDistance = Integer.MAX_VALUE;
				int bestRank = Integer.MAX_VALUE;
				for (Q q : group.items) {
					if (used.contains(q)) {
						continue;
					}
					int rank = difficultyRank(q.tag.getDifficultySeed());
					int distance = Math.abs(rank - difficultyRank(level));
					if (distance < bestDistance || (distance == bestDistance && rank < bestRank)) {
						best = q;
						bestDistance = distance;
						bestRank = rank;
					}
				}
				if (best != null) {
					used.add(best);
					added = true;
				}
				if (used.size() >= slots) {
					break;
				}
			}
			if (!added) {
				break;
			}
		}
		return used;
	}

	/** 难度筛选：D1~D5；兼容 easy / medium / hard。 */
	private Set<String> difficultyLevels(String difficulty) {
		String value = difficulty == null ? "" : difficulty.trim().toLowerCase(Locale.ROOT);
		if ("easy".equals(value)) {
			return new LinkedHashSet<>(List.of("D1"));
		}
		if ("medium".equals(value)) {
			return new LinkedHashSet<>(List.of("D2", "D3"));
		}
		if ("hard".equals(value)) {
			return new LinkedHashSet<>(List.of("D4", "D5"));
		}
		return new LinkedHashSet<>(List.of(normalizeDifficulty(difficulty)));
	}

	/** 统一难度编码为 D1~D5，未知默认 D2。 */
	private String normalizeDifficulty(String difficulty) {
		if (!StringUtils.hasText(difficulty)) {
			return "D2";
		}
		String value = difficulty.trim().toUpperCase(Locale.ROOT);
		return LEVELS.contains(value) ? value : "D2";
	}

	private int difficultyRank(String difficulty) {
		int index = difficulty == null ? -1 : LEVELS.indexOf(difficulty.trim().toUpperCase(Locale.ROOT));
		return index < 0 ? LEVELS.size() : index;
	}

	private StudentQuestionView toView(Q q) {
		StudentQuestionView view = new StudentQuestionView();
		view.setId(q.tag.getContentKey());
		view.setName(q.title);
		view.setQuestionType(q.type);
		view.setDifficulty(q.tag.getDifficultySeed());
		view.setTag(new String[] { q.tag.getKnowledgePoint(), q.tag.getDifficultySeed() });
		view.setSectionKey(q.sectionKey);
		view.setSectionTitle(q.sectionTitle);
		view.setSectionInstruction(q.sectionInstruction);
		view.setSectionOrder(q.sectionOrder);
		view.setQuestionOrder(q.questionOrder);
		view.setSectionQuestionCount(q.sectionQuestionCount);
		view.setSectionQuestionIndex(q.sectionQuestionIndex);
		view.setOptionUnderlines(q.optionUnderlines);
		SurveySchema schema = new SurveySchema();
		schema.setId(q.tag.getContentKey());
		schema.setTitle(q.title);
		schema.setType(q.type);
		if (q.blankLabels != null && !q.blankLabels.isEmpty()) {
			schema.getAttribute().setBlankLabels(q.blankLabels);
		}
		if (SurveySchema.QuestionType.MultipleBlank.equals(q.type) && q.answers != null) {
			schema.getAttribute().setBlankCount(q.answers.size());
		}
		else if (SurveySchema.QuestionType.FillBlank.equals(q.type) && StringUtils.hasText(q.answer)) {
			// 句子填空（默写/连词成句等）按答案单词数下发空位数，练习端逐词给一个输入框。
			// 真题句子填空按题干真实空位数下发，一个空只给一个输入框（答案可能是一个短语）。
			int words = q.tag.getContentKey().startsWith("exam:") ? countBlanks(q.title)
					: q.answer.trim().split("\\s+").length;
			if (words > 1) {
				schema.getAttribute().setBlankCount(words);
			}
		}
		if (q.options != null) {
			List<SurveySchema> children = new ArrayList<>(q.options.size());
			for (int i = 0; i < q.options.size(); i++) {
				SurveySchema child = new SurveySchema();
				child.setId(q.tag.getContentKey() + "#" + i);
				child.setTitle(q.options.get(i));
				child.setType(SurveySchema.QuestionType.Option);
				children.add(child);
			}
			schema.setChildren(children);
		}
		view.setSchema(schema);
		return view;
	}

	/**
	 * 按题型执行行为三态判定（掌握 / 不稳定 / 漏洞）。
	 */
	private EnglishBehaviorJudge.Mastery behavior(Q q, EnglishUnitPaperSubmitRequest.Item item) {
		Map<String, Object> answer = item.getAnswer();
		if (answer == null) {
			return EnglishBehaviorJudge.Mastery.FLAW;
		}
		if (SurveySchema.QuestionType.Radio.equals(q.type)) {
			String selected = optionTitle(q, answer);
			boolean correct = selected != null
					&& normalizeSentence(selected).equals(normalizeSentence(q.answer));
			return EnglishBehaviorJudge.judgeChoice(correct, item.getChanges());
		}
		String text = answer.get("text") == null ? "" : String.valueOf(answer.get("text"));
		if ("rewrite".equals(q.kind)) {
			return EnglishBehaviorJudge.judgeRewrite(q.answer, q.answers, text);
		}
		if (SurveySchema.QuestionType.MultipleBlank.equals(q.type)) {
			return EnglishBehaviorJudge.judgeBlanks(q.answers, text, item.getHintUsed());
		}
		if ("build".equals(q.kind)) {
			return EnglishBehaviorJudge.judgeBuild(q.answer, text);
		}
		if ("dictation".equals(q.kind)) {
			return EnglishBehaviorJudge.judgeDictation(q.answer, text);
		}
		return EnglishBehaviorJudge.judgeTurn(q.correctAnswers(), text, item.getChanges());
	}

	private String optionTitle(Q q, Map<String, Object> answer) {
		Object type = answer.get("type");
		if (!"option".equals(type)) {
			return null;
		}
		String optionId = String.valueOf(answer.get("optionId"));
		if (q.options == null) {
			return null;
		}
		String prefix = q.tag.getContentKey() + "#";
		if (optionId.startsWith(prefix)) {
			try {
				int index = Integer.parseInt(optionId.substring(prefix.length()));
				return index >= 0 && index < q.options.size() ? q.options.get(index) : null;
			}
			catch (NumberFormatException ignored) {
				return null;
			}
		}
		return null;
	}

	private String formatStudentAnswer(Q q, Map<String, Object> answer) {
		if (answer == null) {
			return null;
		}
		if (SurveySchema.QuestionType.Radio.equals(q.type)) {
			return optionTitle(q, answer);
		}
		Object text = answer.get("text");
		if (text == null) {
			return null;
		}
		return String.valueOf(text).replace("|", " / ");
	}

	private String sentenceKey(String version, String grade, String term, String unit, EnglishSentenceExercise item) {
		return "sentence:" + version + ":" + grade + ":" + term + ":" + unit + ":"
				+ item.getSentenceId() + ":" + item.getKind();
	}

	private String wordBank(EnglishSentenceExercise item) {
		List<String> tokens = new ArrayList<>(List.of(item.getEn().trim().split("\\s+")));
		Collections.shuffle(tokens, new Random(item.getEn().hashCode()));
		return String.join(" 、 ", tokens);
	}

	/**
	 * 上下文台词中的历史空位弱化为「……」，只把本轮作答空保留为下划线。
	 */
	private String maskContext(String text) {
		return text == null ? "" : text.replaceAll("_{2,}", "……");
	}

	/**
	 * 把英文台词中的空位改写为「_____」，每个答案单词对应一个空，练习端据此识别空位数。
	 */
	private String expandBlankMarkers(String blanked, List<Integer> wordCounts) {
		if (!StringUtils.hasText(blanked) || wordCounts == null || wordCounts.isEmpty()) {
			return blanked;
		}
		String result = blanked;
		for (Integer count : wordCounts) {
			int words = count == null ? 0 : count;
			if (words <= 0) {
				continue;
			}
			String blanks = String.join(" ", Collections.nCopies(words, "_____"));
			result = result.replaceFirst("_____", Matcher.quoteReplacement(blanks));
		}
		return result;
	}

	private String blankify(String en, int blankCount) {
		if (!StringUtils.hasText(en) || blankCount <= 0) {
			return null;
		}
		Matcher matcher = BLANK.matcher(en);
		StringBuilder sb = new StringBuilder();
		int index = 0;
		while (matcher.find() && index < blankCount) {
			matcher.appendReplacement(sb, "_____");
			index++;
		}
		matcher.appendTail(sb);
		return index == blankCount ? sb.toString() : null;
	}

	private String normalizeSentence(String value) {
		if (value == null) {
			return "";
		}
		String text = value.toLowerCase(Locale.ROOT)
				.replace('’', '\'')
				.replace('‘', '\'')
				.trim()
				.replaceAll("\\s+", " ")
				.replaceAll("[.!?。！？]+$", "");
		return text;
	}

	private String normalizeWord(String value) {
		return value == null ? "" : value.trim().toLowerCase(Locale.ROOT)
				.replaceAll("^[\"'“”‘’]+|[\"'“”‘’]+$", "");
	}

	private String normalizeKnowledgePoint(String knowledgePoint) {
		if (!StringUtils.hasText(knowledgePoint)) {
			return knowledgePoint;
		}
		String text = knowledgePoint.replaceAll("情景标题\\d*[：:]\\s*", "");
		return text.replaceAll("情景标题[（(]([^）)]*)[）)]", "$1");
	}

	private String groupKey(Q q) {
		return q.tag.getModule() + "|" + q.tag.getKnowledgePoint();
	}

	/**
	 * 组卷候选题：题目正文 + 标准答案 + 标签。
	 */
	private static class Q {

		private EnglishContentTag tag;

		private String module;

		private String title;

		private SurveySchema.QuestionType type;

		/** 句子题型：choice / build / dictation（单词与句式为 null） */
		private String kind;

		private List<String> options;

		private List<String> answers;

		private String answer;

		private String analysis;

		/** 整卷大题信息（旧题源为 null） */
		private String skillKind;

		private String sectionKey;

		private String sectionTitle;

		private String sectionInstruction;

		private Integer sectionOrder;

		private Integer sectionQuestionIndex;

		private Integer sectionQuestionCount;

		private Integer questionOrder;

		private List<Integer> blankLabels;

		private List<String> optionUnderlines;

		private List<String> wordBank;

		private String passage;

		private String passageTitle;

		private List<String> correctAnswers() {
			if (SurveySchema.QuestionType.MultipleBlank.equals(type)) {
				return answers == null ? Collections.emptyList() : new ArrayList<>(answers);
			}
			return StringUtils.hasText(answer) ? List.of(answer) : Collections.emptyList();
		}

	}

	/**
	 * 同一模块 + 知识点的题目组。
	 */
	private static class Group {

		private String key;

		private List<Q> items;

		private Integer priority = 2;

	}

}
