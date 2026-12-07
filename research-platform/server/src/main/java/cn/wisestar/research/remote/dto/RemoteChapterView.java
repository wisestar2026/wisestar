package cn.wisestar.research.remote.dto;

import lombok.Data;

/**
 * 远端章节视图（只读代理 AI 自习室章节列表）。
 */
@Data
public class RemoteChapterView {

	private String id;

	private String subjectId;

	private String name;

	private String grade;

	private String term;

	private String version;

	private Long sectionCount;

}
