package cn.wisestar.research.lesson.dto;

/**
 * 课次关联的 AI 自习室知识点。
 */
public record LessonKnowledgeRef(String chapterId, String chapterName, String sectionId, String sectionName,
		String knowledgePointId, String knowledgePointName, String subjectName) {
}
