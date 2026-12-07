package cn.wisestar.research.paper.dto;

import java.math.BigDecimal;
import java.util.List;

import cn.wisestar.research.exam.dto.KpRef;

public record QuestionBankView(String questionId, String examPaperId, String examPaperName, String semester,
		String grade, String subject, String no, String type, BigDecimal score, String difficulty, String stem,
		String answer, String analysis, List<KpRef> kpRefs, String sourceType) {
}
