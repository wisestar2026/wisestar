package cn.wisestar.server.api;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudAdminView;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudQuery;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudSaveRequest;
import cn.wisestar.server.service.EnglishReadAloudService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 英语课文跟读后台管理接口。
 *
 * <p>复用 {@code english:word:ai} 权限；学员端读取走
 * {@code /english/student/read-aloud}，两者互不影响。</p>
 *
 * @author wisestar
 * @date 2026/12/08
 */
@RestController
@RequestMapping("${api.prefix}/english/read-aloud")
@RequiredArgsConstructor
public class EnglishReadAloudApi {

	private final EnglishReadAloudService readAloudService;

	/**
	 * 课文跟读分页列表。
	 */
	@GetMapping("/list")
	@PreAuthorize("hasAuthority('english:word:ai')")
	public PaginationResponse<EnglishReadAloudAdminView> list(EnglishReadAloudQuery query) {
		return readAloudService.listPassages(query);
	}

	/**
	 * 课文跟读详情（含逐句 JSON）。
	 */
	@GetMapping("/detail")
	@PreAuthorize("hasAuthority('english:word:ai')")
	public EnglishReadAloudAdminView detail(@RequestParam String id) {
		return readAloudService.getPassage(id);
	}

	/**
	 * 新增/更新课文跟读。
	 */
	@PostMapping("/save")
	@PreAuthorize("hasAuthority('english:word:ai')")
	public EnglishReadAloudAdminView save(@RequestBody EnglishReadAloudSaveRequest request) {
		return readAloudService.savePassage(request);
	}

	/**
	 * 删除课文跟读。
	 */
	@PostMapping("/delete")
	@PreAuthorize("hasAuthority('english:word:ai')")
	public void delete(@RequestParam String id) {
		readAloudService.deletePassage(id);
	}

}
