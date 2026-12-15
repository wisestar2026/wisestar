package cn.wisestar.server.core.uitls;

import java.util.List;

/**
 * 英语题解「考点 / 做题技巧」派生工具。
 *
 * <p>用于在视图层为阅读、完形、选择/填空类题目补充两个独立字段：
 * {@code knowledgePoint}（考点/题型归类）与 {@code tip}（做题方法提示）。
 * 只读派生，不修改题目原有解析文本，保证「真题保留原卷解析」的约定不被破坏。</p>
 *
 * @author wisestar
 * @date 2026/12/15
 */
public final class EnglishExplainHint {

	private EnglishExplainHint() {
	}

	/**
	 * 阅读理解：返回 {@code [考点, 做题技巧]}，两个元素均不为 null。
	 *
	 * @param stem        题干
	 * @param explanation 原解析（可为空）
	 */
	public static String[] reading(String stem, String explanation) {
		String type = readingType(stem, explanation);
		return new String[] { "阅读理解·" + type, readingTip(type) };
	}

	/**
	 * 完形填空：返回 {@code [考点, 做题技巧]}，两个元素均不为 null。
	 *
	 * @param options     该空四个选项（用于判断词汇辨析 / 语法结构）
	 * @param explanation 原解析（可为空）
	 */
	public static String[] cloze(List<String> options, String explanation) {
		String type = clozeType(options, explanation);
		return new String[] { "完形填空·" + type, clozeTip(type) };
	}

	/**
	 * 选择/填空类中考真题：按所属模块与题型给出做题技巧。
	 *
	 * @param module 归属模块（单词 / 句式 / 语法）
	 * @param type   题型名称（如 Radio、FillBlank）
	 */
	public static String questionTip(String module, String type) {
		boolean fill = type != null && type.toLowerCase().contains("fill");
		if (fill) {
			return "结合中文提示确定词义，再判断词形（时态、单复数、比较级等）与拼写，最后代回原句核对。";
		}
		if ("单词".equals(module)) {
			return "先据语境判断所需词义与词性，再排除搭配或语义不符的干扰项。";
		}
		if ("句式".equals(module)) {
			return "关注答语与上句的衔接，留意时态、语态、人称与固定搭配是否一致。";
		}
		return "先判断考查的语法点（时态 / 从句 / 非谓语 / 介词等），再按语法规则逐项排除。";
	}

	private static String readingType(String stem, String explanation) {
		String s = stem == null ? "" : stem.trim();
		String e = explanation == null ? "" : explanation.trim();
		String sl = s.toLowerCase();
		// 解析里明确点出题型时优先采用
		if (e.contains("词义猜测")) {
			return "词义猜测题";
		}
		if (e.contains("推理") || e.contains("推断")) {
			return "推理判断题";
		}
		if (e.contains("主旨") || e.contains("标题") || e.contains("大意") || e.contains("中心思想")) {
			return "主旨大意题";
		}
		if (e.contains("正误") || e.contains("判断正误")) {
			return "正误判断题";
		}
		if (e.contains("计算")) {
			return "数字计算题";
		}
		if (e.contains("细节")) {
			return "细节理解题";
		}
		// 题干问法
    
		if (sl.contains("means") || sl.contains("meaning") || sl.contains("refer to")
				|| sl.contains("underlined") || sl.contains("画线") || sl.contains("划线")
				|| sl.contains("意思是") || s.contains("单词“") || s.contains("单词\"")) {
			return "词义猜测题";
		}
		if (sl.contains("main idea") || sl.contains("main purpose") || sl.contains("best title")
				|| sl.contains("mainly") || sl.contains("purpose of the passage")
				|| s.contains("主要目的") || s.contains("最佳标题") || s.contains("主旨") || s.contains("大意")) {
			return "主旨大意题";
		}
		if (sl.contains("infer") || sl.contains("imply") || sl.contains("suggest")
				|| sl.contains("conclude") || sl.contains("we can learn")) {
			return "推理判断题";
		}
		if (sl.contains("how many") || sl.contains("how much") || sl.contains("how old")
				|| sl.contains("how long") || sl.contains("how often")) {
			return "数字计算题";
		}
		if (sl.contains("not true") || sl.contains("except") || sl.contains(" true")
				|| sl.contains(" false") || sl.contains("正误") || s.contains("不正确")) {
			return "正误判断题";
		}
		return "细节理解题";
	}

	private static String readingTip(String type) {
		switch (type) {
			case "词义猜测题":
				return "结合该词前后的解释、举例、对比或因果关系推断词义，再把候选义项代入原句验证。";
			case "推理判断题":
				return "立足原文已有事实合理推断，排除原文直接陈述项，以及加入个人主观的选项。";
			case "主旨大意题":
				return "关注首段、尾段及各段首句，概括共同主题，排除以偏概全或范围过大的选项。";
			case "数字计算题":
				return "找出题干涉及的数字及其关系，注意时间、倍数、单位换算后再计算。";
			case "正误判断题":
				return "逐项回原文核对，特别留意 NOT / EXCEPT 及绝对化词语（all / never / only）。";
			case "细节理解题":
			default:
				return "先读题干划关键词，再回原文定位同义替换句，逐项与原文比对后排除。";
		}
	}

	private static String clozeType(List<String> options, String explanation) {
		String e = explanation == null ? "" : explanation;
		if (e.contains("从句") || e.contains("连接词") || e.contains("时态") || e.contains("语态")
				|| e.contains("介词") || e.contains("非谓语") || e.contains("冠词") || e.contains("代词")
				|| e.contains("比较级") || e.contains("最高级") || e.contains("固定句式")) {
			return "语法结构";
		}
		if (shareStem(options)) {
			return "语法结构";
		}
		if (e.contains("意为") || e.contains("意思是") || e.contains("词") || e.contains("解释")) {
			return "词汇辨析";
		}
		return "词汇与上下文";
	}

	private static String clozeTip(String type) {
		if ("语法结构".equals(type)) {
			return "先判断该空考查的语法点（时态 / 语态 / 从句 / 非谓语 / 冠词等），再按语法规则逐项排除。";
		}
		return "先通读全文抓主旨，再凭上下文线索（因果、转折、并列、词语复现）与固定搭配逐空验证。";
	}

	/** 四个选项是否同源词形（共有较长前缀或后缀），用于判定考查语法结构而非词义辨析。 */
	private static boolean shareStem(List<String> options) {
		if (options == null || options.size() < 2) {
			return false;
		}
		String first = options.get(0) == null ? "" : options.get(0).toLowerCase();
		int prefix = first.length();
		int suffix = first.length();
		for (int i = 1; i < options.size(); i++) {
			String cur = options.get(i) == null ? "" : options.get(i).toLowerCase();
			prefix = commonPrefix(first, cur, prefix);
			suffix = commonSuffix(first, cur, suffix);
		}
		return prefix >= 3 || suffix >= 3;
	}

	private static int commonPrefix(String a, String b, int limit) {
		int max = Math.min(Math.min(a.length(), b.length()), limit);
		int i = 0;
		while (i < max && a.charAt(i) == b.charAt(i)) {
			i++;
		}
		return i;
	}

	private static int commonSuffix(String a, String b, int limit) {
		int max = Math.min(Math.min(a.length(), b.length()), limit);
		int i = 0;
		while (i < max && a.charAt(a.length() - 1 - i) == b.charAt(b.length() - 1 - i)) {
			i++;
		}
		return i;
	}

}
