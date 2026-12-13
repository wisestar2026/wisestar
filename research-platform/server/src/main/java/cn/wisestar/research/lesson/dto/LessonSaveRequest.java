package cn.wisestar.research.lesson.dto;

import java.util.List;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record LessonSaveRequest(@NotBlank(message = "请填写课次标题") @Size(max = 200, message = "标题不超过 200 字") String title,
		@Size(max = 2000, message = "课程总目标不超过 2000 字") String totalGoal,
		@Size(max = 255, message = "教材篇目不超过 255 字") String subjectRef,
		@Size(max = 4000, message = "板书提纲不超过 4000 字") String boardOutline,
		@Size(max = 4000, message = "课程附件说明不超过 4000 字") String attachments,
		@Size(max = 4000, message = "整课作业不超过 4000 字") String homework, List<String> resourceIds,
		List<LessonKnowledgeRef> knowledgeRefs) {
}
