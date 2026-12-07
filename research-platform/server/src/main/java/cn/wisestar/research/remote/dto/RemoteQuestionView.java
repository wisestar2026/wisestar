package cn.wisestar.research.remote.dto;

import java.util.List;

import lombok.Data;

/**
 * 远端题目视图（只读代理 AI 自习室题库）。
 */
@Data
public class RemoteQuestionView {

	private String id;

	private String title;

	private String type;

	private String typeName;

	private String difficulty;

	private String difficultyName;

	private String subject;

	private String grade;

	private String chapter;

	private String section;

	private List<String> knowledgePoints;

	private List<RemoteOptionView> options;

	private String answer;

	private String analysis;

	private String repoId;

	private String repoName;

}
