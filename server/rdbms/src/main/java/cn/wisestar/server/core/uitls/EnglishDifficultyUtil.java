package cn.wisestar.server.core.uitls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 英语题目难度评分器（K12 黄冈考情口径，D1~D5）。
 *
 * <p>难度以「同年级相对难度」为基准，与知识点重要性分离。题目先按四个维度分别定级
 * （1~5，5 最难），再按题型权重加权得到最终 D 档：</p>
 * <ul>
 *   <li><b>词汇难度</b>：以长词/超长词占比近似课标词外词汇负担，小学阈值更敏感；</li>
 *   <li><b>语法/知识点复杂度</b>：从句、被动、情态、时态、比较、转折等结构点计数；</li>
 *   <li><b>句式与文本复杂度</b>：单句平均词数按年级分档（≤10/15/20/30），多句再上浮；</li>
 *   <li><b>设题与干扰迷惑性</b>：选项数量、形近/近义干扰、多空与主动产出负担。</li>
 * </ul>
 *
 * <p>题型权重（对应标准）：单选=语法40%+设题30%+词汇20%+句式10%；填空=语法变形40%+
 * 词汇30%+句式20%+设题10%；完形=上下文逻辑35%+词汇35%+语法20%+句式10%；阅读=题型属性35%+
 * 词汇30%+句式25%+设题10%；判断=原文直白度50%+陷阱30%+词汇20%。</p>
 *
 * <p>对外仍按三档输出：D1 简单、D2~D3 中等、D4~D5 困难。句子内容包的 1~3 与人机界面的
 * easy/medium/hard 均由该档位换算。学段边界上，小学遇到定语从句/虚拟语气等初中语法点时
 * 统一降级到 D4 以内。</p>
 *
 * @author wisestar
 * @date 2026/10/21
 */
public final class EnglishDifficultyUtil {

	private EnglishDifficultyUtil() {
	}

	/**
	 * 作答方式，决定基础负担与题型映射。
	 */
	public enum Demand {

		/** 识别类：选择、判断，只需认出正确答案 */
		RECOGNITION(8),

		/** 有提示的产出类：看中文或词库补全、挖空回填 */
		CUED(26),

		/** 应用类：语法变形、人称改写等需要主动生成词形 */
		APPLICATION(28),

		/** 完整产出类：连词成句、默写、整句作答 */
		FULL(36);

		private final int baseScore;

		Demand(int baseScore) {
			this.baseScore = baseScore;
		}

		public int getBaseScore() {
			return this.baseScore;
		}
	}

	/**
	 * 题型权重（黄冈考情版）。各维度顺序与构造函数一致：
	 * 词汇、语法、句式、设题。
	 */
	public enum QuestionType {

		/** 单项选择：语法 40% + 设题 30% + 词汇 20% + 句式 10% */
		SINGLE_CHOICE(0.20, 0.40, 0.10, 0.30),

		/** 词汇/语法填空：语法变形 40% + 词汇 30% + 句式 20% + 设题 10% */
		FILL_BLANK(0.30, 0.40, 0.20, 0.10),

		/** 完形填空：上下文逻辑 35% + 词汇 35% + 语法 20% + 句式 10% */
		CLOZE(0.35, 0.20, 0.10, 0.35),

		/** 阅读理解：题型属性 35% + 词汇 30% + 句式 25% + 设题 10% */
		READING(0.30, 0.00, 0.25, 0.45),

		/** 判断题：原文直白度 50%（以句式复杂度反算）+ 陷阱 30% + 词汇 20% */
		JUDGE(0.20, 0.00, 0.50, 0.30);

		private final double vocabWeight;

		private final double grammarWeight;

		private final double syntaxWeight;

		private final double trapWeight;

		QuestionType(double vocabWeight, double grammarWeight, double syntaxWeight, double trapWeight) {
			this.vocabWeight = vocabWeight;
			this.grammarWeight = grammarWeight;
			this.syntaxWeight = syntaxWeight;
			this.trapWeight = trapWeight;
		}

		double weigh(int vocabRank, int grammarRank, int syntaxRank, int trapRank) {
			return vocabWeight * vocabRank + grammarWeight * grammarRank + syntaxWeight * syntaxRank
					+ trapWeight * trapRank;
		}
	}

	/**
	 * 评分结果。
	 */
	public static final class Result {

		private final int score;

		private final int rank;

		private final int level;

