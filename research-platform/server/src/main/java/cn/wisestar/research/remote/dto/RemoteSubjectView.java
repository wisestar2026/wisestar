package cn.wisestar.research.remote.dto;

import lombok.Data;

/**
 * 远端学科视图（只读代理 AI 自习室学科列表）。
 */
@Data
public class RemoteSubjectView {

	private String id;

	private String name;

	private String code;

}
