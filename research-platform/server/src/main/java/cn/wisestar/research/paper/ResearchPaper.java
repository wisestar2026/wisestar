package cn.wisestar.research.paper;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_paper")
@EqualsAndHashCode(callSuper = false)
public class ResearchPaper extends BaseEntity {

	private String name;

	private String semester;

	private String grade;

	private String subject;

	private String planId;

	private BigDecimal totalScore;

	private Integer duration;

	private String author;

	private String remark;

	private Integer isTemplate;

	private String templateName;

	private String templateFrom;

	private String viewType;

	private String ownerName;

}
