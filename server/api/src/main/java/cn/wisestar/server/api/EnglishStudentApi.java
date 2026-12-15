package cn.wisestar.server.api;

import cn.wisestar.server.core.uitls.SecurityContextUtils;
import cn.wisestar.server.domain.dto.detect.DetectReportView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnosePaperView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseRequest;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectPaperView;
import cn.wisestar.server.domain.dto.english.EnglishDetectRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishGrammarView;
import cn.wisestar.server.domain.dto.english.EnglishLearnStateRequest;
import cn.wisestar.server.domain.dto.english.EnglishPatternScenarioView;
import cn.wisestar.server.domain.dto.english.EnglishPracticeHistoryView;
import cn.wisestar.server.domain.dto.english.EnglishPracticeRecordRequest;
import cn.wisestar.server.domain.dto.english.EnglishPracticeRecordView;
import cn.wisestar.server.domain.dto.english.EnglishDailySummaryView;
import cn.wisestar.server.domain.dto.english.EnglishPracticeSummaryView;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudView;
import cn.wisestar.server.domain.dto.english.EnglishReviewCandidateView;
import cn.wisestar.server.domain.dto.english.EnglishSectionProgressView;
import cn.wisestar.server.domain.dto.english.EnglishClozeView;
import cn.wisestar.server.domain.dto.english.EnglishReadingView;
import cn.wisestar.server.domain.dto.english.EnglishScenarioView;
import cn.wisestar.server.domain.dto.english.EnglishSentenceExercise;
import cn.wisestar.server.domain.dto.english.EnglishSentenceView;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperView;
import cn.wisestar.server.domain.dto.english.EnglishUnitProgressView;
import cn.wisestar.server.domain.dto.english.EnglishWrongQuestionView;
import cn.wisestar.server.domain.dto.english.EnglishWordReviewSummaryView;
import cn.wisestar.server.domain.dto.english.EnglishWordView;
import cn.wisestar.server.domain.dto.english.ReviewSessionView;
import cn.wisestar.server.domain.dto.student.StudentPreviewCompleteView;
import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import cn.wisestar.server.domain.dto.student.StudentWrongRedoRequest;
import cn.wisestar.server.domain.dto.student.StudentWrongRedoView;
import cn.wisestar.server.service.EnglishClozeService;
import cn.wisestar.server.service.EnglishLearningRuleService;import cn.wisestar.server.service.EnglishPracticeRecordService;
import cn.wisestar.server.service.EnglishReadAloudService;
import cn.wisestar.server.service.EnglishReadingService;
import cn.wisestar.server.service.EnglishScenarioPackService;
import cn.wisestar.server.service.EnglishSentencePackService;
import cn.wisestar.server.service.EnglishStudentService;
import cn.wisestar.server.service.EnglishTtsService;
import cn.wisestar.server.service.EnglishUnitPaperService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 英语学员学习接口（学生端学习中心）。
 *
 * @author wisestar
 * @date 2026/9/15
 */
@RestController
@RequestMapping("${api.prefix}/english/student")
@RequiredArgsConstructor
public class EnglishStudentApi {

	private final EnglishStudentService englishStudentService;

	private final EnglishPracticeRecordService englishPracticeRecordService;

	private final EnglishScenarioPackService scenarioPackService;

	private final EnglishSentencePackService sentencePackService;

	private final EnglishReadingService readingService;

	private final EnglishClozeService clozeService;

	private final EnglishReadAloudService readAloudService;

	private final EnglishUnitPaperService unitPaperService;

	private final EnglishTtsService ttsService;

	private final EnglishLearningRuleService englishLearningRuleService;

	/**
	 * 单元列表 + 学习进度。
	 */
	@GetMapping("/units")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishUnitProgressView> units(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term) {
		return englishStudentService.unitProgress(SecurityContextUtils.getUserId(), version, grade, term);
	}

	/**
	 * 单元小节三阶进度（单词记忆 / 练习 / 运用）。
	 */
	@GetMapping("/unit-progress")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishSectionProgressView> unitProgressSections(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam String unit) {
		return englishLearningRuleService.sectionProgress(SecurityContextUtils.getUserId(), version, grade, term,
				unit);
	}