		private Result(int rank) {
			this.rank = clampRank(rank);
			// 保留 0~100 的连续分值口径，便于日志与调试；档位由 rank 决定。
			this.score = this.rank * 20;
			this.level = levelOf(this.rank);
		}

		public int getScore() {
			return this.score;
		}

		/** 细分档位 1~5 */
		public int getRank() {
			return this.rank;
		}

		/** 三档位 1~3：1 简单、2 中等、3 困难 */
		public int getLevel() {
			return this.level;
		}

		/** D1~D5 细分档位（五档题目难度） */
		public String getDLevel() {
			return "D" + this.rank;
		}

		/** easy / medium / hard */
		public String getLabel() {
			return this.level >= 3 ? "hard" : this.level == 2 ? "medium" : "easy";
		}

		/**
		 * 本题是否超出该年级允许的难度上限。
		 *
		 * @param grade 年级，如 三年级
		 * @param module 模块：word / sentence / grammar
		 * @return true 表示超限，应丢弃重生成
		 */
		public boolean exceedsGradeLimit(String grade, String module) {
			return this.level > maxLevelOf(grade, module);
		}
	}

	private static final Pattern WORD = Pattern.compile("[A-Za-z0-9]+(?:[.'’-][A-Za-z0-9]+)*");

	private static final Pattern SUBORDINATE = Pattern.compile(
			"\\b(because|although|though|if|when|while|before|after|until|since|who|which|whose|where|unless|whether)\\b");

	private static final Pattern CONTRAST = Pattern.compile("\\b(but|however|so|therefore|instead|otherwise)\\b");

	private static final Pattern ADVANCED_MODAL = Pattern.compile(
			"\\b(will|would|shall|should|must|may|might)\\b|\\bhave to\\b|\\bhas to\\b|\\bhad to\\b");

	private static final Pattern PASSIVE = Pattern.compile("\\b(is|are|was|were|be|been|being)\\s+[a-z]{3,}(ed|en)\\b");

	private static final Pattern COMPARISON = Pattern.compile("\\b(more|most)\\b|\\b[a-z]{3,}(er|est)\\s+than\\b");

	private static final Pattern TENSE = Pattern.compile(
			"\\b(was|were|went|bought|saw|had|did|made|took|gave|came|ate|drank|wrote|rode|flew|swam|ran|sang|taught|thought|caught)\\b");

	private static final Pattern PRESENT_PERFECT = Pattern.compile(
			"\\b(have|has)\\s+(been|gone|[a-z]+ed|known|seen|done|made|taken|given|written|spoken|eaten|broken|chosen|driven|fallen|felt|found|got|heard|held|kept|left|lost|met|paid|read|risen|run|said|sold|sent|shown|sung|sat|slept|spent|stood|swum|told|thought|understood|won|worn)\\b");

	private static final Pattern CONTINUOUS = Pattern.compile("\\b(am|is|are|was|were)\\s+[a-z]+ing\\b");

	private static final Pattern FUTURE = Pattern.compile(
			"\\b(will|shall)\\s+[a-z]+\\b|\\b(am|is|are|was|were|be)\\s+going\\s+to\\b");

	private static final Pattern GERUND = Pattern.compile(
			"\\b(enjoy|finish|mind|practice|practise|suggest|avoid|keep|consider|imagine|admit|deny|miss|spend|worth)\\s+[a-z]+ing\\b");

	/** 小学学段不得出现的初中语法点：定语从句关系词或虚拟语气。 */
	private static final Pattern JUNIOR_CLAUSE = Pattern.compile(
			"\\b(who|whom|whose|which)\\b|\\b[a-z]+\\s+that\\s+(is|was|are|were|has|have|can|could|will|would)\\b");

	private static final Pattern SUBJUNCTIVE = Pattern.compile(
			"\\bif\\s+i\\s+(were|had|would)\\b|\\bwould\\s+have\\b");

	private static final List<String> EMPTY = Collections.emptyList();

	/**
	 * 按作答方式推断题型后评分（兼容旧调用）。
	 *
	 * @param title 题干（中文会先剔除，只保留英文参与分析）
	 * @param answer 正确答案；识别类可传选项 ID，仅作补充信息
	 * @param grade 年级，如 三年级 / 五年级；为空按高年级阈值
	 * @param demand 作答方式
	 * @param blankCount 空位数，识别类传 0
	 * @param options 选项文本，可为空
	 * @param correctOptionText 正确选项文本，识别类用于补足英文内容，可为空
	 */
	public static Result evaluate(String title, String answer, String grade, Demand demand, int blankCount,
			List<String> options, String correctOptionText) {
		return evaluate(title, answer, grade, demand, typeOf(demand), blankCount, options, correctOptionText);
	}

