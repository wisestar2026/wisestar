package cn.wisestar.research.analysis.dto;

import java.math.BigDecimal;
import java.util.List;

public record KeyQuestionView(String paperId, String paperName, String no, String type, BigDecimal score,
		List<String> kpNames) {
}
