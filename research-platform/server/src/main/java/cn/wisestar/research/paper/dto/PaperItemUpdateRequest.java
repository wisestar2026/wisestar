package cn.wisestar.research.paper.dto;

import java.math.BigDecimal;

public record PaperItemUpdateRequest(BigDecimal score, QuestionSnapshot snapshot) {
}