	/**
	 * 按四维度加权评分。
	 *
	 * @param title 题干（中文会先剔除，只保留英文参与分析）
	 * @param answer 正确答案；识别类可传选项 ID，仅作补充信息
	 * @param grade 年级，如 三年级 / 五年级；为空按高年级阈值
	 * @param demand 作答方式
	 * @param type 题型权重；为空按 demand 推断
	 * @param blankCount 空位数，识别类传 0
	 * @param options 选项文本，可为空
	 * @param correctOptionText 正确选项文本，识别类用于补足英文内容，可为空
	 */
	public static Result evaluate(String title, String answer, String grade, Demand demand, QuestionType type,
			int blankCount, List<String> options, String correctOptionText) {
		String normalized = normalize(title);
		String analysis = normalized;
		if (demand != Demand.RECOGNITION && !isBlank(answer) && !sameText(answer, normalized)) {
			analysis = analysis + " " + normalize(answer);
		}
		if (demand == Demand.RECOGNITION && !isBlank(correctOptionText) && !sameText(correctOptionText, normalized)) {
			analysis = analysis + " " + normalize(correctOptionText);
		}

		int words = words(analysis).size();
		int sentences = Math.max(1, countSentences(analysis));

		int vocabRank = vocabRank(analysis, grade);
		int grammarRank = grammarRank(analysis);
		int syntaxRank = syntaxRank(analysis, words, sentences, grade);
		int trapRank = trapRank(demand, blankCount, options, correctOptionText);

		QuestionType resolved = type == null ? typeOf(demand) : type;
		int rank = (int) Math.round(resolved.weigh(vocabRank, grammarRank, syntaxRank, trapRank));

		// 拔高档：多个语法点融合且句子偏长时进入 L5（压轴/难题），与考情口径一致。
		if (grammarRank >= 5 && syntaxRank >= 4) {
			rank = 5;
		}

		// 学段边界：小学出现初中语法点时降级到 D4 以内，交给后续年级上限进一步裁剪。
		if (isPrimaryGrade(grade) && hasJuniorGrammar(analysis)) {
			rank = Math.min(rank, 4);
		}

		return new Result(rank);
	}

	private static QuestionType typeOf(Demand demand) {
		if (demand == Demand.RECOGNITION) {
			return QuestionType.SINGLE_CHOICE;
		}
		// CUED / APPLICATION / FULL 都属于填空类产出题。
		return QuestionType.FILL_BLANK;
	}

	/**
	 * 词汇维度：以长词/超长词的数量与占比近似课外词汇负担。小学阈值更短，同长度词更难。
	 */
	private static int vocabRank(String analysis, String grade) {
		List<String> tokens = words(analysis);
		if (tokens.isEmpty()) {
			return 1;
		}
		int gradeNo = gradeNumber(grade);
		int longThreshold = gradeNo > 0 && gradeNo <= 6 ? 8 : 10;
		int veryLongThreshold = longThreshold + 3;
		int longCount = 0;
		int veryLongCount = 0;
		for (String token : tokens) {
			int length = lettersOnly(token);
			if (length >= veryLongThreshold) {
				veryLongCount++;
			}
			if (length >= longThreshold) {
				longCount++;
			}
		}
		double ratio = (double) longCount / tokens.size();
		int score = 0;
		if (veryLongCount >= 1) {
			score += 2;
		} else if (longCount >= 1) {
			score += 1;
		}
		if (longCount >= 2) {
			score += 1;
		}
		if (ratio >= 0.20) {
			score += 1;
		}
		if (ratio >= 0.40) {
			score += 1;
		}
		return clampRank(1 + score);
	}

	/**
	 * 语法维度：统计从句、被动、情态、时态、比较、转折等结构点数量。
	 */
	private static int grammarRank(String analysis) {
		int structures = 0;
		if (SUBORDINATE.matcher(analysis).find()) {
			structures++;
		}
		if (PASSIVE.matcher(analysis).find()) {
			structures++;
		}
		if (ADVANCED_MODAL.matcher(analysis).find()) {
			structures++;
		}
		if (TENSE.matcher(analysis).find()) {
			structures++;
		}
		if (COMPARISON.matcher(analysis).find()) {
			structures++;
		}
		if (CONTRAST.matcher(analysis).find()) {
			structures++;
		}
		if (PRESENT_PERFECT.matcher(analysis).find()) {
			structures++;
		}
		if (CONTINUOUS.matcher(analysis).find()) {
			structures++;
		}
		if (FUTURE.matcher(analysis).find()) {
			structures++;
		}
		if (GERUND.matcher(analysis).find()) {
			structures++;
		}
		return clampRank(1 + structures);
	}