	/**
	 * 上报一次知识点作答，更新三态与薄弱攻克计数。
	 */
	@PostMapping("/learn-state")
	@PreAuthorize("isAuthenticated()")
	public void learnState(@RequestBody EnglishLearnStateRequest request) {
		englishLearningRuleService.recordAnswer(SecurityContextUtils.getUserId(), request.getModule(),
				request.getKnowledgeId(), request.getAngle(), Boolean.TRUE.equals(request.getCorrect()),
				request.getStage(), !Boolean.FALSE.equals(request.getFirstAttempt()));
	}

	/**
	 * 单元复习候选（按知识点给出可用考察角度）。
	 *
	 * <p>{@code unit} 为空时覆盖本册全部单元，供复习页「单元复习」Tab 展示全册待复习池；
	 * 指定单元时严格限定在该单元内，不携带其他单元知识点。</p>
	 */
	@GetMapping("/review/candidates")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishReviewCandidateView> reviewCandidates(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit,
			@RequestParam(required = false) String module) {
		return englishLearningRuleService.reviewCandidates(SecurityContextUtils.getUserId(), version, grade, term,
				unit, module);
	}

	/**
	 * 单元通关判定（单词按小节、句式与语法按单元）。
	 */
	@GetMapping("/unit-pass")
	@PreAuthorize("isAuthenticated()")
	public EnglishUnitProgressView unitPass(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam String unit) {
		return englishLearningRuleService.unitPass(SecurityContextUtils.getUserId(), version, grade, term, unit);
	}

	/**
	 * 单元句子列表（含熟练度）。
	 */
	@GetMapping("/sentences")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishSentenceView> sentences(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return englishStudentService.sentences(SecurityContextUtils.getUserId(), version, grade, term, unit);
	}

	/**
	 * 单元重点语法列表（含掌握度，学员端）。
	 */
	@GetMapping("/grammars")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishGrammarView> grammars(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return englishStudentService.grammars(SecurityContextUtils.getUserId(), version, grade, term, unit);
	}

	/**
	 * 记录语法作答（{grammarId, correct}）。
	 */
	@PostMapping("/grammar/record")
	@PreAuthorize("isAuthenticated()")
	public void recordGrammar(@RequestBody Map<String, Object> request) {
		String userId = SecurityContextUtils.getUserId();
		String grammarId = String.valueOf(request.get("grammarId"));
		boolean correct = Boolean.parseBoolean(String.valueOf(request.get("correct")));
		Object angleValue = request.get("angle");
		Object stageValue = request.get("stage");
		englishStudentService.recordGrammar(userId, grammarId, correct,
				angleValue == null ? null : String.valueOf(angleValue),
				stageValue == null ? null : String.valueOf(stageValue));
	}

	/**
	 * 待学习/复习句子。
	 */
	@GetMapping("/sentence/study")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishSentenceView> studySentences(@RequestParam(defaultValue = "10") Integer limit) {
		return englishStudentService.studySentences(SecurityContextUtils.getUserId(), limit);
	}

	/**
	 * 记录句子作答（{sentenceId, correct}）。
	 */
	@PostMapping("/sentence/record")
	@PreAuthorize("isAuthenticated()")
	public void recordSentence(@RequestBody Map<String, Object> request) {
		String userId = SecurityContextUtils.getUserId();
		String sentenceId = String.valueOf(request.get("sentenceId"));
		boolean correct = Boolean.parseBoolean(String.valueOf(request.get("correct")));
		Object angleValue = request.get("angle");
		Object stageValue = request.get("stage");
		englishStudentService.recordSentence(userId, sentenceId, correct,
				angleValue == null ? null : String.valueOf(angleValue),
				stageValue == null ? null : String.valueOf(stageValue));
	}

