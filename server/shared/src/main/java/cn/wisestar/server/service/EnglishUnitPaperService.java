package cn.wisestar.server.service;

import cn.wisestar.server.domain.dto.detect.DetectReportView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnosePaperView;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseRequest;
import cn.wisestar.server.domain.dto.english.EnglishDiagnoseSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectPaperView;
import cn.wisestar.server.domain.dto.english.EnglishDetectRequest;
import cn.wisestar.server.domain.dto.english.EnglishDetectSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperSubmitRequest;
import cn.wisestar.server.domain.dto.english.EnglishUnitPaperView;
import cn.wisestar.server.domain.dto.student.StudentQuestionView;

import java.util.List;

/**
 * 英语单元练习组卷服务（内容包阶梯卷）。
 *
 * <p>以 {@code t_english_content_tag} 为索引，把句子包/情景包中的真实考题按
 * 知识点分组，组内按 D1→D3 递进取题；缺失难度用最近难度补位，
 * 优先覆盖学员薄弱模块。交卷时按内容键回读题库答案判分并入账。</p>
 *
 * @author wisestar
 * @date 2026/10/17
 */
public interface EnglishUnitPaperService {

	/**
	 * 组卷（剥离答案）。
	 *
	 * @param request 组卷请求
	 * @return 题目列表（按知识点阶梯顺序）
	 */
	List<StudentQuestionView> generate(EnglishUnitPaperRequest request);

	/**
	 * 初中单元测评整卷组卷：按五类题型、每类 2 道大题返回 sections。
	 *
	 * @param request 组卷请求
	 * @return 整卷（剥离答案）
	 */
	EnglishUnitPaperView generatePaper(EnglishUnitPaperRequest request);

	/**
	 * 交卷判分并生成诊断报告。
	 *
	 * @param request 交卷请求
	 * @return 诊断报告
	 */
	DetectReportView submit(EnglishUnitPaperSubmitRequest request);

	/**
	 * 生成学习诊断卷：D1→D3 三档各 5 题，跨单元抽取知识点。
	 *
	 * @param request 诊断组卷请求
	 * @return 分档诊断卷（剥离答案）
	 */
	EnglishDiagnosePaperView diagnosePaper(EnglishDiagnoseRequest request);

	/**
	 * 诊断卷交卷：判分、生成家长向报告并落诊断记录（供趋势追踪）。
	 *
	 * @param request 交卷请求
	 * @return 诊断报告（含学习趋势）
	 */
	DetectReportView diagnoseSubmit(EnglishDiagnoseSubmitRequest request);

	/**
	 * 英语知识点检测组卷：单词/句式/语法 + 可选完形整篇。
	 *
	 * @param request 组卷请求
	 * @return 检测卷（剥离答案）
	 */
	EnglishDetectPaperView detectPaper(EnglishDetectRequest request);

	/**
	 * 英语知识点检测交卷：判分并生成检测报告（不入练习记录，不影响学习进度）。
	 *
	 * @param request 交卷请求
	 * @return 检测报告
	 */
	DetectReportView detectSubmit(EnglishDetectSubmitRequest request);

}