	/**
	 * 句式维度：按年级的相对单句平均词数分档，多句/信息密度再上浮。
	 */
	private static int syntaxRank(String analysis, int words, int sentences, String grade) {
		if (words <= 0) {
			return 1;
		}
		double average = (double) words / sentences;
		int[] bounds = syntaxBounds(grade);
		int rank;
		if (average <= bounds[0]) {
			rank = 1;
		} else if (average <= bounds[1]) {
			rank = 2;
		} else if (average <= bounds[2]) {
			rank = 3;
		} else if (average <= bounds[3]) {
			rank = 4;
		} else {
			rank = 5;
		}
		if (sentences >= 3) {
			rank = Math.min(5, rank + 1);
		} else if (sentences == 2 && words >= 20) {
			rank = Math.min(5, rank + 1);
		}
		return clampRank(rank);
	}

	/**
	 * 单句平均词数分档边界（L1/L2/L3/L4 上限），年级越高越宽容，实现「7 年级 L5≈8 年级 L3-4」的梯度。
	 */
	private static int[] syntaxBounds(String grade) {
		int gradeNo = gradeNumber(grade);
		if (gradeNo <= 4) {
			return new int[] { 9, 14, 19, 26 };
		}
		if (gradeNo <= 6) {
			return new int[] { 10, 15, 21, 30 };
		}
		if (gradeNo == 7) {
			return new int[] { 11, 16, 22, 31 };
		}
		if (gradeNo == 8) {
			return new int[] { 12, 18, 25, 35 };
		}
		return new int[] { 14, 20, 28, 38 };
	}

	/**
	 * 设题维度：选项数量、形近/近义干扰、多空与主动产出负担。
	 */
	private static int trapRank(Demand demand, int blankCount, List<String> options, String correctOptionText) {
		int score = 0;
		if (options != null && !options.isEmpty()) {
			if (options.size() >= 4) {
				score++;
			}
			if (hasNearMiss(options, correctOptionText)) {
				score += 2;
			}
			if (hasConfusableOptions(options)) {
				score++;
			}
		}
		if (blankCount > 1) {
			score++;
		}
		if (demand == Demand.APPLICATION) {
			score++;
		}
		if (demand == Demand.FULL) {
			score++;
		}
		return clampRank(1 + score);
	}

	private static int levelOf(int rank) {
		return rank <= 1 ? 1 : rank <= 3 ? 2 : 3;
	}

	private static int clampRank(int rank) {
		return rank < 1 ? 1 : rank > 5 ? 5 : rank;
	}

	/**
	 * 年级难度上限：1~2 年级单词 easy/medium、句式仅 easy；3~4 年级 easy/medium；
	 * 5~6 年级与更高年级开放三档。句子内容包不得出现超过上限的难度。
	 *
	 * @param grade 年级，如 三年级；为空按高年级上限
	 * @param module 模块：word / sentence / grammar；句式模块低年级更严
	 * @return 允许的最大 level（1 简单 / 2 中等 / 3 困难）
	 */
	public static int maxLevelOf(String grade, String module) {
		int gradeNo = gradeNumber(grade);
		if (gradeNo <= 0) {
			return 3;
		}
		if (gradeNo <= 2) {
			return "sentence".equals(module) ? 1 : 2;
		}
		if (gradeNo <= 4) {
			return 2;
		}
		return 3;
	}

	/**
	 * 从年级文案中取数字。
	 *
	 * @param grade 如 三年级 / 6年级 / 七年级
	 * @return 1~12，无法识别返回 0
	 */
	public static int gradeNumber(String grade) {
		if (isBlank(grade)) {
			return 0;
		}
		String value = grade.replace(" ", "");
		// 阿拉伯数字优先
		Matcher digit = Pattern.compile("(\\d{1,2})").matcher(value);
		if (digit.find()) {
			try {
				return Integer.parseInt(digit.group(1));
			} catch (NumberFormatException ignored) {
				return 0;
			}
		}
		if (value.contains("一")) {
			return 1;
		}
		if (value.contains("二")) {
			return 2;
		}
		if (value.contains("三")) {
			return 3;
		}
		if (value.contains("四")) {
			return 4;
		}
		if (value.contains("五")) {
			return 5;
		}
		if (value.contains("六")) {
			return 6;
		}
		if (value.contains("七")) {
			return 7;
		}
		if (value.contains("八")) {
			return 8;
		}
		if (value.contains("九")) {
			return 9;
		}
		return 0;
	}

