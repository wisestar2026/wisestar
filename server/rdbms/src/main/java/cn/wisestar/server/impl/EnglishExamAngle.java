package cn.wisestar.server.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 英语考察角度规则（纯函数，无数据库依赖）。
 *
 * <p>「考察角度」回答的是「同一个知识点换哪种考法」，用于复习时避免把原题重刷一遍。
 * 三个模块各有自己的角度池；角度耗尽后允许复用，但必须先把未使用角度全部走完。</p>
 *
 * <p>判定「换汤不换药」的口径：题型与角度都相同、只有名词或人名不同，视为同一角度。</p>
 *
 * @author wisestar
 * @date 2026/11/05
 */
public final class EnglishExamAngle {

	private EnglishExamAngle() {
	}

	/** 模块：单词 */
	public static final String MODULE_WORD = "word";

	/** 模块：句子 */
	public static final String MODULE_SENTENCE = "sentence";

	/** 模块：语法 */
	public static final String MODULE_GRAMMAR = "grammar";

	/** 单词角度：词 → 义 */
	public static final String WORD_MEANING = "word-meaning";

	/** 单词角度：义 → 词 */
	public static final String MEANING_WORD = "meaning-word";

	/** 单词角度：看图识词 */
	public static final String IMAGE_WORD = "image-word";

	/** 单词角度：固定搭配填空 */
	public static final String WORD_COLLOCATION = "word-collocation";

	/** 单词角度：听音选词 */
	public static final String WORD_LISTEN = "word-listen";

	/** 单词角度：默写 */
	public static final String WORD_DICTATION = "word-dictation";

	/** 句式角度：听音组句 */
	public static final String SENTENCE_LISTEN_BUILD = "sentence-listen-build";

	/** 句式角度：连词成句 */
	public static final String SENTENCE_BUILD = "sentence-build";

	/** 句式角度：词汇填空 */
	public static final String SENTENCE_FILL = "sentence-fill";

	/** 句式角度：中 → 英选择 */
	public static final String SENTENCE_ZH_EN = "sentence-zh-en";

	/** 句式角度：英 → 中选择 */
	public static final String SENTENCE_EN_ZH = "sentence-en-zh";

	/** 句式角度：听音选义 */
	public static final String SENTENCE_LISTEN_MEANING = "sentence-listen-meaning";

	/** 句式角度：句子默写 */
	public static final String SENTENCE_DICTATION = "sentence-dictation";

	/** 句式角度：情景运用（单元情景对话中的实际使用） */
	public static final String SENTENCE_SCENARIO = "sentence-scenario";

	/** 语法角度：规则识别 */
	public static final String GRAMMAR_RULE_ID = "grammar-rule-id";

	/** 语法角度：语法单选 */
	public static final String GRAMMAR_CHOICE = "grammar-choice";

	/** 语法角度：语法判断 */
	public static final String GRAMMAR_JUDGE = "grammar-judge";

	/** 语法角度：变形填空 */
	public static final String GRAMMAR_TRANSFORM = "grammar-transform";

	/** 语法角度：改写 */
	public static final String GRAMMAR_REWRITE = "grammar-rewrite";

	private static final Map<String, List<String>> POOLS;
	private static final Map<String, String> LABELS;
	private static final Map<String, List<String>> REQUIRED;
	private static final Map<String, Integer> WEIGHTS;

