package cn.wisestar.research.lesson.dto;

import java.time.LocalDateTime;
import java.util.List;

import cn.wisestar.research.lesson.LessonStatus;
import cn.wisestar.research.lesson.ResearchLesson;
import cn.wisestar.research.resource.dto.ResourceRef;

public record LessonView(String id, String planId, Integer seq, String title, String totalGoal, String subjectRef,
		String boardOutline, String attachments, String homework, String status, String statusName, String reviewRemark,
		String submitBy, LocalDateTime submitAt, String approveBy, LocalDateTime approveAt, int totalCards,
		int completedCards, List<ResourceRef> resourceRefs, List<LessonKnowledgeRef> knowledgeRefs, String createBy,
		LocalDateTime createAt, LocalDateTime updateAt) {

	public static LessonView of(ResearchLesson lesson, int totalCards, int completedCards,
			List<ResourceRef> resourceRefs, List<LessonKnowledgeRef> knowledgeRefs) {
		return new LessonView(lesson.getId(), lesson.getPlanId(), lesson.getSeq(), lesson.getTitle(),
				lesson.getTotalGoal(), lesson.getSubjectRef(), lesson.getBoardOutline(), lesson.getAttachments(),
				lesson.getHomework(), lesson.getStatus(), LessonStatus.name(lesson.getStatus()),
				lesson.getReviewRemark(), lesson.getSubmitBy(), lesson.getSubmitAt(), lesson.getApproveBy(),
				lesson.getApproveAt(), totalCards, completedCards, resourceRefs, knowledgeRefs, lesson.getCreateBy(),
				lesson.getCreateAt(), lesson.getUpdateAt());
	}

}
