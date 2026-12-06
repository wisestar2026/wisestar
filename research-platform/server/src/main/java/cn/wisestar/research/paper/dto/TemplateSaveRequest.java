package cn.wisestar.research.paper.dto;

import javax.validation.constraints.NotBlank;

public record TemplateSaveRequest(@NotBlank(message = "模板名称不能为空") String templateName) {
}
