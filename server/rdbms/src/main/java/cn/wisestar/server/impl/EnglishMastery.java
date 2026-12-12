package cn.wisestar.server.impl;

import cn.wisestar.server.domain.model.EnglishSentenceBook;
import cn.wisestar.server.domain.model.EnglishWordBook;

import java.util.List;

/**
 * 英语单词 / 句子掌握度派生规则。
 *
 * <p>掌握度不落库，读取时由知识点本的三类证据计算：</p>
 * <ul>
 *   <li>曝光：familiarity >= 1（学习环节点过「认识」）</li>
 *   <li>练习：练习/巩固的答题正确率（单词取首答，重做与学习环节点击不计入）</li>
 *   <li>运用：场景对话命中该知识点（当前版本未归因，见开发维护日志）</li>
 * </ul>
 *
 * <p>单词与句子采用同一套「双证据」口径：记忆稳定度（familiarity）与正确率同时达标。</p>
 *
 * <p>状态：0 未掌握（无任何记录）、1 待巩固、2 熟悉、3 掌握。</p>
 *
 * @author wisestar
 * @date 2026/10/23
 */
public final class EnglishMastery {

	/** 未掌握：单词本无记录 */
	public static final int LEVEL_NONE = 0;

	/** 待巩固：有练习记录但未达熟悉门槛 */
	public static final int LEVEL_WEAK = 1;

	/** 熟悉：首答正确率 >= 60% 且熟练度 >= 2 */
	public static final int LEVEL_FAMILIAR = 2;

	/** 掌握：首答正确率 >= 80% 且熟练度 >= 3 */
	public static final int LEVEL_MASTERED = 3;

	/** 熟悉门槛：首答正确率（百分比） */
	public static final int FAMILIAR_RATE = 60;

	/** 掌握门槛：首答正确率（百分比） */
	public static final int MASTERED_RATE = 80;

	/** 单词通关门槛：掌握词占单元词数比例（百分比） */
	public static final int UNIT_PASS_RATE = 80;

	/** 单词通关门槛：待巩固词占单元词数比例（百分比，上限） */
	public static final int UNIT_WEAK_RATE = 10;

	/** 单词记忆通关：小节内答题正确率（百分比） */
	public static final int WORD_MEMORY_PASS_RATE = 85;

	/** 单词记忆通关：小节内标记为「熟练」的占比（百分比） */
	public static final int WORD_MEMORY_FAMILIAR_RATE = 70;

	/** 单词练习通关：三个子题型各自正确率（百分比） */
	public static final int WORD_PRACTICE_PASS_RATE = 80;

	/** 单词运用通关：三个子功能正确率（百分比） */
	public static final int WORD_USE_PASS_RATE = 75;

	/** 掌握状态：熟练 */
	public static final String STATE_FAMILIAR = "familiar";

	/** 掌握状态：一般 */
	public static final String STATE_ORDINARY = "ordinary";

	/** 掌握状态：陌生 */
	public static final String STATE_UNFAMILIAR = "unfamiliar";

	/** 三态分界：一般及以上要求的最低正确率（百分比） */
	public static final int STATE_ORDINARY_RATE = 60;

	/** 三态分界：熟练要求的最低正确率（百分比） */
	public static final int STATE_FAMILIAR_RATE = 85;

	private EnglishMastery() {
	}

	/**
	 * 计算单词掌握度等级。
	 *
	 * @param book 单词本记录，可为空
	 * @return 0 未掌握 / 1 待巩固 / 2 熟悉 / 3 掌握
	 */
	public static int level(EnglishWordBook book) {
		if (book == null) {
			return LEVEL_NONE;
		}
		int familiarity = intValue(book.getFamiliarity());
		int quizTotal = intValue(book.getQuizTotal());
		if (quizTotal <= 0) {
			// 兼容上线前的历史数据：只有学习/复习点击、没有首答统计时，视为待巩固
			boolean touched = familiarity > 0
					|| intValue(book.getCorrectCount()) + intValue(book.getWrongCount()) > 0;
			return touched ? LEVEL_WEAK : LEVEL_NONE;
		}
		int rate = firstCorrectRate(book);
		if (rate >= MASTERED_RATE && familiarity >= 3) {
			return LEVEL_MASTERED;
		}
		if (rate >= FAMILIAR_RATE && familiarity >= 2) {
			return LEVEL_FAMILIAR;
		}
		return LEVEL_WEAK;
	}

