package cn.wisestar.research.resource;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_lesson_resource")
@EqualsAndHashCode(callSuper = false)
public class ResearchLessonResource extends BaseEntity {

	private String lessonId;

	private String resourceId;

	private Integer sortNo;

}
