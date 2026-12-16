package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.List;

/**
 * 英语错题针对性试卷请求（后台管理端）。
 *
 * <p>按学员汇总其英语练习错题，阅读/完形按整篇文章输出，其余题目逐题输出。
 * 支持按题型（module：reading/cloze/unit）与单元过滤，并可优先薄弱错题。</p>
 *
 * @author wisestar
 * @date 2026/12/07
 */
@Data
public class EnglishPaperRequest {

	/** 学员 ID（优先） */
	private String studentId;

	/** 学号（未传 studentId 时使用） */
	private String studentNo;

	/** 选取最近做错的题数，默认 36，范围 1~200（阅读/完形按整篇展开后题量可能更多） */
	private Integer questionCount;

	/** 题型过滤（module）：reading / cloze / unit；为空表示全部 */
	private List<String> modules;

	/** 单元过滤；为空表示全部 */
	private List<String> units;

	/** 是否优先薄弱错题（按错误次数从高到低，再按最近做错时间）；默认 true */
	private Boolean prioritizeWeak;

}
