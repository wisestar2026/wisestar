package cn.wisestar.research.resource;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_resource")
@EqualsAndHashCode(callSuper = false)
public class ResearchResource extends BaseEntity {

	private String name;

	private String url;

	private String subject;

	private String grade;

	private String category;

	private String intro;

	private String kpRefs;

	private String ownerName;

}
