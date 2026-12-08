package cn.wisestar.server.domain.dto.english;

import lombok.Data;

/**
 * 英语组卷选人结果（后台按学号/姓名搜索学员）。
 *
 * @author wisestar
 * @date 2026/12/07
 */
@Data
public class EnglishPaperStudentView {

	private String id;

	/** 学号（即登录账号，如 a000001） */
	private String studentNo;

	private String name;

	private String campus;

}
