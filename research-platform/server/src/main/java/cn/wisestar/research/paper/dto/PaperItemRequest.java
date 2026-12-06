package cn.wisestar.research.paper.dto;

import java.math.BigDecimal;

public record PaperItemRequest(String sourceType, String sourceId, BigDecimal score, QuestionSnapshot snapshot) {
}
