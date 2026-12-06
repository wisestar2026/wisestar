package cn.wisestar.research.exam.dto;

import javax.validation.constraints.NotBlank;

public record ExamBindPlanRequest(@NotBlank(message = "请选择班课方案") String planId) {
}
