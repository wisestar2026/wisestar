package cn.wisestar.research.exam.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import cn.wisestar.research.exam.ExamStatus;
import cn.wisestar.research.exam.ResearchExamPaper;

public record ExamPaperView(String id, String name, String district, String school, String semester, String grade,
		String subject, String examType, BigDecimal totalScore, BigDecimal actualScore, String pdfUrl, String status,
		String statusName, String planId, String rejectReason, String ownerName, String submitBy, LocalDateTime submitAt,
		String approveBy, LocalDateTime approveAt, int questionCount, String createBy, LocalDateTime createAt,
		LocalDateTime updateAt) {

	public static ExamPaperView of(ResearchExamPaper paper, int questionCount, BigDecimal actualScore) {
		return new ExamPaperView(paper.getId(), paper.getName(), paper.getDistrict(), paper.getSchool(),
				paper.getSemester(), paper.getGrade(), paper.getSubject(), paper.getExamType(), paper.getTotalScore(),
				actualScore, paper.getPdfUrl(), paper.getStatus(), ExamStatus.name(paper.getStatus()), paper.getPlanId(),
				paper.getRejectReason(), paper.getOwnerName(), paper.getSubmitBy(), paper.getSubmitAt(),
				paper.getApproveBy(), paper.getApproveAt(), questionCount, paper.getCreateBy(), paper.getCreateAt(),
				paper.getUpdateAt());
	}

}
