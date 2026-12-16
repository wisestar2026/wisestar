package cn.wisestar.server.api;

import cn.wisestar.server.domain.dto.english.EnglishPaperOptionsView;
import cn.wisestar.server.domain.dto.english.EnglishPaperRequest;
import cn.wisestar.server.domain.dto.english.EnglishPaperStudentView;
import cn.wisestar.server.domain.dto.english.EnglishPaperView;
import cn.wisestar.server.service.EnglishPaperService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 英语错题针对性组卷接口（后台管理端）。
 *
 * <p><b>功能</b>：按学员汇总英语练习错题并生成可打印试卷；阅读理解和完形填空
 * 按整篇文章输出，避免把同一篇短文的题目拆散。</p>
 *
 * <p><b>权限</b>：复用 {@code template:list}（与英语单元练习卷一致）。</p>
 *
 * @author wisestar
 * @date 2026/12/07
 */
@RestController
@RequestMapping("${api.prefix}/english/paper")
@RequiredArgsConstructor
public class EnglishPaperApi {

	private final EnglishPaperService englishPaperService;

	/**
	 * 按学号/姓名搜索学员。
	 *
	 * <p><b>HTTP 方法 + 完整路径</b>：GET ${api.prefix}/english/paper/students?keyword=。</p>
	 */
	@GetMapping("/students")
	@PreAuthorize("hasAuthority('template:list')")
	public List<EnglishPaperStudentView> students(@RequestParam(required = false) String keyword) {
		return englishPaperService.searchStudents(keyword);
	}

	/**
	 * 按学员未消灭错题汇总可选题型与单元（单元按错题数从多到少，薄弱优先）。
	 *
	 * <p><b>HTTP 方法 + 完整路径</b>：GET ${api.prefix}/english/paper/student-options?studentId=。</p>
	 */
	@GetMapping("/student-options")
	@PreAuthorize("hasAuthority('template:list')")
	public EnglishPaperOptionsView studentOptions(@RequestParam String studentId) {
		return englishPaperService.studentOptions(studentId);
	}

	/**
	 * 按学员错题生成针对性试卷。
	 *
	 * <p><b>HTTP 方法 + 完整路径</b>：POST ${api.prefix}/english/paper/wrong。</p>
	 */
	@PostMapping("/wrong")
	@PreAuthorize("hasAuthority('template:list')")
	public EnglishPaperView wrong(@RequestBody EnglishPaperRequest request) {
		return englishPaperService.generateWrongPaper(request);
	}

}
