package cn.wisestar.research.paper.dto;

import java.util.List;

import cn.wisestar.research.exam.dto.KpRef;

/**
 * 题目快照。组卷时固化题干/答案/解析，后续源题库变化不影响历史试卷。
 */
public record QuestionSnapshot(String type, String difficulty, String stem, String answer, String analysis,
		List<KpRef> kpRefs, String sourceLabel) {

	public static QuestionSnapshot of(String type, String difficulty, String stem, String answer, String analysis,
			List<KpRef> kpRefs, String sourceLabel) {
		return new QuestionSnapshot(type, difficulty, stem, answer, analysis, kpRefs == null ? List.of() : kpRefs,
				sourceLabel);
	}

	public QuestionSnapshot withoutAnswer() {
		return new QuestionSnapshot(type, difficulty, stem, null, null, kpRefs, sourceLabel);
	}

}
