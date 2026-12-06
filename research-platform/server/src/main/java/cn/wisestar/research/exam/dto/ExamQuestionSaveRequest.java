package cn.wisestar.research.exam.dto;

import java.math.BigDecimal;
import java.util.List;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public record ExamQuestionSaveRequest(@NotBlank(message = "请填写题号") @Size(max = 20, message = "题号不超过 20 字") String no,
		@Size(max = 32, message = "题型不超过 32 字") String type,
		@DecimalMin(value = "0", message = "分值不能为负") BigDecimal score,
		@Size(max = 16, message = "难度不超过 16 字") String difficulty, String stem, String answer, String analysis,
		List<KpRef> kpRefs, Boolean key) {
}
