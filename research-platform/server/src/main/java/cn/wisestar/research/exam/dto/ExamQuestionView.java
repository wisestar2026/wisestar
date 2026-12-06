package cn.wisestar.research.exam.dto;

import java.math.BigDecimal;
import java.util.List;

import cn.wisestar.research.exam.ResearchExamQuestion;

public record ExamQuestionView(String id, String paperId, String no, String type, BigDecimal score, String difficulty,
		String stem, String answer, String analysis, List<KpRef> kpRefs, boolean key, int sortNo) {

	public static ExamQuestionView of(ResearchExamQuestion question, List<KpRef> kpRefs) {
		BigDecimal score = question.getScore() == null ? BigDecimal.ZERO : question.getScore();
		boolean key = question.getIsKey() != null && question.getIsKey() == 1;
		return new ExamQuestionView(question.getId(), question.getPaperId(), question.getNo(), question.getType(), score,
				question.getDifficulty(), question.getStem(), question.getAnswer(), question.getAnalysis(), kpRefs, key,
				question.getSortNo() == null ? 0 : question.getSortNo());
	}

}
