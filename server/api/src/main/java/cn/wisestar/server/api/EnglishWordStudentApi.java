package cn.wisestar.server.api;

import cn.wisestar.server.core.uitls.SecurityContextUtils;
import cn.wisestar.server.domain.dto.english.EnglishWordQuery;
import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.domain.dto.english.EnglishWordView;
import cn.wisestar.server.service.EnglishWordService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 英语单词学习接口（学生端）。
 *
 * @author wisestar
 * @date 2026/8/30
 */
@RestController
@RequestMapping("${api.prefix}/english/word")
@RequiredArgsConstructor
public class EnglishWordStudentApi {

	private final EnglishWordService englishWordService;

	/**
	 * 学生端：获取待学习/复习单词列表。
	 *
	 * @param limit 数量限制
	 * @return 单词列表
	 */
	@GetMapping("/study")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishWordView> studyWords(@RequestParam(defaultValue = "10") Integer limit) {
		String userId = SecurityContextUtils.getUserId();
		return englishWordService.getStudyWords(userId, limit);
	}

	/**
	 * 学生端：进入学习前强制巩固的单词（最近答错 + 复习到期，排除已熟悉）。
	 *
	 * @param limit 数量上限
	 * @param version 教材版本（无已学词时按当前单元补足）
	 * @param grade 年级（无已学词时按当前单元补足）
	 * @param term 册别（无已学词时按当前单元补足）
	 * @param unit 单元（无已学词时按当前单元补足）
	 * @return 待巩固单词列表
	 */
	@GetMapping("/drill")
	@PreAuthorize("isAuthenticated()")
	public List<EnglishWordView> drillWords(@RequestParam(defaultValue = "10") Integer limit,
			@RequestParam(required = false) String version, @RequestParam(required = false) String grade,
			@RequestParam(required = false) String term, @RequestParam(required = false) String unit) {
		String userId = SecurityContextUtils.getUserId();
		return englishWordService.getDrillWords(userId, limit, version, grade, term, unit);
	}

	/**
	 * 学生端：当天是否已完成强制巩固。
	 *
	 * <p>按账号 + 自然日判定，跨设备生效；完成后当天的强制巩固弹窗不再出现。</p>
	 *
	 * @return true 表示当天已巩固过
	 */
	@GetMapping("/drill/completed")
	@PreAuthorize("isAuthenticated()")
	public boolean drillCompletedToday() {
		String userId = SecurityContextUtils.getUserId();
		return englishWordService.hasDrillCompletedToday(userId);
	}

	/**
	 * 学生端：记录学习结果（熟练度 + 下次复习时间 + 练习首答统计）。
	 *
	 * @param request {wordId, correct, source, firstAttempt}
	 */
	@PostMapping("/record")
	@PreAuthorize("isAuthenticated()")
	public void recordLearning(@RequestBody java.util.Map<String, Object> request) {
		String userId = SecurityContextUtils.getUserId();
		String wordId = String.valueOf(request.get("wordId"));
		Boolean correct = Boolean.valueOf(String.valueOf(request.get("correct")));
		Object sourceValue = request.get("source");
		String source = sourceValue == null ? "learn" : String.valueOf(sourceValue);
		Object firstValue = request.get("firstAttempt");
		boolean firstAttempt = firstValue != null && Boolean.parseBoolean(String.valueOf(firstValue));
		Object angleValue = request.get("angle");
		englishWordService.recordLearning(userId, wordId, correct, source, firstAttempt,
				angleValue == null ? null : String.valueOf(angleValue));
	}

	/**
	 * 学生端：按条件筛选单词本。
	 *
	 * @param version 版本
	 * @param grade 年级
	 * @param unit 单元
	 * @param query 查询条件（版本/年级/册别/单元 + 分页）
	 * @return 分页单词本
	 */
	@GetMapping("/word-book")
	@PreAuthorize("isAuthenticated()")
	public PaginationResponse<EnglishWordView> getWordBook(EnglishWordQuery query) {
		String userId = SecurityContextUtils.getUserId();
		return englishWordService.wordBook(userId, query);
	}

}
