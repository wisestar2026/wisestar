package cn.wisestar.research.dashboard.dto;

import java.util.List;

/**
 * 教学仪表盘聚合数据：学科 → 课程（班课方案）→ 课次。
 */
public record DashboardOverview(int subjectCount, int courseCount, int lessonCount, int publishedCourseCount,
		List<SubjectGroup> subjects) {

	public record SubjectGroup(String subject, int courseCount, int lessonCount, List<CourseNode> courses) {
	}

	public record CourseNode(String id, String title, String semester, String grade, String classType,
			Integer classHours, String status, String statusName, String ownerName, String goal, String outline,
			int lessonCount, List<LessonNode> lessons) {
	}

	public record LessonNode(int seq, String title, String status, String statusName, String subjectRef, String goal,
			String outline, String summary) {
	}

}