	private static boolean isPrimaryGrade(String grade) {
		int gradeNo = gradeNumber(grade);
		return gradeNo >= 1 && gradeNo <= 6;
	}

	private static boolean hasJuniorGrammar(String analysis) {
		return JUNIOR_CLAUSE.matcher(analysis).find() || SUBJUNCTIVE.matcher(analysis).find();
	}

	private static int countSentences(String text) {
		int count = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '.' || c == '?' || c == '!') {
				count++;
			}
		}
		return count;
	}

	private static int lettersOnly(String token) {
		int count = 0;
		for (int i = 0; i < token.length(); i++) {
			if (Character.isLetter(token.charAt(i))) {
				count++;
			}
		}
		return count;
	}

	/**
	 * 近义干扰：词数相同且仅一个词不同，或前两个词相同而长度相差一个词。
	 */
	private static boolean hasNearMiss(List<String> options, String correct) {
		if (isBlank(correct)) {
			return false;
		}
		List<String> expected = words(correct);
		for (String option : options) {
			if (isBlank(option) || sameText(option, correct)) {
				continue;
			}
			List<String> actual = words(option);
			if (expected.size() == actual.size()) {
				int diff = 0;
				for (int i = 0; i < expected.size(); i++) {
					if (!expected.get(i).equalsIgnoreCase(actual.get(i))) {
						diff++;
					}
				}
				if (diff == 1) {
					return true;
				}
			}
			if (expected.size() >= 3 && actual.size() >= 2
					&& expected.get(0).equalsIgnoreCase(actual.get(0))
					&& Math.abs(expected.size() - actual.size()) == 1) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 形近干扰：至少两个不同选项共享前三位字母（如 affect / effect）。
	 */
	private static boolean hasConfusableOptions(List<String> options) {
		for (int i = 0; i < options.size(); i++) {
			String left = lowerLetters(options.get(i));
			if (left.length() < 3) {
				continue;
			}
			for (int j = i + 1; j < options.size(); j++) {
				String right = lowerLetters(options.get(j));
				if (right.length() < 3) {
					continue;
				}
				if (!left.equals(right) && left.substring(0, 3).equals(right.substring(0, 3))) {
					return true;
				}
			}
		}
		return false;
	}

	private static String lowerLetters(String text) {
		if (text == null) {
			return "";
		}
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (Character.isLetter(c)) {
				builder.append(Character.toLowerCase(c));
			}
		}
		return builder.toString();
	}

	/**
	 * 去掉中文与全角字符，保留英文、数字和标点，避免中文译文影响长度与复杂度判断。
	 */
	private static String normalize(String text) {
		if (text == null) {
			return "";
		}
		String cleaned = text.replaceAll("（[^）]*）", " ")
				.replaceAll("\\([^)]*[\\u4e00-\\u9fff][^)]*\\)", " ");
		return cleaned.replaceAll("[\\u4e00-\\u9fff\\u3000-\\u303f\\uff00-\\uffef]", " ")
				.replace('’', '\'');
	}

	/**
	 * 统计题干中的空位数：每连续 3 个下划线计 1 空，题干应统一使用 3 个下划线。
	 */
	public static int countBlanks(String text) {
		if (isBlank(text)) {
			return 0;
		}
		int count = 0;
		int index = text.indexOf("___");
		while (index >= 0) {
			count++;
			index = text.indexOf("___", index + 3);
		}
		return count;
	}

	/**
	 * 提取英文/数字词，中文与标点不计入。
	 */
	public static List<String> words(String text) {
		if (isBlank(text)) {
			return EMPTY;
		}
		List<String> result = new ArrayList<>();
		Matcher matcher = WORD.matcher(text);
		while (matcher.find()) {
			result.add(matcher.group());
		}
		return result;
	}

	private static boolean sameText(String left, String right) {
		return normalize(left).trim().equalsIgnoreCase(normalize(right).trim());
	}

	private static boolean isBlank(String value) {
		return value == null || value.trim().isEmpty();
	}
}