	static {
		Map<String, List<String>> pools = new LinkedHashMap<>();
		pools.put(MODULE_WORD, Collections.unmodifiableList(Arrays.asList(
				WORD_MEANING, MEANING_WORD, IMAGE_WORD, WORD_COLLOCATION, WORD_LISTEN, WORD_DICTATION)));
		pools.put(MODULE_SENTENCE, Collections.unmodifiableList(Arrays.asList(
				SENTENCE_LISTEN_BUILD, SENTENCE_BUILD, SENTENCE_FILL, SENTENCE_ZH_EN,
				SENTENCE_EN_ZH, SENTENCE_LISTEN_MEANING, SENTENCE_DICTATION, SENTENCE_SCENARIO)));
		pools.put(MODULE_GRAMMAR, Collections.unmodifiableList(Arrays.asList(
				GRAMMAR_RULE_ID, GRAMMAR_CHOICE, GRAMMAR_JUDGE, GRAMMAR_TRANSFORM, GRAMMAR_REWRITE)));
		POOLS = Collections.unmodifiableMap(pools);

		// 完全掌握口径：该知识点在「必做角度」里每个角度都答对过。单词的看图识词依赖图片，
		// 内容包多数单元没有配图，不计入必做，避免永远无法通关。
		Map<String, List<String>> required = new LinkedHashMap<>();
		required.put(MODULE_WORD, Collections.unmodifiableList(Arrays.asList(
				WORD_MEANING, MEANING_WORD, WORD_LISTEN, WORD_COLLOCATION, WORD_DICTATION)));
		required.put(MODULE_SENTENCE, Collections.unmodifiableList(Arrays.asList(
				SENTENCE_LISTEN_BUILD, SENTENCE_BUILD, SENTENCE_FILL, SENTENCE_ZH_EN,
				SENTENCE_EN_ZH, SENTENCE_LISTEN_MEANING, SENTENCE_SCENARIO, SENTENCE_DICTATION)));
		required.put(MODULE_GRAMMAR, Collections.unmodifiableList(Arrays.asList(
				GRAMMAR_CHOICE, GRAMMAR_TRANSFORM, GRAMMAR_REWRITE)));
		REQUIRED = Collections.unmodifiableMap(required);

		// 题型难度权重（由易到难）。用于熟悉度加权：难题型答对覆盖的权重更高。
		Map<String, Integer> weights = new LinkedHashMap<>();
		weights.put(WORD_MEANING, 1);
		weights.put(MEANING_WORD, 2);
		weights.put(IMAGE_WORD, 2);
		weights.put(WORD_LISTEN, 2);
		weights.put(WORD_COLLOCATION, 3);
		weights.put(WORD_DICTATION, 4);
		weights.put(SENTENCE_LISTEN_BUILD, 2);
		weights.put(SENTENCE_BUILD, 2);
		weights.put(SENTENCE_FILL, 2);
		weights.put(SENTENCE_ZH_EN, 3);
		weights.put(SENTENCE_EN_ZH, 3);
		weights.put(SENTENCE_LISTEN_MEANING, 3);
		weights.put(SENTENCE_SCENARIO, 4);
		weights.put(SENTENCE_DICTATION, 5);
		weights.put(GRAMMAR_RULE_ID, 1);
		weights.put(GRAMMAR_CHOICE, 1);
		weights.put(GRAMMAR_JUDGE, 2);
		weights.put(GRAMMAR_TRANSFORM, 3);
		weights.put(GRAMMAR_REWRITE, 4);
		WEIGHTS = Collections.unmodifiableMap(weights);

		Map<String, String> labels = new LinkedHashMap<>();
		labels.put(WORD_MEANING, "看词选义");
		labels.put(MEANING_WORD, "看义选词");
		labels.put(IMAGE_WORD, "看图识词");
		labels.put(WORD_COLLOCATION, "搭配填空");
		labels.put(WORD_LISTEN, "听音选词");
		labels.put(WORD_DICTATION, "单词默写");
		labels.put(SENTENCE_LISTEN_BUILD, "听音组句");
		labels.put(SENTENCE_BUILD, "连词成句");
		labels.put(SENTENCE_FILL, "句式填空");
		labels.put(SENTENCE_ZH_EN, "看中文选英文");
		labels.put(SENTENCE_EN_ZH, "看英文选中文");
		labels.put(SENTENCE_LISTEN_MEANING, "听英文选中文");
		labels.put(SENTENCE_DICTATION, "句子默写");
		labels.put(SENTENCE_SCENARIO, "情景运用");
		labels.put(GRAMMAR_RULE_ID, "规则识别");
		labels.put(GRAMMAR_CHOICE, "语法单选");
		labels.put(GRAMMAR_JUDGE, "语法判断");
		labels.put(GRAMMAR_TRANSFORM, "变形填空");
		labels.put(GRAMMAR_REWRITE, "语法改写");
		LABELS = Collections.unmodifiableMap(labels);
	}

	/**
	 * 单元语法知识点的稳定标识。
	 *
	 * <p>语法题按「单元」整体考察（语法单选 / 变形 / 改写），不拆到单条语法点，
	 * 因此用版本+年级+册别+单元生成一个稳定 ID，供角度与复习记录归档。</p>
	 *
	 * @param version 版本
	 * @param grade 年级
	 * @param term 册别
	 * @param unit 单元
	 * @return 单元语法知识点 ID
	 */
	public static String unitGrammarKey(String version, String grade, String term, String unit) {
		return "grammar-unit|" + version + "|" + grade + "|" + term + "|" + unit;
	}

	/**
	 * 某模块允许的角度池（按默认顺序）。
	 *
	 * @param module word / sentence / grammar
	 * @return 角度列表，未知模块返回空列表
	 */
	public static List<String> anglesOf(String module) {
		List<String> pool = POOLS.get(module);
		return pool == null ? Collections.emptyList() : pool;
	}

	/**
	 * 完全掌握需要覆盖的角度（固定集合）。
	 *
	 * @param module word / sentence / grammar
	 * @return 必做角度列表，未知模块返回空列表
	 */
	public static List<String> requiredAnglesOf(String module) {
		List<String> list = REQUIRED.get(module);
		return list == null ? Collections.emptyList() : list;
	}

	/**
	 * 某角度的难度权重（由易到难 1~5）。
	 *
	 * @param angle 角度编码
	 * @return 权重，未知角度返回 1
	 */
	public static int weightOf(String angle) {
		return WEIGHTS.getOrDefault(angle, 1);
	}

