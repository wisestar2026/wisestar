package cn.wisestar.research.export.dto;

import java.util.List;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;

public record ExportRequest(@NotBlank(message = "请选择教学方案") String planId,
		@NotEmpty(message = "请至少选择一个课次") List<String> lessonIds,
		@NotBlank(message = "请选择文档类型") String docType) {
}
