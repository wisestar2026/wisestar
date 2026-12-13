package cn.wisestar.research.lesson;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 课次关联的 AI 自习室章节/知识点（只保存快照，主站数据仍为唯一真源）。
 */
@Data
@TableName("t_research_lesson_knowledge")
@EqualsAndHashCode(callSuper = false)
public class ResearchLessonKnowledge extends BaseEntity {

	private String lessonId;

	private String chapterId;

	private String chapterName;

	private String sectionId;

	private String sectionName;

	private String knowledgePointId;

	private String knowledgePointName;

	private String subjectName;

	private Integer sortNo;

}
