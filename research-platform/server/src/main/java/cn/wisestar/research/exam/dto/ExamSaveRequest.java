package cn.wisestar.research.exam.dto;

import java.math.BigDecimal;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record ExamSaveRequest(@NotBlank(message = "请填写试卷名称") @Size(max = 200, message = "试卷名称不超过 200 字") String name,
		@Size(max = 100, message = "地区不超过 100 字") String district,
		@Size(max = 100, message = "学校不超过 100 字") String school,
		@Size(max = 32, message = "学期不超过 32 字") String semester,
		@Size(max = 32, message = "年级不超过 32 字") String grade,
		@Size(max = 32, message = "学科不超过 32 字") String subject,
		@Size(max = 32, message = "试卷类型不超过 32 字") String examType,
		@DecimalMin(value = "0", message = "总分不能为负") BigDecimal totalScore,
		@Size(max = 500, message = "附件地址不超过 500 字") String pdfUrl) {
}
