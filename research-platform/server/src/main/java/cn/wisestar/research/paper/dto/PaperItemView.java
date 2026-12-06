package cn.wisestar.research.paper.dto;

import java.math.BigDecimal;

public record PaperItemView(String id, int sortNo, String sourceType, String sourceId, BigDecimal score,
		QuestionSnapshot snapshot) {
}
