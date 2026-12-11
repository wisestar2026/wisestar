package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.Date;

/**
 * 英语课文跟读后台视图（含逐句 JSON 原文，供管理端编辑）。
 *
 * @author wisestar
 * @date 2026/12/08
 */
@Data
public class EnglishReadAloudAdminView {

	/** 篇章 ID */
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

	/** 单元内排序 */
	private Integer sort;

	/** 逐句内容 JSON：[{en, zh}] */
	private String content;

	/** 句子数量 */
	private Integer lineCount;

	/** 创建/更新时间 */
	private Date createAt;

}
