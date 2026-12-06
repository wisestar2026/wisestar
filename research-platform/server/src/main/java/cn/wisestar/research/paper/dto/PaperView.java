package cn.wisestar.research.paper.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import cn.wisestar.research.paper.ResearchPaper;

public record PaperView(String id, String name, String semester, String grade, String subject, String planId,
		BigDecimal totalScore, Integer duration, String author, String remark, boolean template, String templateName,
		String templateFrom, String viewType, String ownerName, int questionCount, LocalDateTime createAt,
		LocalDateTime updateAt) {

	public static PaperView of(ResearchPaper paper, int questionCount) {
		boolean template = paper.getIsTemplate() != null && paper.getIsTemplate() == 1;
		return new PaperView(paper.getId(), paper.getName(), paper.getSemester(), paper.getGrade(), paper.getSubject(),
				paper.getPlanId(), paper.getTotalScore() == null ? BigDecimal.ZERO : paper.getTotalScore(),
				paper.getDuration(), paper.getAuthor(), paper.getRemark(), template, paper.getTemplateName(),
				paper.getTemplateFrom(), paper.getViewType(), paper.getOwnerName(), questionCount,
				paper.getCreateAt(), paper.getUpdateAt());
	}

}
