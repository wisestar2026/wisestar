package cn.wisestar.research.exam;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_exam_paper")
@EqualsAndHashCode(callSuper = false)
public class ResearchExamPaper extends BaseEntity {

	private String name;

	private String district;

	private String school;

	private String semester;

	private String grade;

	private String subject;

	private String examType;

	private BigDecimal totalScore;

	private String pdfUrl;

	private String status;

	private String planId;

	private String rejectReason;

	private String ownerName;

	private String submitBy;

	private LocalDateTime submitAt;

	private String approveBy;

	private LocalDateTime approveAt;

}