	/**
	 * 计算句子掌握度等级，与单词同一套「双证据」口径。
	 *
	 * <p>句子本没有首答统计，正确率取累计答对 /（答对 + 答错）。</p>
	 *
	 * @param book 句子本记录，可为空
	 * @return 0 未掌握 / 1 待巩固 / 2 熟悉 / 3 掌握
	 */
	public static int sentenceLevel(EnglishSentenceBook book) {
		if (book == null) {
			return LEVEL_NONE;
		}
		int familiarity = intValue(book.getFamiliarity());
		int total = intValue(book.getCorrectCount()) + intValue(book.getWrongCount());
		if (total <= 0) {
			return familiarity > 0 ? LEVEL_WEAK : LEVEL_NONE;
		}
		int rate = answerRate(book);
		if (rate >= MASTERED_RATE && familiarity >= 3) {
			return LEVEL_MASTERED;
		}
		if (rate >= FAMILIAR_RATE && familiarity >= 2) {
			return LEVEL_FAMILIAR;
		}
		return LEVEL_WEAK;
	}

	/**
	 * 掌握度中文标签。
	 *
	 * @param level 掌握度等级
	 * @return 标签
	 */
	public static String label(int level) {
		switch (level) {
			case LEVEL_MASTERED: return "掌握";
			case LEVEL_FAMILIAR: return "熟悉";
			case LEVEL_WEAK: return "待巩固";
			default: return "未掌握";
		}
	}

	/**
	 * 掌握状态中文标签。
	 *
	 * @param state familiar / ordinary / unfamiliar
	 * @return 熟练 / 一般 / 陌生
	 */
	public static String stateLabel(String state) {
		if (STATE_FAMILIAR.equals(state)) {
			return "熟练";
		}
		if (STATE_ORDINARY.equals(state)) {
			return "一般";
		}
		return "陌生";
	}

	/**
	 * 练习首答正确率（百分比，无首答记录返回 0）。
	 *
	 * @param book 单词本记录
	 * @return 0~100
	 */
	public static int firstCorrectRate(EnglishWordBook book) {
		if (book == null) {
			return 0;
		}
		int total = intValue(book.getQuizTotal());
		if (total <= 0) {
			return 0;
		}
		int correct = Math.min(intValue(book.getQuizFirstCorrect()), total);
		return (int) Math.round(correct * 100.0 / total);
	}

	/**
	 * 句子累计答题正确率（百分比，无答题记录返回 0）。
	 *
	 * <p>句子本没有首答字段，这里取累计答对 /（答对 + 答错）。</p>
	 *
	 * @param book 句子本记录
	 * @return 0~100
	 */
	public static int answerRate(EnglishSentenceBook book) {
		if (book == null) {
			return 0;
		}
		int total = intValue(book.getCorrectCount()) + intValue(book.getWrongCount());
		if (total <= 0) {
			return 0;
		}
		return (int) Math.round(intValue(book.getCorrectCount()) * 100.0 / total);
	}

	/**
	 * 是否完全掌握：该知识点必做角度全部答对过。
	 *
	 * @param module word / sentence / grammar
	 * @param correctAngles 已答对角度
	 * @return true 表示完全掌握
	 */
	public static boolean fullyMastered(String module, List<String> correctAngles) {
		return EnglishExamAngle.fullyMastered(module, correctAngles);
	}

	/**
	 * 按题型难度加权的熟悉度（0~100）。
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return 0~100
	 */
	public static int coverageRate(String module, List<String> correctAngles) {
		return EnglishExamAngle.coverageRate(module, correctAngles);
	}

	/**
	 * 尚未答对过的必做角度。
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return 剩余角度列表
	 */
	public static List<String> remainingAngles(String module, List<String> correctAngles) {
		return EnglishExamAngle.remainingAngles(module, correctAngles);
	}

	/**
	 * 空值安全取整。
	 *
	 * @param value 可空值
	 * @return 非空整数
	 */
	public static int intValue(Integer value) {
		return value == null ? 0 : value;
	}
}
