package cn.wisestar.research.paper.dto;

import javax.validation.constraints.NotBlank;

public record PaperFromTemplateRequest(@NotBlank(message = "试卷名称不能为空") String name, String semester,
		String grade, String subject, String planId, Integer duration, String author, String remark) {
}
