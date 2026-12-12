package cn.wisestar.server.impl;

import cn.wisestar.server.core.constant.StudentRewardConstants;
import cn.wisestar.server.core.uitls.AnswerJudgeUtil;
import cn.wisestar.server.domain.dto.detect.DetectReportView;
import cn.wisestar.server.domain.dto.english.EnglishGrammarView;
import cn.wisestar.server.domain.dto.english.EnglishSentenceView;
import cn.wisestar.server.domain.dto.english.EnglishUnitProgressView;
import cn.wisestar.server.domain.dto.english.EnglishUnitView;
import cn.wisestar.server.domain.dto.english.EnglishWordReviewSummaryView;
import cn.wisestar.server.domain.dto.english.EnglishWordView;
import cn.wisestar.server.domain.dto.english.EnglishWrongQuestionView;
import cn.wisestar.server.domain.dto.english.ReviewSessionView;
import cn.wisestar.server.domain.dto.growth.GrowthEventContext;
import cn.wisestar.server.domain.dto.student.RewardContext;
import cn.wisestar.server.domain.dto.student.StudentPreviewCompleteView;
import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import cn.wisestar.server.domain.dto.student.StudentWrongRedoRequest;
import cn.wisestar.server.domain.dto.student.StudentWrongRedoView;
import cn.wisestar.server.domain.model.DetectRecord;
import cn.wisestar.server.domain.model.EnglishGrammar;
import cn.wisestar.server.domain.model.EnglishGrammarBook;
import cn.wisestar.server.domain.model.EnglishLearningLog;
import cn.wisestar.server.domain.model.EnglishSentence;
import cn.wisestar.server.domain.model.EnglishSentenceBook;
import cn.wisestar.server.domain.model.EnglishWord;
import cn.wisestar.server.domain.model.EnglishWordBook;
import cn.wisestar.server.domain.model.EnglishWrongRedo;
import cn.wisestar.server.domain.model.EnglishWrongQuestion;
import cn.wisestar.server.domain.model.Subject;
import cn.wisestar.server.domain.model.Template;
import cn.wisestar.server.mapper.EnglishGrammarBookMapper;
import cn.wisestar.server.mapper.EnglishGrammarMapper;
import cn.wisestar.server.mapper.EnglishLearningLogMapper;
import cn.wisestar.server.mapper.EnglishSentenceBookMapper;
import cn.wisestar.server.mapper.EnglishSentenceMapper;
import cn.wisestar.server.mapper.EnglishWordBookMapper;
import cn.wisestar.server.mapper.EnglishWordMapper;
import cn.wisestar.server.mapper.EnglishWrongRedoMapper;
import cn.wisestar.server.mapper.EnglishWrongQuestionMapper;
import cn.wisestar.server.mapper.DetectRecordMapper;
import cn.wisestar.server.mapper.SubjectMapper;
import cn.wisestar.server.mapper.TemplateMapper;
import cn.wisestar.server.service.EnglishLearningRuleService;
import cn.wisestar.server.service.EnglishStudentService;
import cn.wisestar.server.service.MemoryReviewService;
import cn.wisestar.server.impl.fsrs.ReviewDemand;
import cn.wisestar.server.domain.dto.review.ReviewAnswerCommand;
import cn.wisestar.server.core.constant.ReviewConsts;
import cn.wisestar.server.service.EnglishUnitService;
import cn.wisestar.server.service.GrowthArchiveService;
import cn.wisestar.server.service.RewardService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.validation.ValidationException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 英语学员学习服务实现。
 *
 * @author wisestar
 * @date 2026/9/15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnglishStudentServiceImpl implements EnglishStudentService {

	private final EnglishWordMapper englishWordMapper;
	private final EnglishWordBookMapper englishWordBookMapper;
	private final EnglishSentenceMapper englishSentenceMapper;
	private final EnglishSentenceBookMapper englishSentenceBookMapper;
	private final EnglishLearningLogMapper englishLearningLogMapper;
	private final EnglishGrammarMapper englishGrammarMapper;
	private final EnglishGrammarBookMapper englishGrammarBookMapper;
	private final DetectRecordMapper detectRecordMapper;
	private final EnglishWrongRedoMapper englishWrongRedoMapper;
	private final EnglishWrongQuestionMapper englishWrongQuestionMapper;
	private final TemplateMapper templateMapper;
	private final EnglishUnitService englishUnitService;
	private final SubjectMapper subjectMapper;
	private final RewardService rewardService;
	private final GrowthArchiveService growthArchiveService;
	private final ObjectMapper objectMapper;
	private final EnglishPracticeEvaluator englishPracticeEvaluator;
	private final EnglishLearningRuleService englishLearningRuleService;
	private final MemoryReviewService memoryReviewService;

	/** 单词复习单次上限：一次 20 词，未复习完的到期单词留到下一轮 */
	private static final int MAX_WORD_REVIEW = 20;

	@Override
	public List<EnglishUnitProgressView> unitProgress(String userId, String version, String grade, String term) {
		List<EnglishUnitView> units = englishUnitService.listByBook(version, grade, term);
		List<EnglishWord> words = englishWordMapper.selectList(Wrappers.<EnglishWord>lambdaQuery()
				.eq(version != null, EnglishWord::getVersion, version)
				.eq(grade != null, EnglishWord::getGrade, grade)
				.eq(term != null, EnglishWord::getTerm, term));
		List<EnglishSentence> sentences = englishSentenceMapper.selectList(Wrappers.<EnglishSentence>lambdaQuery()
				.eq(version != null, EnglishSentence::getVersion, version)
				.eq(grade != null, EnglishSentence::getGrade, grade)
				.eq(term != null, EnglishSentence::getTerm, term));
		List<EnglishGrammar> grammars = englishGrammarMapper.selectList(Wrappers.<EnglishGrammar>lambdaQuery()
				.eq(version != null, EnglishGrammar::getVersion, version)
				.eq(grade != null, EnglishGrammar::getGrade, grade)
				.eq(term != null, EnglishGrammar::getTerm, term));

		Map<String, String> wordUnitById = new HashMap<>();
		for (EnglishWord word : words) {
			wordUnitById.put(word.getId(), word.getUnit());
		}
		Map<String, String> sentenceUnitById = new HashMap<>();
		for (EnglishSentence sentence : sentences) {
			sentenceUnitById.put(sentence.getId(), sentence.getUnit());
		}
		Map<String, String> grammarUnitById = new HashMap<>();
		for (EnglishGrammar grammar : grammars) {
			grammarUnitById.put(grammar.getId(), grammar.getUnit());
		}

		List<EnglishWordBook> wordBooks = loadWordBooks(userId, new ArrayList<>(wordUnitById.keySet()));
		List<EnglishSentenceBook> sentenceBooks = loadSentenceBooks(userId, new ArrayList<>(sentenceUnitById.keySet()));
		List<EnglishGrammarBook> grammarBooks = loadGrammarBooks(userId, new ArrayList<>(grammarUnitById.keySet()));

		// 完全掌握口径：同一知识点的必做题（固定角度池）全部答对过；加权熟悉度按题型难度累计
		Map<String, List<String>> wordCorrectAngles = englishLearningRuleService.angleCorrect(userId,
				EnglishExamAngle.MODULE_WORD, new ArrayList<>(wordUnitById.keySet()));
		Map<String, List<String>> sentenceCorrectAngles = englishLearningRuleService.angleCorrect(userId,
				EnglishExamAngle.MODULE_SENTENCE, new ArrayList<>(sentenceUnitById.keySet()));

		// 单词通关口径与小节三阶一致，统一由规则服务计算，避免列表页与详情页数字打架
		Map<String, EnglishUnitProgressView> wordPassSummary = englishLearningRuleService.wordPassSummary(userId,
				version, grade, term);
		List<EnglishUnitProgressView> result = new ArrayList<>();
		for (EnglishUnitView unit : units) {
			EnglishUnitProgressView view = new EnglishUnitProgressView();
			view.setUnit(unit.getUnit());
			view.setSort(unit.getSort());
			view.setWordCount(unit.getWordCount());
			view.setSentenceCount(unit.getSentenceCount());
			view.setGrammarCount(unit.getGrammarCount());

			int wordFinished = 0;
			int wordMastered = 0;
			int wordWeak = 0;
			int wordFullyMastered = 0;
			int wordCoverageSum = 0;
			int unitWordTotal = 0;
			int familiaritySum = 0;
			for (EnglishWord word : words) {
				if (!unit.getUnit().equals(word.getUnit())) {
					continue;
				}
				unitWordTotal++;
				List<String> correct = wordCorrectAngles.get(word.getId());
				wordCoverageSum += EnglishMastery.coverageRate(EnglishExamAngle.MODULE_WORD, correct);
				if (EnglishMastery.fullyMastered(EnglishExamAngle.MODULE_WORD, correct)) {
					wordFullyMastered++;
				}
			}
			for (EnglishWordBook book : wordBooks) {
				if (!unit.getUnit().equals(wordUnitById.get(book.getWordId()))) {
					continue;
				}
				int familiarity = book.getFamiliarity() == null ? 0 : book.getFamiliarity();
				familiaritySum += Math.min(Math.max(familiarity, 0), 4);
				if (familiarity >= 1) {
					wordFinished++;
				}
				int wordMastery = EnglishMastery.level(book);
				if (wordMastery == EnglishMastery.LEVEL_MASTERED) {
					wordMastered++;
				}
				else if (wordMastery == EnglishMastery.LEVEL_WEAK) {
					wordWeak++;
				}
			}

			int sentenceFinished = 0;
			int sentenceMastered = 0;
			int sentenceFullyMastered = 0;
			int sentenceCoverageSum = 0;
			int sentenceTotal = 0;
			for (EnglishSentence sentence : sentences) {
				if (!unit.getUnit().equals(sentence.getUnit())) {
					continue;
				}
				sentenceTotal++;
				List<String> correct = sentenceCorrectAngles.get(sentence.getId());
				sentenceCoverageSum += EnglishMastery.coverageRate(EnglishExamAngle.MODULE_SENTENCE, correct);
				if (EnglishMastery.fullyMastered(EnglishExamAngle.MODULE_SENTENCE, correct)) {
					sentenceFullyMastered++;
				}
			}
			for (EnglishSentenceBook book : sentenceBooks) {
				if (!unit.getUnit().equals(sentenceUnitById.get(book.getSentenceId()))) {
					continue;
				}
				int familiarity = book.getFamiliarity() == null ? 0 : book.getFamiliarity();
				familiaritySum += Math.min(Math.max(familiarity, 0), 4);
				if (familiarity >= 1) {
					sentenceFinished++;
				}
				if (EnglishMastery.sentenceLevel(book) == EnglishMastery.LEVEL_MASTERED) {
					sentenceMastered++;
				}
			}

			int grammarFinished = 0;
			for (EnglishGrammarBook book : grammarBooks) {
				if (!unit.getUnit().equals(grammarUnitById.get(book.getGrammarId()))) {
					continue;
				}
				int familiarity = book.getFamiliarity() == null ? 0 : book.getFamiliarity();
				familiaritySum += Math.min(Math.max(familiarity, 0), 4);
				if (familiarity >= 1) {
					grammarFinished++;
				}
			}

			// 综合熟练度 = (单词 + 句子 + 语法 familiarity 之和) / (4 × 三类总数)，0~100
			int totalItems = (unit.getWordCount() == null ? 0 : unit.getWordCount())
					+ (unit.getSentenceCount() == null ? 0 : unit.getSentenceCount())
					+ (unit.getGrammarCount() == null ? 0 : unit.getGrammarCount());
			int mastery = totalItems == 0 ? 0
					: (int) Math.round(familiaritySum * 100.0 / (4.0 * totalItems));

			EnglishUnitProgressView wordSummary = wordPassSummary.get(unit.getUnit());
			boolean wordPass = wordSummary != null && Boolean.TRUE.equals(wordSummary.getWordPass());
			// 待复习数统一取 rule service 的复习候选，避免左侧角标与复习页列表口径不一致
			List<cn.wisestar.server.domain.dto.english.EnglishReviewCandidateView> candidates =
					englishLearningRuleService.reviewCandidates(userId, version, grade, term, unit.getUnit(), null);
			int dueWord = 0;
			int dueSentence = 0;
			int dueGrammar = 0;
			for (cn.wisestar.server.domain.dto.english.EnglishReviewCandidateView candidate : candidates) {
				if ("sentence".equals(candidate.getModule())) {
					dueSentence++;
				} else if ("grammar".equals(candidate.getModule())) {
					dueGrammar++;
				} else {
					dueWord++;
				}
			}

			view.setWordFinished(wordFinished);
			view.setWordMastered(wordMastered);
			view.setWordWeak(wordWeak);
			view.setWordFullyMastered(wordFullyMastered);
			view.setWordCoverage(unitWordTotal == 0 ? 0
					: (int) Math.round(wordCoverageSum * 1.0 / unitWordTotal));
			view.setWordPass(wordPass);
			if (wordSummary != null) {
				view.setWordPassRate(wordSummary.getWordPassRate());
				view.setSections(wordSummary.getSections());
			} else {
				view.setWordPassRate(0);
			}
			view.setSentenceFinished(sentenceFinished);
			view.setSentenceMastered(sentenceMastered);
			view.setSentenceFullyMastered(sentenceFullyMastered);
			view.setSentenceCoverage(sentenceTotal == 0 ? 0
					: (int) Math.round(sentenceCoverageSum * 1.0 / sentenceTotal));
			int sentenceCount = unit.getSentenceCount() == null ? 0 : unit.getSentenceCount();
			view.setSentencePassRate(sentenceCount == 0 ? 0
					: (int) Math.round(sentenceFullyMastered * 100.0 / sentenceCount));
			view.setGrammarFinished(grammarFinished);
			view.setMastery(mastery);
			view.setReviewDue(candidates.size());
			view.setReviewDueWord(dueWord);
			view.setReviewDueSentence(dueSentence);
			view.setReviewDueGrammar(dueGrammar);
			result.add(view);
		}
		return result;
	}

	@Override
	public List<EnglishSentenceView> sentences(String userId, String version, String grade, String term, String unit) {
		List<EnglishSentence> list = englishSentenceMapper.selectList(Wrappers.<EnglishSentence>lambdaQuery()
				.eq(version != null, EnglishSentence::getVersion, version)
				.eq(grade != null, EnglishSentence::getGrade, grade)
				.eq(term != null, EnglishSentence::getTerm, term)
				.eq(unit != null, EnglishSentence::getUnit, unit)
				.orderByAsc(EnglishSentence::getSection)
				.orderByAsc(EnglishSentence::getSort)
				.orderByAsc(EnglishSentence::getId));
		List<EnglishSentenceView> views = list.stream().map(this::toView).collect(Collectors.toList());
		fillSentenceFamiliarity(userId, views);
		return views;
	}

	@Override
	public List<EnglishGrammarView> grammars(String userId, String version, String grade, String term, String unit) {
		List<EnglishGrammar> list = englishGrammarMapper.selectList(Wrappers.<EnglishGrammar>lambdaQuery()
				.eq(version != null, EnglishGrammar::getVersion, version)
				.eq(grade != null, EnglishGrammar::getGrade, grade)
				.eq(term != null, EnglishGrammar::getTerm, term)
				.eq(unit != null, EnglishGrammar::getUnit, unit)
				.orderByAsc(EnglishGrammar::getSort)
				.orderByAsc(EnglishGrammar::getId));
		List<EnglishGrammarView> views = list.stream().map(this::toGrammarView).collect(Collectors.toList());
		fillGrammarFamiliarity(userId, views);
		return views;
	}

	@Override
	public void recordGrammar(String userId, String grammarId, boolean correct) {
		recordGrammar(userId, grammarId, correct, null, "practice");
	}

	@Override
	public void recordGrammar(String userId, String grammarId, boolean correct, String angle, String stage) {
		Date now = new Date();
		EnglishGrammarBook book = englishGrammarBookMapper.selectOne(
				Wrappers.<EnglishGrammarBook>lambdaQuery()
						.eq(EnglishGrammarBook::getUserId, userId)
						.eq(EnglishGrammarBook::getGrammarId, grammarId));

		if (book == null) {
			book = new EnglishGrammarBook();
			book.setUserId(userId);
			book.setGrammarId(grammarId);
			book.setFamiliarity(correct ? 1 : 0);
			book.setCorrectCount(correct ? 1 : 0);
			book.setWrongCount(correct ? 0 : 1);
			book.setLastReviewTime(now);
			book.setNextReviewTime(EnglishReviewScheduler.nextReviewTime(book.getFamiliarity()));
			englishGrammarBookMapper.insert(book);
		} else {
			int familiarity = EnglishReviewScheduler.adjustFamiliarity(
					book.getFamiliarity() == null ? 0 : book.getFamiliarity(), correct);
			book.setFamiliarity(familiarity);
			book.setCorrectCount((book.getCorrectCount() == null ? 0 : book.getCorrectCount()) + (correct ? 1 : 0));
			book.setWrongCount((book.getWrongCount() == null ? 0 : book.getWrongCount()) + (correct ? 0 : 1));
			book.setLastReviewTime(now);
			book.setNextReviewTime(EnglishReviewScheduler.nextReviewTime(familiarity));
			englishGrammarBookMapper.updateById(book);
		}

		writeLog(userId, "grammar", grammarId, 0, correct ? 1 : 0);
		String resolvedAngle = angle != null ? angle : EnglishExamAngle.GRAMMAR_CHOICE;
		String resolvedStage = normalizeStage(stage);
		englishLearningRuleService.recordAnswer(userId, EnglishExamAngle.MODULE_GRAMMAR, grammarId, resolvedAngle,
				correct, resolvedStage, true);

		// 记忆调度双写：旧三阶与复习档位保留，新引擎按遗忘曲线接管到期与薄弱判定
		try {
			ReviewAnswerCommand review = new ReviewAnswerCommand();
			review.setModule(ReviewConsts.MODULE_GRAMMAR);
			review.setKnowledgeId(grammarId);
			review.setCorrect(correct);
			review.setAngle(resolvedAngle);
			review.setDemand(ReviewDemand.of(resolvedAngle, resolvedStage));
			review.setFirstAttempt(true);
			memoryReviewService.recordAnswer(userId, review);
		}
		catch (Exception e) {
			log.warn("record grammar: memory review skipped grammar={}", grammarId, e);
		}

		// 成长档案：语法练习轨迹留痕（按 grammarId + 日期累加，幂等；失败不阻断）
		try {
			String date = LocalDate.now().toString();
			GrowthEventContext growth = new GrowthEventContext();
			growth.setStudentId(userId);
			growth.setSubjectId(englishSubjectId());
			growth.setEventType("GRAMMAR");
			growth.setSourceType("grammar");
			growth.setSourceId(grammarId + ":" + date);
			growth.setEventDate(date);
			growth.setQuestionCount(1);
			growth.setCorrectCount(correct ? 1 : 0);
			growth.setAccuracy(correct ? 100 : 0);
			EnglishGrammar grammar = englishGrammarMapper.selectById(grammarId);
			if (grammar != null && grammar.getTitle() != null) {
				List<String> names = new ArrayList<>();
				names.add(grammar.getTitle());
				growth.setKnowledgePoints(names);
			}
			growth.setTitle("英语语法练习");
			growthArchiveService.record(growth);
		}
		catch (Exception e) {
			log.warn("record grammar: growth record failed, ignored", e);
		}
	}

	@Override
	public List<EnglishSentenceView> studySentences(String userId, int limit) {
		List<EnglishSentenceBook> books = englishSentenceBookMapper.selectList(
				Wrappers.<EnglishSentenceBook>lambdaQuery()
						.eq(EnglishSentenceBook::getUserId, userId)
						.le(EnglishSentenceBook::getNextReviewTime, new Date())
						.orderByAsc(EnglishSentenceBook::getNextReviewTime)
						.last("LIMIT " + limit));

		List<EnglishSentenceView> views;
		if (books.isEmpty()) {
			views = englishSentenceMapper.selectList(Wrappers.<EnglishSentence>lambdaQuery()
							.orderByDesc(EnglishSentence::getCreateAt)
							.last("LIMIT " + limit))
					.stream().map(this::toView).collect(Collectors.toList());
		} else {
			List<String> sentenceIds = books.stream()
					.map(EnglishSentenceBook::getSentenceId)
					.collect(Collectors.toList());
			views = englishSentenceMapper.selectBatchIds(sentenceIds).stream()
					.map(this::toView)
					.collect(Collectors.toList());
		}
		fillSentenceFamiliarity(userId, views);
		return views;
	}

	/**
	 * 前端讲「学习阶段」用 learn / practice，规则服务只认 memory / practice / use，这里做一次收敛。
	 */
	private String normalizeStage(String stage) {
		if (stage == null) {
			return "practice";
		}
		if ("learn".equals(stage)) {
			return "memory";
		}
		if ("memory".equals(stage) || "use".equals(stage)) {
			return stage;
		}
		return "practice";
	}

	@Override
	public void recordSentence(String userId, String sentenceId, boolean correct) {
		recordSentence(userId, sentenceId, correct, null, "practice");
	}

	@Override
	public void recordSentence(String userId, String sentenceId, boolean correct, String angle, String stage) {
		Date now = new Date();
		EnglishSentenceBook book = englishSentenceBookMapper.selectOne(
				Wrappers.<EnglishSentenceBook>lambdaQuery()
						.eq(EnglishSentenceBook::getUserId, userId)
						.eq(EnglishSentenceBook::getSentenceId, sentenceId));

		if (book == null) {
			book = new EnglishSentenceBook();
			book.setUserId(userId);
			book.setSentenceId(sentenceId);
			book.setFamiliarity(correct ? 1 : 0);
			book.setCorrectCount(correct ? 1 : 0);
			book.setWrongCount(correct ? 0 : 1);
			book.setLastReviewTime(now);
			book.setNextReviewTime(EnglishReviewScheduler.nextReviewTime(book.getFamiliarity()));
			englishSentenceBookMapper.insert(book);
		} else {
			int familiarity = EnglishReviewScheduler.adjustFamiliarity(
					book.getFamiliarity() == null ? 0 : book.getFamiliarity(), correct);
			book.setFamiliarity(familiarity);
			book.setCorrectCount((book.getCorrectCount() == null ? 0 : book.getCorrectCount()) + (correct ? 1 : 0));
			book.setWrongCount((book.getWrongCount() == null ? 0 : book.getWrongCount()) + (correct ? 0 : 1));
			book.setLastReviewTime(now);
			book.setNextReviewTime(EnglishReviewScheduler.nextReviewTime(familiarity));
			englishSentenceBookMapper.updateById(book);
		}

		writeLog(userId, "sentence", sentenceId, 0, correct ? 1 : 0);
		// 逐句结果纳入「单元·句子」掌握度，供薄弱点检测使用
		EnglishSentence sentence = englishSentenceMapper.selectById(sentenceId);
		if (sentence != null) {
			englishPracticeEvaluator.record(userId, sentence.getVersion(), sentence.getGrade(), sentence.getTerm(),
					sentence.getUnit(), EnglishPracticeEvaluator.MODULE_SENTENCE, correct);
		}
		String resolvedAngle = angle != null ? angle : EnglishExamAngle.SENTENCE_BUILD;
		String resolvedStage = normalizeStage(stage);
		englishLearningRuleService.recordAnswer(userId, EnglishExamAngle.MODULE_SENTENCE, sentenceId, resolvedAngle,
				correct, resolvedStage, true);

		// 记忆调度双写：旧三阶与复习档位保留，新引擎按遗忘曲线接管到期与薄弱判定
		try {
			ReviewAnswerCommand review = new ReviewAnswerCommand();
			review.setModule(ReviewConsts.MODULE_SENTENCE);
			review.setKnowledgeId(sentenceId);
			review.setCorrect(correct);
			review.setAngle(resolvedAngle);
			review.setDemand(ReviewDemand.of(resolvedAngle, resolvedStage));
			review.setFirstAttempt(true);
			memoryReviewService.recordAnswer(userId, review);
		}
		catch (Exception e) {
			log.warn("record sentence: memory review skipped sentence={}", sentenceId, e);
		}
	}

	@Override
	public void recordScenarioPractice(String userId, String version, String grade, String term, String unit,
			String module, int correct, int total) {
		// 情景练习按整组正确率折算，纳入「单元·模块」掌握度
		englishPracticeEvaluator.recordBatch(userId, version, grade, term, unit, module, correct, total);
	}

	@Override
	public List<ReviewSessionView> reviewSession(String userId, int limit) {
		Date now = new Date();
		List<EnglishWordBook> wordBooks = englishWordBookMapper.selectList(
				Wrappers.<EnglishWordBook>lambdaQuery()
						.eq(EnglishWordBook::getUserId, userId)
						.le(EnglishWordBook::getNextReviewTime, now)
						.orderByAsc(EnglishWordBook::getNextReviewTime)
						.last("LIMIT " + limit));
		List<EnglishSentenceBook> sentenceBooks = englishSentenceBookMapper.selectList(
				Wrappers.<EnglishSentenceBook>lambdaQuery()
						.eq(EnglishSentenceBook::getUserId, userId)
						.le(EnglishSentenceBook::getNextReviewTime, now)
						.orderByAsc(EnglishSentenceBook::getNextReviewTime)
						.last("LIMIT " + limit));

		Map<String, EnglishWord> wordById = new HashMap<>();
		if (!wordBooks.isEmpty()) {
			List<String> ids = wordBooks.stream().map(EnglishWordBook::getWordId).collect(Collectors.toList());
			for (EnglishWord word : englishWordMapper.selectBatchIds(ids)) {
				wordById.put(word.getId(), word);
			}
		}
		Map<String, EnglishSentence> sentenceById = new HashMap<>();
		if (!sentenceBooks.isEmpty()) {
			List<String> ids = sentenceBooks.stream().map(EnglishSentenceBook::getSentenceId).collect(Collectors.toList());
			for (EnglishSentence sentence : englishSentenceMapper.selectBatchIds(ids)) {
				sentenceById.put(sentence.getId(), sentence);
			}
		}

		List<ReviewSessionView> all = new ArrayList<>();
		for (EnglishWordBook book : wordBooks) {
			EnglishWord word = wordById.get(book.getWordId());
			if (word == null) {
				continue;
			}
			ReviewSessionView view = new ReviewSessionView();
			view.setType("word");
			view.setId(word.getId());
			view.setPrompt(word.getSpell());
			view.setAnswer(word.getMeaning());
			view.setPhonetic(word.getPhonetic());
			view.setExampleSentence(word.getExampleSentence());
			view.setAudioUrl(word.getAudioUrl());
			view.setImageUrl(word.getImageUrl());
			view.setFamiliarity(book.getFamiliarity());
			view.setNextReviewTime(book.getNextReviewTime());
			all.add(view);
		}
		for (EnglishSentenceBook book : sentenceBooks) {
			EnglishSentence sentence = sentenceById.get(book.getSentenceId());
			if (sentence == null) {
				continue;
			}
			ReviewSessionView view = new ReviewSessionView();
			view.setType("sentence");
			view.setId(sentence.getId());
			view.setPrompt(sentence.getEn());
			view.setAnswer(sentence.getZh());
			view.setAudioUrl(sentence.getAudioUrl());
			view.setFamiliarity(book.getFamiliarity());
			view.setNextReviewTime(book.getNextReviewTime());
			all.add(view);
		}

		all.sort(Comparator.comparing(ReviewSessionView::getNextReviewTime,
				Comparator.nullsLast(Comparator.naturalOrder())));
		return all.stream().limit(limit).collect(Collectors.toList());
	}

	@Override
	public List<EnglishWordView> wordReviewSession(String userId, String version, String grade, Integer limit) {
		List<EnglishWordView> result = new ArrayList<>();
		if (userId == null) {
			return result;
		}
		// 一次复习最多 20 词：到期单词超过 20 个时，剩余的留到下一轮
		int size = MAX_WORD_REVIEW;
		if (limit != null && limit > 0) {
			size = Math.min(limit, MAX_WORD_REVIEW);
		}
		for (DueWord due : dueWords(userId, version, grade, size)) {
			EnglishWord word = due.getWord();
			EnglishWordBook book = due.getBook();
			EnglishWordView view = new EnglishWordView();
			view.setId(word.getId());
			view.setSpell(word.getSpell());
			view.setPhonetic(word.getPhonetic());
			view.setMeaning(word.getMeaning());
			view.setImageUrl(word.getImageUrl());
			view.setAudioUrl(word.getAudioUrl());
			view.setExampleSentence(word.getExampleSentence());
			view.setVersion(word.getVersion());
			view.setGrade(word.getGrade());
			view.setTerm(word.getTerm());
			view.setUnit(word.getUnit());
			view.setSection(word.getSection());
			view.setLevel(word.getLevel());
			view.setFamiliarity(book == null || book.getFamiliarity() == null ? 0 : book.getFamiliarity());
			view.setCorrectCount(book == null || book.getCorrectCount() == null ? 0 : book.getCorrectCount());
			view.setWrongCount(book == null || book.getWrongCount() == null ? 0 : book.getWrongCount());
			result.add(view);
		}
		log.debug("单词复习队列：去重后取 {} 个（上限 {}）", result.size(), size);
		return result;
	}

	@Override
	public EnglishWordReviewSummaryView wordReviewSummary(String userId, String version, String grade) {
		EnglishWordReviewSummaryView view = new EnglishWordReviewSummaryView();
		view.setUnits(new ArrayList<>());
		view.setBatchSize(MAX_WORD_REVIEW);
		if (userId == null) {
			return view;
		}
		// 概览要给出「一共多少词待复习」，因此不限量；单次练习仍按 MAX_WORD_REVIEW 截断
		List<DueWord> due = dueWords(userId, version, grade, 0);
		Set<String> unitKeys = new LinkedHashSet<>();
		for (DueWord item : due) {
			Integer familiarity = item.getBook() == null ? null : item.getBook().getFamiliarity();
			int level = familiarity == null ? 0 : familiarity;
			if (level <= 1) {
				view.setUnfamiliar(view.getUnfamiliar() + 1);
			} else if (level == 2) {
				view.setOrdinary(view.getOrdinary() + 1);
			} else {
				view.setFamiliar(view.getFamiliar() + 1);
			}
			if (StringUtils.hasText(item.getWord().getUnit())) {
				unitKeys.add(item.getWord().getUnit());
			}
		}
		view.setDue(due.size());
		view.setUnitCount(unitKeys.size());
		for (String unit : unitKeys) {
			if (view.getUnits().size() >= 4) {
				break;
			}
			view.getUnits().add(unit);
		}
		return view;
	}

	/**
	 * 取该年级「已到复习时间」的单词：按拼写去重、按下次复习时间升序（越久没复习越靠前）。
	 *
	 * @param limit 上限，<=0 表示不限量
	 */
	private List<DueWord> dueWords(String userId, String version, String grade, int limit) {
		List<DueWord> result = new ArrayList<>();
		if (userId == null) {
			return result;
		}
		List<EnglishWord> words = englishWordMapper.selectList(Wrappers.<EnglishWord>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishWord::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishWord::getGrade, grade)
				.orderByAsc(EnglishWord::getGrade)
				.orderByAsc(EnglishWord::getUnit)
				.orderByAsc(EnglishWord::getSpell));
		if (words.isEmpty()) {
			return result;
		}
		Map<String, EnglishWord> wordById = new HashMap<>();
		for (EnglishWord word : words) {
			wordById.put(word.getId(), word);
		}
		// 只取「已到复习时间」的单词：按复习调度模型没有到期项就返回空列表，前端显示 0 词；
		// 旧实现无条件凑满一批，会把刚学完、还很熟的生词也排进来。
		List<EnglishWordBook> dueBooks = englishWordBookMapper.selectList(
				Wrappers.<EnglishWordBook>lambdaQuery()
						.eq(EnglishWordBook::getUserId, userId)
						.le(EnglishWordBook::getNextReviewTime, new Date())
						.orderByAsc(EnglishWordBook::getNextReviewTime)
						.orderByAsc(EnglishWordBook::getFamiliarity));
		// 同一拼写在多册重复出现时只保留一条，避免一轮里问两遍同一个词
		Set<String> picked = new HashSet<>();
		for (EnglishWordBook book : dueBooks) {
			if (book.getWordId() == null) {
				continue;
			}
			EnglishWord word = wordById.get(book.getWordId());
			if (word == null || !StringUtils.hasText(word.getSpell())) {
				continue;
			}
			String key = word.getSpell().trim().toLowerCase();
			if (!picked.add(key)) {
				continue;
			}
			result.add(new DueWord(word, book));
			if (limit > 0 && result.size() >= limit) {
				break;
			}
		}
		log.debug("单词复习到期：到期记录 {} 条，去重后 {} 个（上限 {}）", dueBooks.size(), result.size(), limit);
		return result;
	}

	/** 到期单词及其学习记录（学习记录可能为空，用于概览统计） */
	private static final class DueWord {

		private final EnglishWord word;

		private final EnglishWordBook book;

		private DueWord(EnglishWord word, EnglishWordBook book) {
			this.word = word;
			this.book = book;
		}

		private EnglishWord getWord() {
			return word;
		}

		private EnglishWordBook getBook() {
			return book;
		}
	}

	@Override
	public StudentPreviewCompleteView recordSession(String userId, String type, int durationSeconds, int correctCount) {
		writeLog(userId, type, "-", durationSeconds, correctCount);
		return settleSessionReward(userId, type);
	}

	@Override
	public List<EnglishWrongQuestionView> wrongQuestions(String userId, Integer limit) {
		if (userId == null) {
			return new ArrayList<>();
		}
		Map<String, EnglishWrongQuestionView> byQuestion = new LinkedHashMap<>();
		String subjectId = englishSubjectId();
		// 已被消灭的题目（学员在复习页重做正确后落库），聚合错题时剔除
		Set<String> eliminated = englishWrongRedoMapper.selectList(Wrappers.<EnglishWrongRedo>lambdaQuery()
						.eq(EnglishWrongRedo::getStudentId, userId))
				.stream().map(EnglishWrongRedo::getQuestionId).filter(StringUtils::hasText)
				.collect(Collectors.toSet());
		// 该学员在英语学科下的全部检测记录（最近在前，取最近一次题目快照与做错时间）
		List<DetectRecord> records = subjectId == null ? new ArrayList<>()
				: detectRecordMapper.selectList(Wrappers.<DetectRecord>lambdaQuery()
						.eq(DetectRecord::getStudentId, userId)
						.eq(DetectRecord::getSubjectId, subjectId)
						.orderByDesc(DetectRecord::getCreateAt));
		for (DetectRecord record : records) {
			List<DetectReportView.Detail> details = fromJson(record.getDetails(),
					new TypeReference<List<DetectReportView.Detail>>() {
					});
			if (details == null) {
				continue;
			}
			for (DetectReportView.Detail detail : details) {
				// 只统计做错的题（correct=0），未作答/未判分不计入
				if (detail.getCorrect() == null || detail.getCorrect() != 0
						|| detail.getQuestion() == null
						|| !StringUtils.hasText(detail.getQuestionId())) {
					continue;
				}
				if (eliminated.contains(detail.getQuestionId())) {
					continue;
				}
				EnglishWrongQuestionView view = byQuestion.get(detail.getQuestionId());
				if (view == null) {
					view = new EnglishWrongQuestionView();
					view.setQuestionId(detail.getQuestionId());
					view.setQuestionType(detail.getQuestionType());
					view.setChapter(detail.getChapter());
					view.setKnowledgePoint(detail.getKnowledgePoint());
					view.setQuestion(detail.getQuestion());
					view.setWrongCount(0);
					view.setLastWrongTime(record.getCreateAt());
					byQuestion.put(detail.getQuestionId(), view);
				}
				view.setWrongCount(view.getWrongCount() + 1);
			}
		}
		// 练习错题本（阅读/单元/语法练习交卷时单独落库），与检测记录聚合结果合并
		List<EnglishWrongQuestion> stored = englishWrongQuestionMapper.selectList(
				Wrappers.<EnglishWrongQuestion>lambdaQuery()
						.eq(EnglishWrongQuestion::getUserId, userId)
						.eq(EnglishWrongQuestion::getEliminated, 0)
						.orderByDesc(EnglishWrongQuestion::getLastWrongTime));
		for (EnglishWrongQuestion wrong : stored) {
			if (!StringUtils.hasText(wrong.getQuestionId()) || byQuestion.containsKey(wrong.getQuestionId())) {
				continue;
			}
			EnglishWrongQuestionView view = new EnglishWrongQuestionView();
			view.setQuestionId(wrong.getQuestionId());
			view.setQuestionType(wrong.getQuestionType());
			view.setChapter(StringUtils.hasText(wrong.getChapter()) ? wrong.getChapter() : wrong.getUnit());
			view.setKnowledgePoint(wrong.getKnowledgePoint());
			view.setModule(normalizeWrongModule(wrong.getModule(), wrong.getQuestionId(), wrong.getKnowledgePoint()));
			view.setUnit(StringUtils.hasText(wrong.getUnit()) ? wrong.getUnit() : wrong.getChapter());
			view.setSourceId(sourceIdOfQuestionId(wrong.getQuestionId()));
			view.setQuestion(stripAnswer(fromJson(wrong.getQuestionJson(),
					new TypeReference<StudentQuestionView>() {
					})));
			view.setWrongCount(wrong.getWrongCount() == null ? 1 : wrong.getWrongCount());
			view.setLastWrongTime(wrong.getLastWrongTime());
			byQuestion.put(wrong.getQuestionId(), view);
		}
		// 检测记录聚合出来的错题没有模块字段，按题目内容键回推
		for (EnglishWrongQuestionView view : byQuestion.values()) {
			if (!StringUtils.hasText(view.getModule())) {
				view.setModule(normalizeWrongModule(null, view.getQuestionId(), view.getKnowledgePoint()));
			}
			if (!StringUtils.hasText(view.getUnit())) {
				view.setUnit(view.getChapter());
			}
			if (!StringUtils.hasText(view.getSourceId())) {
				view.setSourceId(sourceIdOfQuestionId(view.getQuestionId()));
			}
		}
		// 按「必做题型是否都答对」标注该单词 / 句式的覆盖度，供错题本按单元展示进度
		fillWrongCoverage(userId, byQuestion.values());
		// 必做题全部答对的知识点视为已消灭：即使旧错题记录还在，也不再出现在错题本
		byQuestion.values().removeIf(view -> Boolean.TRUE.equals(view.getFullyMastered()));
		List<EnglishWrongQuestionView> list = new ArrayList<>(byQuestion.values());
		if (limit != null && limit > 0 && list.size() > limit) {
			return new ArrayList<>(list.subList(0, limit));
		}
		return list;
	}

	@Override
	public StudentQuestionView wrongQuestion(String userId, String questionId) {
		if (userId == null || !StringUtils.hasText(questionId)) {
			return null;
		}
		EnglishWrongQuestion stored = findStoredWrong(userId, questionId);
		if (stored != null) {
			// 内容包题目（阅读/单元练习）没有 t_template 记录，直接回放交卷时的题目快照
			return fromJson(stored.getQuestionJson(), new TypeReference<StudentQuestionView>() {
			});
		}
		// 仅允许取本人英语错题，防越权取题
		boolean isWrong = wrongQuestions(userId, null).stream()
				.anyMatch(view -> questionId.equals(view.getQuestionId()));
		if (!isWrong) {
			return null;
		}
		Template template = templateMapper.selectById(questionId);
		if (template == null) {
			return null;
		}
		StudentQuestionView view = new StudentQuestionView();
		view.setId(template.getId());
		view.setName(template.getName());
		view.setQuestionType(template.getQuestionType());
		view.setTag(template.getTag());
		// 重做需实时判分并展示正确答案，此处返回题目原始内容（含标准答案）
		view.setSchema(template.getTemplate());
		return view;
	}

	@Override
	public StudentWrongRedoView redoWrong(String userId, StudentWrongRedoRequest request) {
		if (userId == null || request == null || !StringUtils.hasText(request.getQuestionId())) {
			throw new ValidationException("题目ID不能为空");
		}
		String questionId = request.getQuestionId();
		EnglishWrongQuestion stored = findStoredWrong(userId, questionId);
		if (stored != null) {
			return redoStoredWrong(userId, stored, request);
		}
		// 仅允许重做本人英语错题，防越权
		boolean isWrong = wrongQuestions(userId, null).stream()
				.anyMatch(view -> questionId.equals(view.getQuestionId()));
		if (!isWrong) {
			throw new ValidationException("未找到该错题");
		}
		Template template = templateMapper.selectById(questionId);
		if (template == null || template.getTemplate() == null) {
			throw new ValidationException("题目不存在");
		}
		StudentWrongRedoView view = new StudentWrongRedoView();
		view.setOk(true);
		Integer correct;
		try {
			correct = AnswerJudgeUtil.evaluate(template.getTemplate(), request.getAnswer());
		}
		catch (Exception e) {
			throw new ValidationException("作答内容无法判分");
		}
		if (!Integer.valueOf(1).equals(correct)) {
			return view;
		}
		// 幂等落库：同一学员同一题只记一条「已消灭」
		Long exists = englishWrongRedoMapper.selectCount(Wrappers.<EnglishWrongRedo>lambdaQuery()
				.eq(EnglishWrongRedo::getStudentId, userId)
				.eq(EnglishWrongRedo::getQuestionId, questionId));
		if (exists == null || exists == 0) {
			EnglishWrongRedo redo = new EnglishWrongRedo();
			redo.setStudentId(userId);
			redo.setQuestionId(questionId);
			englishWrongRedoMapper.insert(redo);
		}
		view.setRemoved(true);
		return view;
	}

	/**
	 * 错题本模块归一：优先用落库模块，其次按融合题目内容键，最后按知识点名称兜底。
	 *
	 * @param storedModule 落库模块（阅读 / 完形 / 语法等，可空）
	 * @param questionId 题目内容键
	 * @param knowledgePoint 知识点名称
	 * @return word / sentence / grammar / other
	 */
	private String normalizeWrongModule(String storedModule, String questionId, String knowledgePoint) {
		String parsed = moduleOfQuestionId(questionId);
		if (parsed != null) {
			return parsed;
		}
		if (StringUtils.hasText(storedModule)) {
			String value = storedModule.trim().toLowerCase();
			if (value.contains("word")) {
				return EnglishExamAngle.MODULE_WORD;
			}
			if (value.contains("sentence") || value.contains("pattern")) {
				return EnglishExamAngle.MODULE_SENTENCE;
			}
			if (value.contains("grammar")) {
				return EnglishExamAngle.MODULE_GRAMMAR;
			}
		}
		if (StringUtils.hasText(knowledgePoint)) {
			String kp = knowledgePoint.trim();
			if (kp.contains("单词") || kp.contains("词汇") || kp.contains("词义") || kp.contains("拼写")) {
				return EnglishExamAngle.MODULE_WORD;
			}
			if (kp.contains("句式") || kp.contains("句子") || kp.contains("句型")) {
				return EnglishExamAngle.MODULE_SENTENCE;
			}
		}
		return "other";
	}

	/**
	 * 按融合题目内容键（fusion:type:version:grade:term:unit:sourceId:hash）回推模块。
	 */
	private String moduleOfQuestionId(String questionId) {
		if (!StringUtils.hasText(questionId) || !questionId.startsWith("fusion:")) {
			return null;
		}
		if (questionId.startsWith("fusion:word:")) {
			return EnglishExamAngle.MODULE_WORD;
		}
		if (questionId.startsWith("fusion:pattern")) {
			return EnglishExamAngle.MODULE_SENTENCE;
		}
		if (questionId.startsWith("fusion:grammar")) {
			return EnglishExamAngle.MODULE_GRAMMAR;
		}
		return null;
	}

	/**
	 * 从融合题目内容键中取来源知识点 ID（单词 / 句式 ID），非融合题返回 null。
	 */
	private String sourceIdOfQuestionId(String questionId) {
		if (!StringUtils.hasText(questionId) || !questionId.startsWith("fusion:")) {
			return null;
		}
		String[] parts = questionId.split(":");
		// fusion:type:version:grade:term:unit:sourceId:hash
		return parts.length >= 8 ? parts[6] : null;
	}

	/**
	 * 为错题回填所属单词 / 句式的必做题覆盖度，错题本据此展示「还差哪几种题型」。
	 */
	private void fillWrongCoverage(String userId, java.util.Collection<EnglishWrongQuestionView> views) {
		if (views == null || views.isEmpty()) {
			return;
		}
		List<String> wordIds = new ArrayList<>();
		List<String> sentenceIds = new ArrayList<>();
		for (EnglishWrongQuestionView view : views) {
			if (!StringUtils.hasText(view.getSourceId())) {
				continue;
			}
			if (EnglishExamAngle.MODULE_WORD.equals(view.getModule()) && !wordIds.contains(view.getSourceId())) {
				wordIds.add(view.getSourceId());
			} else if (EnglishExamAngle.MODULE_SENTENCE.equals(view.getModule())
					&& !sentenceIds.contains(view.getSourceId())) {
				sentenceIds.add(view.getSourceId());
			}
		}
		Map<String, List<String>> wordCorrect = wordIds.isEmpty() ? new HashMap<>()
				: englishLearningRuleService.angleCorrect(userId, EnglishExamAngle.MODULE_WORD, wordIds);
		Map<String, List<String>> sentenceCorrect = sentenceIds.isEmpty() ? new HashMap<>()
				: englishLearningRuleService.angleCorrect(userId, EnglishExamAngle.MODULE_SENTENCE, sentenceIds);
		for (EnglishWrongQuestionView view : views) {
			String module = view.getModule();
			if (!EnglishExamAngle.MODULE_WORD.equals(module) && !EnglishExamAngle.MODULE_SENTENCE.equals(module)) {
				continue;
			}
			if (!StringUtils.hasText(view.getSourceId())) {
				continue;
			}
			List<String> correct = EnglishExamAngle.MODULE_WORD.equals(module)
					? wordCorrect.get(view.getSourceId())
					: sentenceCorrect.get(view.getSourceId());
			view.setCoverageRate(EnglishMastery.coverageRate(module, correct));
			view.setFullyMastered(EnglishMastery.fullyMastered(module, correct));
			List<String> remaining = EnglishMastery.remainingAngles(module, correct);
			view.setRemainingAngles(remaining);
			view.setRemainingCount(remaining.size());
		}
	}

	/**
	 * 查询练习错题本中的未消灭错题（没有则返回 null）。
	 */
	private EnglishWrongQuestion findStoredWrong(String userId, String questionId) {
		EnglishWrongQuestion wrong = englishWrongQuestionMapper.selectOne(Wrappers.<EnglishWrongQuestion>lambdaQuery()
				.eq(EnglishWrongQuestion::getUserId, userId)
				.eq(EnglishWrongQuestion::getQuestionId, questionId)
				.eq(EnglishWrongQuestion::getEliminated, 0)
				.last("LIMIT 1"));
		return wrong;
	}

	/**
	 * 重做练习错题：按快照判分，答对后标记消灭。
	 */
	private StudentWrongRedoView redoStoredWrong(String userId, EnglishWrongQuestion stored,
			StudentWrongRedoRequest request) {
		StudentQuestionView question = fromJson(stored.getQuestionJson(),
				new TypeReference<StudentQuestionView>() {
				});
		if (question == null || question.getSchema() == null) {
			throw new ValidationException("题目不存在");
		}
		StudentWrongRedoView view = new StudentWrongRedoView();
		view.setOk(true);
		Integer correct;
		try {
			correct = AnswerJudgeUtil.evaluate(question.getSchema(), request.getAnswer());
		}
		catch (Exception e) {
			throw new ValidationException("作答内容无法判分");
		}
		if (!Integer.valueOf(1).equals(correct)) {
			return view;
		}
		stored.setEliminated(1);
		englishWrongQuestionMapper.updateById(stored);
		// 同题可能也出现在检测记录聚合结果里，同步写一条「已消灭」保证两处口径一致
		Long exists = englishWrongRedoMapper.selectCount(Wrappers.<EnglishWrongRedo>lambdaQuery()
				.eq(EnglishWrongRedo::getStudentId, userId)
				.eq(EnglishWrongRedo::getQuestionId, stored.getQuestionId()));
		if (exists == null || exists == 0) {
			EnglishWrongRedo redo = new EnglishWrongRedo();
			redo.setStudentId(userId);
			redo.setQuestionId(stored.getQuestionId());
			englishWrongRedoMapper.insert(redo);
		}
		view.setRemoved(true);
		return view;
	}

	/**
	 * 错题列表展示时剥离标准答案，避免直接看答案。
	 */
	private StudentQuestionView stripAnswer(StudentQuestionView question) {
		if (question == null || question.getSchema() == null || question.getSchema().getAttribute() == null) {
			return question;
		}
		question.getSchema().getAttribute().setExamCorrectAnswer(null);
		return question;
	}

	/**
	 * 将 JSON 字符串反序列化为指定类型（解析失败返回 null）。
	 *
	 * @param <T>    目标类型
	 * @param json   JSON 字符串
	 * @param type   目标类型引用
	 * @return 反序列化结果
	 */
	private <T> T fromJson(String json, TypeReference<T> type) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return objectMapper.readValue(json, type);
		}
		catch (Exception e) {
			log.warn("english review: detect record json parse failed, ignored", e);
			return null;
		}
	}

	/**
	 * 结算英语学习会话奖励（学习币 + 学海积分）。
	 *
	 * <p>与主系统共用 {@link RewardService}：同一份行为记录、积分累计、头衔晋升与单科学币上限。
	 * 幂等键按「英语行为类型 + 自然日」生成，保证每个类型每天只发一次，避免重复刷取。</p>
	 */
	private StudentPreviewCompleteView settleSessionReward(String userId, String type) {
		StudentPreviewCompleteView view = new StudentPreviewCompleteView();
		String action = englishAction(type);
		if (action == null) {
			view.setOk(false);
			return view;
		}
		RewardContext context = new RewardContext();
		context.setUserId(userId);
		context.setActionType(action);
		context.setSubjectId(englishSubjectId());
		context.setRefId("en:" + type + ":" + LocalDate.now());
		try {
			StudentPreviewCompleteView result = rewardService.settle(context);
			return result == null ? view : result;
		}
		catch (Exception e) {
			// 奖励结算异常不阻断英语学习
			log.warn("english session: reward settle failed, ignored. user={}, type={}", userId, type, e);
			view.setOk(false);
			return view;
		}
	}

	/**
	 * 英语学习类型 → 奖励行为类型。
	 *
	 * @param type 会话类型 word / sentence / word-quiz / review / drill
	 * @return 奖励行为类型；未知类型返回 null（不结算）
	 */
	private String englishAction(String type) {
		if (type == null) {
			return null;
		}
		switch (type) {
			case "word":
				return StudentRewardConstants.ACTION_EN_WORD;
			case "sentence":
				return StudentRewardConstants.ACTION_EN_SENTENCE;
			case "word-quiz":
				return StudentRewardConstants.ACTION_EN_WORD_QUIZ;
			case "review":
				return StudentRewardConstants.ACTION_EN_REVIEW;
			case "drill":
				return StudentRewardConstants.ACTION_EN_DRILL;
			case "scenario":
				return StudentRewardConstants.ACTION_EN_SCENARIO;
			case "pattern":
				return StudentRewardConstants.ACTION_EN_PATTERN;
			default:
				return null;
		}
	}

	/**
	 * 解析英语学科 ID（{@code t_subject.code='ENGLISH'}），使学习币计入英语学科学期上限。
	 */
	private String englishSubjectId() {
		Subject subject = subjectMapper.selectOne(Wrappers.<Subject>lambdaQuery()
				.eq(Subject::getCode, "ENGLISH")
				.last("limit 1"));
		return subject == null ? null : subject.getId();
	}

	/**
	 * 写入一条英语学习记录。
	 *
	 * @param userId       学员用户 ID
	 * @param type         学习类型
	 * @param contentId    学习内容 ID
	 * @param duration     学习时长
	 * @param correctCount 正确题数
	 */
	private void writeLog(String userId, String type, String contentId, int duration, int correctCount) {
		EnglishLearningLog log = new EnglishLearningLog();
		log.setUserId(userId);
		log.setType(type);
		log.setContentId(contentId);
		log.setDuration(duration);
		log.setCorrectCount(correctCount);
		log.setCreatedAt(new Date());
		englishLearningLogMapper.insert(log);
	}

	/**
	 * 查询指定学员在一批单词上的单词本记录。
	 *
	 * @param userId  学员用户 ID
	 * @param wordIds 单词 ID 列表
	 * @return 单词本记录列表，入参无效时返回空列表
	 */
	private List<EnglishWordBook> loadWordBooks(String userId, List<String> wordIds) {
		if (userId == null || wordIds.isEmpty()) {
			return new ArrayList<>();
		}
		return englishWordBookMapper.selectList(Wrappers.<EnglishWordBook>lambdaQuery()
				.eq(EnglishWordBook::getUserId, userId)
				.in(EnglishWordBook::getWordId, wordIds));
	}

	/**
	 * 查询指定学员在一批句子上的句子本记录。
	 *
	 * @param userId      学员用户 ID
	 * @param sentenceIds 句子 ID 列表
	 * @return 句子本记录列表，入参无效时返回空列表
	 */
	private List<EnglishSentenceBook> loadSentenceBooks(String userId, List<String> sentenceIds) {
		if (userId == null || sentenceIds.isEmpty()) {
			return new ArrayList<>();
		}
		return englishSentenceBookMapper.selectList(Wrappers.<EnglishSentenceBook>lambdaQuery()
				.eq(EnglishSentenceBook::getUserId, userId)
				.in(EnglishSentenceBook::getSentenceId, sentenceIds));
	}

	/**
	 * 查询指定学员在一批语法点上的语法本记录。
	 *
	 * @param userId     学员用户 ID
	 * @param grammarIds 语法点 ID 列表
	 * @return 语法本记录列表，入参无效时返回空列表
	 */
	private List<EnglishGrammarBook> loadGrammarBooks(String userId, List<String> grammarIds) {
		if (userId == null || grammarIds.isEmpty()) {
			return new ArrayList<>();
		}
		return englishGrammarBookMapper.selectList(Wrappers.<EnglishGrammarBook>lambdaQuery()
				.eq(EnglishGrammarBook::getUserId, userId)
				.in(EnglishGrammarBook::getGrammarId, grammarIds));
	}

	/**
	 * 为句子视图回填当前学员的熟悉度与对错次数。
	 *
	 * @param userId 学员用户 ID
	 * @param views  句子视图列表
	 */
	private void fillSentenceFamiliarity(String userId, List<EnglishSentenceView> views) {
		if (userId == null || views.isEmpty()) {
			return;
		}
		List<String> sentenceIds = views.stream().map(EnglishSentenceView::getId).collect(Collectors.toList());
		Map<String, EnglishSentenceBook> bookBySentence = englishSentenceBookMapper.selectList(
						Wrappers.<EnglishSentenceBook>lambdaQuery()
								.eq(EnglishSentenceBook::getUserId, userId)
								.in(EnglishSentenceBook::getSentenceId, sentenceIds))
				.stream()
				.collect(Collectors.toMap(EnglishSentenceBook::getSentenceId, b -> b, (a, b) -> b));
		// 三态与已用考察角度：句式通关页按题型画圆环需要，与句子本 familiarity 并存、互不覆盖
		Map<String, cn.wisestar.server.domain.dto.english.EnglishLearningStateView> states =
				englishLearningRuleService.loadStates(userId, List.of(EnglishExamAngle.MODULE_SENTENCE));
		Map<String, List<String>> usedAngles = englishLearningRuleService.angleUsed(userId,
				EnglishExamAngle.MODULE_SENTENCE, sentenceIds);
		// 进度条只看答对过的角度：答错也会写入 angleUsed，不能拿来当完成度
		Map<String, List<String>> correctAngles = englishLearningRuleService.angleCorrect(userId,
				EnglishExamAngle.MODULE_SENTENCE, sentenceIds);
		views.forEach(v -> {
			EnglishSentenceBook book = bookBySentence.get(v.getId());
			v.setFamiliarity(book == null || book.getFamiliarity() == null ? 0 : book.getFamiliarity());
			v.setCorrectCount(book == null || book.getCorrectCount() == null ? 0 : book.getCorrectCount());
			v.setWrongCount(book == null || book.getWrongCount() == null ? 0 : book.getWrongCount());
			cn.wisestar.server.domain.dto.english.EnglishLearningStateView state = states.get(
					EnglishExamAngle.MODULE_SENTENCE + "|" + v.getId());
			String stateValue = state == null || state.getState() == null
					? EnglishStateRule.UNFAMILIAR
					: state.getState();
			v.setMasteryState(stateValue);
			v.setMasteryStateLabel(EnglishMastery.stateLabel(stateValue));
			int masteryLevel = EnglishMastery.sentenceLevel(book);
			v.setMasteryLevel(masteryLevel);
			v.setMasteryLabel(EnglishMastery.label(masteryLevel));
			List<String> used = usedAngles.get(v.getId());
			v.setAngleUsed(used == null ? java.util.Collections.emptyList() : used);
			List<String> correct = correctAngles.get(v.getId());
			v.setAngleCorrect(correct == null ? java.util.Collections.emptyList() : correct);
			List<String> required = EnglishExamAngle.requiredAnglesOf(EnglishExamAngle.MODULE_SENTENCE);
			v.setRequiredAngles(required);
			v.setCoverageRate(EnglishMastery.coverageRate(EnglishExamAngle.MODULE_SENTENCE, v.getAngleCorrect()));
			v.setFullyMastered(EnglishMastery.fullyMastered(EnglishExamAngle.MODULE_SENTENCE, v.getAngleCorrect()));
		});
	}

	/**
	 * 为语法点视图回填当前学员的熟悉度与对错次数。
	 *
	 * @param userId 学员用户 ID
	 * @param views  语法点视图列表
	 */
	private void fillGrammarFamiliarity(String userId, List<EnglishGrammarView> views) {
		if (userId == null || views.isEmpty()) {
			return;
		}
		List<String> grammarIds = views.stream().map(EnglishGrammarView::getId).collect(Collectors.toList());
		Map<String, EnglishGrammarBook> bookByGrammar = englishGrammarBookMapper.selectList(
						Wrappers.<EnglishGrammarBook>lambdaQuery()
								.eq(EnglishGrammarBook::getUserId, userId)
								.in(EnglishGrammarBook::getGrammarId, grammarIds))
				.stream()
				.collect(Collectors.toMap(EnglishGrammarBook::getGrammarId, b -> b, (a, b) -> b));
		views.forEach(v -> {
			EnglishGrammarBook book = bookByGrammar.get(v.getId());
			v.setFamiliarity(book == null || book.getFamiliarity() == null ? 0 : book.getFamiliarity());
			v.setCorrectCount(book == null || book.getCorrectCount() == null ? 0 : book.getCorrectCount());
			v.setWrongCount(book == null || book.getWrongCount() == null ? 0 : book.getWrongCount());
		});
	}

	/**
	 * 判断指定复习时间是否已到期。
	 *
	 * @param nextReviewTime 下次复习时间
	 * @param now            当前时间
	 * @return 已到期返回 true，否则返回 false
	 */
	private boolean isDue(Date nextReviewTime, Date now) {
		return nextReviewTime != null && !nextReviewTime.after(now);
	}

	/**
	 * 将英语句子实体转换为视图对象。
	 *
	 * @param entity 句子实体
	 * @return 句子视图
	 */
	private EnglishSentenceView toView(EnglishSentence entity) {
		EnglishSentenceView view = new EnglishSentenceView();
		view.setId(entity.getId());
		view.setEn(entity.getEn());
		view.setZh(entity.getZh());
		view.setAudioUrl(entity.getAudioUrl());
		view.setVersion(entity.getVersion());
		view.setGrade(entity.getGrade());
		view.setTerm(entity.getTerm());
		view.setUnit(entity.getUnit());
		view.setSection(entity.getSection());
		view.setSort(entity.getSort());
		return view;
	}

	/** H2 的 json 列按字符串写入时会被二次编码，读取时解包为原始 JSON 文本。 */
	private String unwrapGrammarJson(String raw) {
		if (raw == null || raw.isBlank()) {
			return raw;
		}
		String value = raw.trim();
		if (!value.startsWith("\"") || !value.endsWith("\"")) {
			return raw;
		}
		try {
			JsonNode node = objectMapper.readTree(value);
			return node.isTextual() ? node.asText() : raw;
		}
		catch (Exception e) {
			return raw;
		}
	}

	/**
	 * 将英语语法点实体转换为视图对象。
	 *
	 * @param entity 语法点实体
	 * @return 语法点视图
	 */
	private EnglishGrammarView toGrammarView(EnglishGrammar entity) {
		EnglishGrammarView view = new EnglishGrammarView();
		view.setId(entity.getId());
		view.setTitle(entity.getTitle());
		view.setContent(entity.getContent());
		view.setStructure(entity.getStructure());
		view.setTextbook(entity.getTextbook());
		view.setSamples(entity.getSamples());
		view.setExamples(entity.getExamples());
		view.setExercises(unwrapGrammarJson(entity.getExercises()));
		view.setVersion(entity.getVersion());
		view.setGrade(entity.getGrade());
		view.setTerm(entity.getTerm());
		view.setUnit(entity.getUnit());
		view.setSection(entity.getSection());
		view.setSort(entity.getSort());
		view.setUpdateAt(entity.getUpdateAt());
		return view;
	}

}
