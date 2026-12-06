package cn.wisestar.research.exam.dto;

import java.util.List;

public record ExamDetailView(ExamPaperView paper, List<ExamQuestionView> questions) {
}
