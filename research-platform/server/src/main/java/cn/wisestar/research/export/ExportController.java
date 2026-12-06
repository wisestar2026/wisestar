package cn.wisestar.research.export;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import javax.validation.Valid;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.common.R;
import cn.wisestar.research.export.dto.ExportRequest;
import cn.wisestar.research.export.dto.ExportView;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/exports")
@RequiredArgsConstructor
public class ExportController {

	private final ExportService exportService;

	@GetMapping
	public R<PageResult<ExportView>> list(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String docType) {
		return R.ok(exportService.list(current, pageSize, docType));
	}

	@GetMapping("/{id}")
	public R<ExportView> detail(@PathVariable String id) {
		return R.ok(exportService.detail(id));
	}

	@PostMapping("/teacher")
	public R<ExportView> teacher(@Valid @RequestBody ExportRequest request) {
		return R.ok(exportService.create(withDocType(request, ExportService.TEACHER)));
	}

	@PostMapping("/parent")
	public R<ExportView> parent(@Valid @RequestBody ExportRequest request) {
		return R.ok(exportService.create(withDocType(request, ExportService.PARENT)));
	}

	@GetMapping("/{id}/file")
	public ResponseEntity<byte[]> file(@PathVariable String id) {
		ExportService.DownloadFile file = exportService.download(id);
		String encoded = URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(encoded).build().toString())
				.contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
				.body(file.content());
	}

	private ExportRequest withDocType(ExportRequest request, String docType) {
		return new ExportRequest(request.planId(), request.lessonIds(), docType);
	}

}
