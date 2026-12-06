package cn.wisestar.research.paper;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_paper_question")
@EqualsAndHashCode(callSuper = false)
public class ResearchPaperQuestion extends BaseEntity {

	private String paperId;

	private Integer sortNo;

	private String sourceType;

	private String sourceId;

	private BigDecimal score;

	private String questionSnapshot;

}