	/**
	 * 智能复习会话（单词 + 句子混合队列）。
	 */
	@GetMapping("/review")
	@PreAuthorize("isAuthenticated()")
	public List<ReviewSessionView> review(@RequestParam(defaultValue = "20") Integer limit) {
		return englishStudentService.reviewSession(SecurityContextUtils.getUserId(), limit);
	}

	/**
	 * 单词复习队列：跨单元取该年级已到复习时间的单词，按下次复习时间升序；
	 * 没有到期单词时返回空列表，单次最多 20 词。
	 */
	@GetMapping("/review/words")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishWordView> reviewWords(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) Integer limit) {
		return englishStudentService.wordReviewSession(SecurityContextUtils.getUserId(), version, grade, limit);
	}

	/**
	 * 单词复习概览：应复习词数、按熟练度分布（陌生 / 一般 / 熟练）、涉及单元，供复习页卡片展示。
	 */
	@GetMapping("/review/word-summary")
	@PreAuthorize("isAuthenticated()")
	public EnglishWordReviewSummaryView wordReviewSummary(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade) {
		return englishStudentService.wordReviewSummary(SecurityContextUtils.getUserId(), version, grade);
	}

	/**
	 * 情景对话练习：读取该单元已固化的情景内容（按组合并展示，不触发实时 AI）。
	 */
	@GetMapping("/scenarios")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishScenarioView> scenarios(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit,
			@RequestParam(required = false) String section) {
		return scenarioPackService.getWordScenarios(version, grade, term, unit, section);
	}

	/**
	 * 重点句式情景练习：读取该单元已固化的情景内容（按组合并展示，不触发实时 AI）。
	 */
	@GetMapping("/pattern-scenarios")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishPatternScenarioView> patternScenarios(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return scenarioPackService.getPatternScenarios(version, grade, term, unit);
	}

	/**
	 * 单元阅读理解：读取已固化的多篇文章；无内容时生成 1 篇并缓存。
	 */
	@GetMapping("/reading")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishReadingView> reading(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return readingService.getReadings(version, grade, term, unit);
	}

	/**
	 * 单元完形填空：读取已固化的多篇完形；无内容时生成 2 篇并缓存。
	 */
	@GetMapping("/cloze")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishClozeView> cloze(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return clozeService.getClozes(version, grade, term, unit);
	}

	/**
	 * 单元课文跟读：读取课本篇章与逐句中英文。
	 */
	@GetMapping("/read-aloud")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishReadAloudView> readAloud(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit) {
		return readAloudService.getPassages(version, grade, term, unit);
	}

	/**
	 * 英文短句朗读音频（服务端合成）。
	 *
	 * <p>学员设备没有英文语音包时浏览器语音合成会静默失败，这里返回服务端合成的 mp3/wav，
	 * 前端优先播放；合成引擎未启用时返回 503，前端退回浏览器语音合成。</p>
	 */
	@GetMapping("/tts")
	@PreAuthorize("isAuthenticated()")
	public ResponseEntity<Resource> tts(@RequestParam String text,
			@RequestParam(required = false) String speed) {
		byte[] audio = ttsService.synthesize(text, speed);
		if (audio == null || audio.length == 0) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
		}
		// 返回 Resource 而非 byte[]：统一响应包装器会跳过 Resource，音频才能按原始字节输出
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(ttsService.contentType()))
				.header(HttpHeaders.CACHE_CONTROL, "public, max-age=604800")
				.contentLength(audio.length)
				.body(new ByteArrayResource(audio));
	}

	/**
	 * 单元句子练习：读取该单元已固化的多题型练习（连词成句/词汇填空/句子默写/句子选择，不触发实时 AI）。
	 *
	 * @param stage learn=句子学习（课本句式复习），practice=句子练习（默认）
	 */
	@GetMapping("/sentence-exercises")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishSentenceExercise> sentenceExercises(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term,
			@RequestParam(required = false) String unit,
			@RequestParam(required = false, defaultValue = "practice") String stage) {
		return sentencePackService.getExercises(version, grade, term, unit, stage);
	}

	/**
	 * 英语复习错题：聚合学员在英语学科检测记录里做错的题目（隐藏答案解析）。
	 */
	@GetMapping("/wrong-questions")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishWrongQuestionView> wrongQuestions(@RequestParam(required = false) Integer limit,
			@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term) {
		return englishStudentService.wrongQuestions(SecurityContextUtils.getUserId(), limit, version, grade, term);
	}

	/**
	 * 取单道英语错题的重做用题目（含标准答案，仅本人错题可读）。
	 */
	@GetMapping("/wrong-question")
	@PreAuthorize("isAuthenticated()")
	public StudentQuestionView wrongQuestion(@RequestParam String questionId) {
		return englishStudentService.wrongQuestion(SecurityContextUtils.getUserId(), questionId);
	}

	/**
	 * 英语错题重做：答对即消灭（幂等落库），之后不再出现在复习错题中。
	 */
	@PostMapping("/wrong/redo")
	@PreAuthorize("isAuthenticated()")
	public StudentWrongRedoView wrongRedo(@RequestBody StudentWrongRedoRequest request) {
		return englishStudentService.redoWrong(SecurityContextUtils.getUserId(), request);
	}

	/**
	 * 记录情景练习结果（{version, grade, term, unit, module, correct, total}）。
	 *
	 * <p>用于单词情景对话与重点句式情景：整组提交后按正确率纳入「单元·模块」掌握度。</p>
	 */
	@PostMapping("/scenario/record")
	@PreAuthorize("isAuthenticated()")
	public void recordScenario(@RequestBody Map<String, Object> request) {
		String userId = SecurityContextUtils.getUserId();
		englishStudentService.recordScenarioPractice(userId,
				stringValue(request.get("version")), stringValue(request.get("grade")),
				stringValue(request.get("term")), stringValue(request.get("unit")),
				stringValue(request.get("module")), parseInt(request.get("correct")),
				parseInt(request.get("total")));
	}

	/**
	 * 英语单元练习组卷（内容包阶梯卷，按知识点 D1→D3 递进取题）。
	 */
	@PostMapping("/unit-paper")
	@PreAuthorize("isAuthenticated()")
	public List<StudentQuestionView> unitPaper(@RequestBody EnglishUnitPaperRequest request) {
		return unitPaperService.generate(request);
	}

	/**
	 * 初中英语单元测评整卷（五类题型各 2 道大题，按大题区块返回）。
	 */
	@PostMapping("/unit-paper/paper")
	@PreAuthorize("isAuthenticated()")
	public EnglishUnitPaperView unitPaperView(@RequestBody EnglishUnitPaperRequest request) {
		return unitPaperService.generatePaper(request);
	}

	/**
	 * 英语单元练习交卷：按内容键回读题库判分并生成诊断报告。
	 */
	@PostMapping("/unit-paper/submit")
	@PreAuthorize("isAuthenticated()")
	public DetectReportView submitUnitPaper(@RequestBody EnglishUnitPaperSubmitRequest request) {
		return unitPaperService.submit(request);
	}

	/**
	 * 英语练习交卷上报（阅读理解等前端判分页面）：保存得分、保留最高分并把错题写入错题本。
	 */
	@PostMapping("/practice/record")
	@PreAuthorize("isAuthenticated()")
	public EnglishPracticeSummaryView recordPractice(@RequestBody EnglishPracticeRecordRequest request) {
		return englishPracticeRecordService.record(SecurityContextUtils.getUserId(), request);
	}

	/**
	 * 今日学习汇总：当前册别今天学到的单词/句式/语法、练习场次与正确率。
	 */
	@GetMapping("/today")
	@PreAuthorize("isAuthenticated()")
	public EnglishDailySummaryView today(@RequestParam(required = false) String version,
			@RequestParam(required = false) String grade,
			@RequestParam(required = false) String term) {
		return englishPracticeRecordService.todaySummary(SecurityContextUtils.getUserId(), version, grade, term);
	}

	/**
	 * 英语练习成绩概览（最高分 / 上次得分 / 错题数）。
	 */
	@GetMapping("/practice/summary")
	@PreAuthorize("isAuthenticated()")
	public EnglishPracticeSummaryView practiceSummary(@RequestParam String module,
			@RequestParam(required = false) String unit) {
		return englishPracticeRecordService.summary(SecurityContextUtils.getUserId(), module, unit);
	}

	/**
	 * 历史练习记录列表（学习中心卡片「查看过往记录」）。
	 */
	@GetMapping("/practice/history")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishPracticeHistoryView> practiceHistory(@RequestParam String module,
			@RequestParam(required = false) String unit,
			@RequestParam(required = false) Integer limit) {
		return englishPracticeRecordService.history(SecurityContextUtils.getUserId(), module, unit, limit);
	}

	/**
	 * 按记录 ID 读取一次作答的逐题明细（仅限本人记录）。
	 */
	@GetMapping("/practice/detail")
	@PreAuthorize("isAuthenticated()")
	public EnglishPracticeRecordView practiceDetail(@RequestParam String id) {
		return englishPracticeRecordService.detail(SecurityContextUtils.getUserId(), id);
	}

	/**
	 * 上一次练习答题情况（可按 excludeId 排除刚交的这一份）。
	 */
	@GetMapping("/practice/last")
	@PreAuthorize("isAuthenticated()")
	public EnglishPracticeRecordView lastPractice(@RequestParam String module,
			@RequestParam(required = false) String unit,
			@RequestParam(required = false) String excludeId) {
		return englishPracticeRecordService.last(SecurityContextUtils.getUserId(), module, unit, excludeId);
	}

	/**
	 * 英语学习诊断组卷：D1→D3 三档各 8 题（共 24 题），跨单元抽取知识点（家长向诊断卷）。
	 */
	@PostMapping("/diagnose-paper")
	@PreAuthorize("isAuthenticated()")
	public EnglishDiagnosePaperView diagnosePaper(@RequestBody EnglishDiagnoseRequest request) {
		return unitPaperService.diagnosePaper(request);
	}

	/**
	 * 英语学习诊断交卷：生成家长向报告并落诊断记录（含学习趋势）。
	 */
	@PostMapping("/diagnose-submit")
	@PreAuthorize("isAuthenticated()")
	public DetectReportView diagnoseSubmit(@RequestBody EnglishDiagnoseSubmitRequest request) {
		return unitPaperService.diagnoseSubmit(request);
	}

	/**
	 * 英语知识点检测组卷：单词/句式/语法 + 可选完形整篇。
	 */
	@PostMapping("/detect-paper")
	@PreAuthorize("isAuthenticated()")
	public EnglishDetectPaperView detectPaper(@RequestBody EnglishDetectRequest request) {
		return unitPaperService.detectPaper(request);
	}

	/**
	 * 英语知识点检测交卷：生成检测报告（不写练习记录，不影响学习进度）。
	 */
	@PostMapping("/detect-submit")
	@PreAuthorize("isAuthenticated()")
	public DetectReportView detectSubmit(@RequestBody EnglishDetectSubmitRequest request) {
		return unitPaperService.detectSubmit(request);
	}

	/**
	 * 记录学习会话（{type, durationSeconds, correctCount}），返回奖励结算结果。
	 */
	@PostMapping("/session")
	@PreAuthorize("isAuthenticated()")
	public StudentPreviewCompleteView session(@RequestBody Map<String, Object> request) {
		String userId = SecurityContextUtils.getUserId();
		String type = String.valueOf(request.getOrDefault("type", "word"));
		int durationSeconds = parseInt(request.get("durationSeconds"));
		int correctCount = parseInt(request.get("correctCount"));
		return englishStudentService.recordSession(userId, type, durationSeconds, correctCount);
	}

	private int parseInt(Object value) {
		if (value == null) {
			return 0;
		}
		try {
			return (int) Double.parseDouble(String.valueOf(value));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private String stringValue(Object value) {
		if (value == null) {
			return null;
		}
		String text = String.valueOf(value).trim();
		return text.isEmpty() ? null : text;
	}

}
