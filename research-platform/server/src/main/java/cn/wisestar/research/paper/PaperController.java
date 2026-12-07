package cn.wisestar.research.paper;

import java.util.List;

import javax.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.common.R;
import cn.wisestar.research.paper.dto.PaperDetailView;
import cn.wisestar.research.paper.dto.PaperFromTemplateRequest;
import cn.wisestar.research.paper.dto.PaperItemRequest;
import cn.wisestar.research.paper.dto.PaperItemUpdateRequest;
import cn.wisestar.research.paper.dto.PaperReorderRequest;
import cn.wisestar.research.paper.dto.PaperSaveRequest;
import cn.wisestar.research.paper.dto.PaperView;
import cn.wisestar.research.paper.dto.QuestionBankView;
import cn.wisestar.research.paper.dto.TemplateSaveRequest;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/papers")
@RequiredArgsConstructor
public class PaperController {

	private final PaperService paperService;

	@GetMapping
	public R<PageResult<PaperView>> list(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String keyword,
			@RequestParam(defaultValue = "false") boolean template) {
		return R.ok(paperService.list(current, pageSize, semester, grade, subject, keyword, template));
	}

	@GetMapping("/templates")
	public R<PageResult<PaperView>> templates(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String grade,
			@RequestParam(required = false) String subject, @RequestParam(required = false) String keyword) {
		return R.ok(paperService.templates(current, pageSize, grade, subject, keyword));
	}

	@GetMapping("/question-bank")
	public R<PageResult<QuestionBankView>> questionBank(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String type, @RequestParam(required = false) String difficulty,
			@RequestParam(required = false) String kp, @RequestParam(required = false) String keyword) {
		return R.ok(paperService.searchQuestions(current, pageSize, semester, grade, subject, type, difficulty, kp,
				keyword));
	}

	@GetMapping("/remote-bank")
	public R<PageResult<QuestionBankView>> remoteBank(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String grade,
			@RequestParam(required = false) String subject, @RequestParam(required = false) String type,
			@RequestParam(required = false) String difficulty, @RequestParam(required = false) String kp,
			@RequestParam(required = false) String keyword) {
		return R.ok(paperService.searchRemoteQuestions(current, pageSize, subject, grade, type, difficulty, kp,
				keyword));
	}

	@GetMapping("/{id}")
	public R<PaperDetailView> detail(@PathVariable String id) {
		return R.ok(paperService.detail(id));
	}

	@PostMapping
	public R<PaperDetailView> create(@RequestBody @Valid PaperSaveRequest request) {
		return R.ok(paperService.create(request));
	}

	@PutMapping("/{id}")
	public R<PaperDetailView> update(@PathVariable String id, @RequestBody @Valid PaperSaveRequest request) {
		return R.ok(paperService.update(id, request));
	}

	@DeleteMapping("/{id}")
	public R<Void> delete(@PathVariable String id) {
		paperService.delete(id);
		return R.ok();
	}

	@PostMapping("/{id}/items")
	public R<PaperDetailView> addItems(@PathVariable String id, @RequestBody List<PaperItemRequest> requests) {
		return R.ok(paperService.addItems(id, requests));
	}

	@PutMapping("/{id}/items/{itemId}")
	public R<PaperDetailView> updateItem(@PathVariable String id, @PathVariable String itemId,
			@RequestBody PaperItemUpdateRequest request) {
		return R.ok(paperService.updateItem(id, itemId, request));
	}

	@DeleteMapping("/{id}/items/{itemId}")
	public R<PaperDetailView> deleteItem(@PathVariable String id, @PathVariable String itemId) {
		return R.ok(paperService.deleteItem(id, itemId));
	}

	@PostMapping("/{id}/items/reorder")
	public R<PaperDetailView> reorder(@PathVariable String id, @RequestBody @Valid PaperReorderRequest request) {
		return R.ok(paperService.reorder(id, request));
	}

	@GetMapping("/{id}/preview")
	public R<PaperDetailView> preview(@PathVariable String id,
			@RequestParam(defaultValue = "STUDENT") String view) {
		return R.ok(paperService.preview(id, view));
	}

	@GetMapping(value = "/{id}/print", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
	public String print(@PathVariable String id, @RequestParam(defaultValue = "STUDENT") String view) {
		return paperService.printHtml(id, view);
	}

	@PostMapping("/{id}/save-template")
	public R<PaperView> saveTemplate(@PathVariable String id, @RequestBody @Valid TemplateSaveRequest request) {
		return R.ok(paperService.saveTemplate(id, request.templateName()));
	}

	@PostMapping("/from-template/{templateId}")
	public R<PaperDetailView> createFromTemplate(@PathVariable String templateId,
			@RequestBody @Valid PaperFromTemplateRequest request) {
		return R.ok(paperService.createFromTemplate(templateId, request));
	}

}
