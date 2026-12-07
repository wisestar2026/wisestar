package cn.wisestar.research.remote.dto;

import lombok.Data;

/**
 * 远端知识点视图（只读代理 AI 自习室知识点列表）。
 */
@Data
public class RemoteKnowledgePointView {

	private String id;

	private String sectionId;

	private String name;

	private String grade;

	private String term;

	private String subjectName;

	private String chapterName;

	private String sectionName;

}
