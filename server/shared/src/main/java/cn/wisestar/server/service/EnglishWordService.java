package cn.wisestar.server.service;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.domain.dto.english.EnglishWordQuery;
import cn.wisestar.server.domain.dto.english.EnglishWordView;

/**
 * 英语单词学习服务。
 *
 * @author wisestar
 * @date 2026/8/30
 */
public interface EnglishWordService {

	/**
	 * 单词列表（按版本/年级/单元筛选）。
	 *
	 * @param query 查询条件
	 * @return 分页单词列表
	 */
	PaginationResponse<EnglishWordView> listWords(EnglishWordQuery query);

	/**
	 * 单词本（按版本/年级/册别/单元/拼写筛选，并带当前学员熟练度）。
	 *
	 * @param userId 用户 ID
	 * @param query 查询条件（含分页）
	 * @return 分页单词本
	 */
	PaginationResponse<EnglishWordView> wordBook(String userId, EnglishWordQuery query);

	/**
	 * 获取待学习/复习单词。
	 *
	 * @param userId 用户 ID
	 * @param limit 数量限制
	 * @return 待学习/复习单词列表
	 */
	java.util.List<EnglishWordView> getStudyWords(String userId, int limit);

	/**
	 * 获取进入学习前需强制巩固的单词（最近答错 + 复习到期，排除已熟悉）。
	 *
	 * @param userId 用户 ID
	 * @param limit 数量上限
	 * @param version 教材版本（无已学词时按当前单元补足，可为空）
	 * @param grade 年级（同上，可为空）
	 * @param term 册别（同上，可为空）
	 * @param unit 单元（同上，可为空）
	 * @return 待巩固单词列表
	 */
	java.util.List<EnglishWordView> getDrillWords(String userId, int limit, String version, String grade,
			String term, String unit);

	/**
	 * 是否已完成当天的强制巩固（按账号 + 自然日，跨设备生效）。
	 *
	 * @param userId 用户 ID
	 * @return true 表示当天已巩固过，今日不再弹出
	 */
	boolean hasDrillCompletedToday(String userId);

	/**
	 * 记录学习结果（熟练度 + 下次复习时间）。
	 *
	 * @param userId 用户 ID
	 * @param wordId 单词 ID
	 * @param correct 是否正确
	 */
	default void recordLearning(String userId, String wordId, boolean correct) {
		recordLearning(userId, wordId, correct, "learn", false);
	}

	/**
	 * 记录学习/练习结果，并统计练习首答（掌握度派生依据）。
	 *
	 * @param userId 用户 ID
	 * @param wordId 单词 ID
	 * @param correct 是否正确
	 * @param source 来源：learn 学习 / practice 练习 / drill 巩固 / use 运用 / scenario 情景
	 * @param firstAttempt 是否该词本轮练习的首次作答（重做不计入首答）
	 */
	void recordLearning(String userId, String wordId, boolean correct, String source, boolean firstAttempt);

	/**
	 * 记录学习/练习结果，并带上考察角度，供三阶进度与薄弱点判定使用。
	 *
	 * @param userId 用户 ID
	 * @param wordId 单词 ID
	 * @param correct 是否正确
	 * @param source 来源：learn / practice / drill / use / scenario
	 * @param firstAttempt 是否首次作答
	 * @param angle 考察角度，可为空（空时按来源推断）
	 */
	default void recordLearning(String userId, String wordId, boolean correct, String source, boolean firstAttempt,
			String angle) {
		recordLearning(userId, wordId, correct, source, firstAttempt);
	}

}