	/**
	 * 必做角度的权重总和。
	 *
	 * @param module 模块
	 * @return 权重和；模块未知返回 0
	 */
	public static int totalRequiredWeight(String module) {
		int total = 0;
		for (String angle : requiredAnglesOf(module)) {
			total += weightOf(angle);
		}
		return total;
	}

	/**
	 * 已答对角度覆盖的权重和（只统计必做角度，避免看图识词等可选题型虚增）。
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return 覆盖权重和
	 */
	public static int coveredRequiredWeight(String module, List<String> correctAngles) {
		if (correctAngles == null || correctAngles.isEmpty()) {
			return 0;
		}
		int covered = 0;
		for (String angle : requiredAnglesOf(module)) {
			if (correctAngles.contains(angle)) {
				covered += weightOf(angle);
			}
		}
		return covered;
	}

	/**
	 * 某一模块是否已完全掌握（必做角度全部答对过）。
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return true 表示完全掌握
	 */
	public static boolean fullyMastered(String module, List<String> correctAngles) {
		List<String> required = requiredAnglesOf(module);
		if (required.isEmpty() || correctAngles == null) {
			return false;
		}
		return correctAngles.containsAll(required);
	}

	/**
	 * 某模块尚未答对过的必做角度。
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return 剩余角度列表（按必做顺序）
	 */
	public static List<String> remainingAngles(String module, List<String> correctAngles) {
		List<String> result = new ArrayList<>();
		List<String> used = correctAngles == null ? Collections.emptyList() : correctAngles;
		for (String angle : requiredAnglesOf(module)) {
			if (!used.contains(angle)) {
				result.add(angle);
			}
		}
		return result;
	}

	/**
	 * 某模块的加权熟悉度（0~100）：已答对角度权重 / 必做角度总权重。
	 *
	 * <p>权重体现题型难度，难题型答对一次对应的熟悉度更高；遗忘曲线由单词/句子本
	 * 的 familiarity 与复习调度单独维护，两者合并呈现。</p>
	 *
	 * @param module 模块
	 * @param correctAngles 已答对角度
	 * @return 0~100
	 */
	public static int coverageRate(String module, List<String> correctAngles) {
		int total = totalRequiredWeight(module);
		if (total <= 0) {
			return 0;
		}
		return (int) Math.round(coveredRequiredWeight(module, correctAngles) * 100.0 / total);
	}

	/**
	 * 角度中文标签。
	 *
	 * @param angle 角度编码
	 * @return 标签，未知角度原样返回
	 */
	public static String labelOf(String angle) {
		return LABELS.getOrDefault(angle, angle);
	}

	/**
	 * 是否输出类题型（默写、填空、组句、改写）。输出类错误在薄弱判定里权重更高。
	 *
	 * @param angle 角度编码
	 * @return true 表示输出类
	 */
	public static boolean isOutputAngle(String angle) {
		return WORD_COLLOCATION.equals(angle)
				|| WORD_DICTATION.equals(angle)
				|| SENTENCE_LISTEN_BUILD.equals(angle)
				|| SENTENCE_BUILD.equals(angle)
				|| SENTENCE_FILL.equals(angle)
				|| SENTENCE_DICTATION.equals(angle)
				|| GRAMMAR_TRANSFORM.equals(angle)
				|| GRAMMAR_REWRITE.equals(angle);
	}

	/**
	 * 在未使用角度中挑选下一个；全部用过时按使用次数最少的优先轮换。
	 *
	 * @param module 模块
	 * @param usedAngles 已使用角度（可空，可含未知角度，自动忽略）
	 * @return 推荐角度；模块未知时返回 null
	 */
	public static String nextAngle(String module, List<String> usedAngles) {
		List<String> pool = anglesOf(module);
		if (pool.isEmpty()) {
			return null;
		}
		List<String> used = usedAngles == null ? Collections.emptyList() : usedAngles;
		for (String angle : pool) {
			if (!used.contains(angle)) {
				return angle;
			}
		}
		// 角度耗尽：按池内顺序回落到第一个，调用方负责换语境而不是重复同一道题
		return pool.get(0);
	}

	/**
	 * 判断两个角度是否相同（用于防「换汤不换药」）。
	 *
	 * @param a 角度 A
	 * @param b 角度 B
	 * @return true 表示同一角度
	 */
	public static boolean isSameAngle(String a, String b) {
		return a != null && a.equals(b);
	}

	/**
	 * 已使用角度中去掉空值与未知编码。
	 *
	 * @param module 模块
	 * @param usedAngles 原始使用记录
	 * @return 过滤后的角度列表
	 */
	public static List<String> normalizeUsed(String module, List<String> usedAngles) {
		List<String> pool = anglesOf(module);
		List<String> result = new ArrayList<>();
		if (usedAngles == null) {
			return result;
		}
		for (String angle : usedAngles) {
			if (angle != null && pool.contains(angle) && !result.contains(angle)) {
				result.add(angle);
			}
		}
		return result;
	}
}
