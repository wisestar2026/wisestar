package cn.wisestar.server.domain.dto.english;

import cn.wisestar.server.domain.dto.SurveySchema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语错题针对性试卷（后台管理端，含答案与解析，供打印）。
 *
 * <p>阅读理解和完形填空以整篇 {@link Block} 输出：同一篇文章的题目只出现一次，
 * 文章正文与全部小题放在同一个块里，不把文章拆散到多道题中。</p>
 *
 * @author wisestar
 * @date 2026/12/07
 */
@Data
public class EnglishPaperView {

	/** 试卷标题 */
	private String title;

	/** 组卷方式：student */
	private String mode;

	private String studentId;

	private String studentNo;

	private String studentName;

	/** 实际题目数（阅读/完形按全部小题计数） */
	private Integer questionCount;

	/** 学员原始错题数（阅读/完形按错的小题计数，不按整篇放大） */
	private Integer wrongQuestionCount;

	/** 生成时间（yyyy-MM-dd HH:mm） */
	private String generatedAt;

	/** 组卷提示 */
	private List<String> warnings = new ArrayList<>();

	/** 试卷内容块 */
	private List<Block> blocks = new ArrayList<>();

	/**
	 * 试卷内容块：阅读/完形为一整篇，普通题目为单题块。
	 */
	@Data
	public static class Block {

		/** reading / cloze / question */
		private String type;

		/** 文章标题（普通题目为空） */
		private String title;

		/** 所属单元 */
		private String unit;

		/** 内容来源 */
		private String source;

		/** 英文正文（完形含 {{n}} 空位） */
		private String passage;

		/** 中文参考译文 */
		private String passageZh;

		/** 本块题目 */
		private List<Question> questions = new ArrayList<>();

	}

	/**
	 * 试卷中的单道小题。
	 */
	@Data
	public static class Question {

		/** 题目 ID（阅读/完形沿用错题内容键） */
		private String id;

		/** 题干（完形为「第 n 空」） */
		private String name;

		/** 题型 */
		private String questionType;

		/** 题型中文名 */
		private String questionTypeLabel;

		/** 选项文本（选择题） */
		private List<String> options = new ArrayList<>();

		/** 题目内容（含配图、填空子项等） */
		private SurveySchema schema;

		/** 标准答案展示文本（如「B. because」） */
		private String answerText;

		/** 解析 */
		private String analysis;

		/** 该学员做错次数，未做错为 0 */
		private Integer wrongCount;

	}

}
