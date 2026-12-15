package cn.wisestar.server.domain.dto.english;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语单元完形填空视图（单元短文 + 15 个空的选择题）。
 *
 * <p>{@code passage} 中使用 {@code {{1}}}~{@code {{15}}} 标记空位，前端据此把短文渲染成
 * 「带编号空位的文章」；每个空位对应 {@code blanks} 里同序号的一组选项（4 选 1）。</p>
 *
 * @author wisestar
 * @date 2026/12/01
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class EnglishClozeView {

	/** 文章序号（同一单元内从 1 开始） */
	private Integer articleNo;

	/** 内容来源说明（如「中考真题改编」） */
	private String source;

	/** 短文标题 */
	private String title;

	/** 英文短文，含 {{1}} 这类空位占位符 */
	private String passage;

	/** 短文中文参考译文 */
	private String passageZh;

	/** 完形填空各空选项 */
	private List<Blank> blanks = new ArrayList<>();

	/** 单个空位（含 4 个选项） */
	@Data
	public static class Blank {

		/** 空号（与短文中的 {{n}} 对应，从 1 开始） */
		private Integer no;

		/** 选项文本（4 个） */
		private List<String> options = new ArrayList<>();

		/** 正确选项下标（0-3） */
		private Integer answerIndex;

		/** 中文解析 */
		private String explanation;

		/** 考点/知识点（词汇辨析 / 语法结构 / 上下文逻辑，独立于解析展示） */
		private String knowledgePoint;

		/** 做题技巧（完形填空方法提示，独立于解析展示） */
		private String tip;

	}

}
