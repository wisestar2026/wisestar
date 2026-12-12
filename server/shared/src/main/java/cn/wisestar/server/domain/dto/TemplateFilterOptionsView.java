package cn.wisestar.server.domain.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目筛选下拉选项视图。
 *
 * <p>选项均取自知识结构（学科→章节→小节→知识点），供题目管理页的
 * 学科/年级/学期/章节/小节/知识点下拉直接使用，保证筛选值都是库中已有内容。</p>
 *
 * @author wisestar
 */
@Data
public class TemplateFilterOptionsView {

	/**
	 * 学科名称列表。
	 */
	private List<String> subjects = new ArrayList<>();

	/**
	 * 年级列表（如 一年级/七年级），来自章节结构。
	 */
	private List<String> grades = new ArrayList<>();

	/**
	 * 学期列表，统一为 上册/下册。
	 */
	private List<String> terms = new ArrayList<>();

	/**
	 * 章节名称列表（随学科/年级/学期联动）。
	 */
	private List<String> chapters = new ArrayList<>();

	/**
	 * 小节名称列表（随章节联动）。
	 */
	private List<String> sections = new ArrayList<>();

	/**
	 * 知识点名称列表（随小节联动）。
	 */
	private List<String> knowledgePoints = new ArrayList<>();

}
