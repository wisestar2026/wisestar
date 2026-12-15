package cn.wisestar.server.domain.dto.english;

import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语知识点检测卷：普通题 + 可选的一整篇完形填空。
 *
 * @author wisestar
 * @date 2026/12/15
 */
@Data
public class EnglishDetectPaperView {

	/** 普通题（已剥离答案） */
	private List<StudentQuestionView> questions = new ArrayList<>();

	/** 完形填空（整篇算一道大题；已剥离答案，无缓存时为 null） */
	private EnglishClozeView cloze;

	/** 完形所属单元 */
	private String clozeUnit;

}
