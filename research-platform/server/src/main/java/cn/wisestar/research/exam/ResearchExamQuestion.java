package cn.wisestar.research.exam;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_exam_question")
@EqualsAndHashCode(callSuper = false)
public class ResearchExamQuestion extends BaseEntity {

	private String paperId;

	private String no;

	private String type;

	private BigDecimal score;

	private String difficulty;

	private String stem;

	private String answer;

	private String analysis;

	private String kpRefs;

	private Integer isKey;

	private Integer sortNo;

}
