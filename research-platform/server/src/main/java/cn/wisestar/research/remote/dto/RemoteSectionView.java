package cn.wisestar.research.remote.dto;

import lombok.Data;

/**
 * 远端小节视图（只读代理 AI 自习室小节列表）。
 */
@Data
public class RemoteSectionView {

	private String id;

	private String chapterId;

	private String name;

	private String grade;

	private String term;

	private String importance;

	private Long knowledgePointCount;

}
