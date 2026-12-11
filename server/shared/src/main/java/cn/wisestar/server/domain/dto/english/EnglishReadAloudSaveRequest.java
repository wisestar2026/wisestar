package cn.wisestar.server.domain.dto.english;

import lombok.Data;

/**
 * 英语课文跟读后台保存请求。
 *
 * @author wisestar
 * @date 2026/12/08
 */
@Data
public class EnglishReadAloudSaveRequest {

	/** 篇章 ID，空表示新增 */
	private String id;

	/** 教材版本 */
	private String version;

	/** 年级 */
	private String grade;

	/** 学期/册别 */
	private String term;

	/** 单元 */
	private String unit;

	/** 课文标题/板块名 */
	private String title;

	/** 教材版本与来源说明 */
	private String source;

	/** 单元内排序，空表示追加到单元末尾 */
	private Integer sort;

	/** 逐句内容 JSON：[{en, zh}] */
	private String content;

}
