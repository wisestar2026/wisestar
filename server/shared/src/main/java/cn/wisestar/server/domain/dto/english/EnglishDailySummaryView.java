package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语今日学习汇总。
 *
 * <p>按自然日统计学员在当前册别内学到的单词、句式、语法数量，
 * 以及当日练习场次、答题数与正确率，用于学习中心「今日学习汇报」。</p>
 *
 * @author wisestar
 * @date 2026/12/15
 */
@Data
public class EnglishDailySummaryView {

	/** 统计日期（yyyy-MM-dd） */
	private String date;

	/** 今日完成的练习场次（阅读 / 完形 / 单元练习 / 语法练习） */
	private Integer practiceCount;

	/** 今日答题数（练习记录题数 + 单词/句式换角度作答数） */
	private Integer questionCount;

	/** 今日答对数 */
	private Integer correctCount;

	/** 今日正确率（0~100） */
	private Integer accuracy;

	/** 今日学习时长（秒，来自练习记录） */
	private Integer durationSeconds;

	/** 今日学到的单词数（按知识点去重） */
	private Integer wordCount;

	/** 今日学到的句式数（按知识点去重） */
	private Integer sentenceCount;

	/** 今日学到的语法数（按知识点去重） */
	private Integer grammarCount;

	/** 今日练习涉及的单元 */
	private List<String> units = new ArrayList<>();

}
