package cn.wisestar.server.service;

import cn.wisestar.server.domain.dto.english.EnglishPaperOptionsView;
import cn.wisestar.server.domain.dto.english.EnglishPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishPaperStudentView;
import cn.wisestar.server.domain.dto.english.EnglishPaperView;

import java.util.List;

/**
 * 英语错题针对性组卷服务（后台管理端）。
 *
 * @author wisestar
 * @date 2026/12/07
 */
public interface EnglishPaperService {

	/**
	 * 按学号/姓名搜索学员。
	 */
	List<EnglishPaperStudentView> searchStudents(String keyword);

	/**
	 * 按学员未消灭错题汇总可选题型与单元（单元按错题数从多到少，薄弱优先）。
	 */
	EnglishPaperOptionsView studentOptions(String studentId);

	/**
	 * 按学员英语错题生成针对性试卷；阅读/完形按整篇输出。
	 */
	EnglishPaperView generateWrongPaper(EnglishPaperRequest request);

}
