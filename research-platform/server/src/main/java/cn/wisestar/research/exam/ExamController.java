package cn.wisestar.research.exam;

import java.util.List;

import javax.validation.Valid;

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
import cn.wisestar.research.exam.dto.ExamBindPlanRequest;
import cn.wisestar.research.exam.dto.ExamDetailView;
import cn.wisestar.research.exam.dto.ExamPaperView;
import cn.wisestar.research.exam.dto.ExamQuestionSaveRequest;
import cn.wisestar.research.exam.dto.ExamQuestionView;
import cn.wisestar.research.exam.dto.ExamReviewRequest;
import cn.wisestar.research.exam.dto.ExamSaveRequest;
import cn.wisestar.research.flow.ResearchFlowLog;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/exams")
@RequiredArgsConstructor
public class ExamController {

	private final ExamService examService;

	@GetMapping
	public R<PageResult<ExamPaperView>> list(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String status, @RequestParam(required = false) String keyword) {
		return R.ok(examService.list(current, pageSize, semester, grade, subject, status, keyword));
	}

	@GetMapping("/{id}")
	public R<ExamDetailView> detail(@PathVariable String id) {
		return R.ok(examService.detail(id));
	}

	@PostMapping
	public R<ExamPaperView> create(@RequestBody @Valid ExamSaveRequest request) {
		return R.ok(examService.create(request));
	}

	@PutMapping("/{id}")
	public R<ExamPaperView> update(@PathVariable String id, @RequestBody @Valid ExamSaveRequest request) {
		return R.ok(examService.update(id, request));
	}

	@DeleteMapping("/{id}")
	public R<Void> delete(@PathVariable String id) {
		examService.delete(id);
		return R.ok();
	}

	@PostMapping("/{id}/items")
	public R<ExamQuestionView> addQuestion(@PathVariable String id,
			@RequestBody @Valid ExamQuestionSaveRequest request) {
		return R.ok(examService.addQuestion(id, request));
	}

	@PutMapping("/items/{questionId}")
	public R<ExamQuestionView> updateQuestion(@PathVariable String questionId,
			@RequestBody @Valid ExamQuestionSaveRequest request) {
		return R.ok(examService.updateQuestion(questionId, request));
	}

	@DeleteMapping("/items/{questionId}")
	public R<Void> deleteQuestion(@PathVariable String questionId) {
		examService.deleteQuestion(questionId);
		return R.ok();
	}

	@PostMapping("/{id}/submit")
	public R<ExamPaperView> submit(@PathVariable String id) {
		return R.ok(examService.submit(id));
	}

	@PostMapping("/{id}/review")
	public R<ExamPaperView> review(@PathVariable String id, @RequestBody @Valid ExamReviewRequest request) {
		return R.ok(examService.review(id, request));
	}

	@PostMapping("/{id}/bind-plan")
	public R<ExamPaperView> bindPlan(@PathVariable String id, @RequestBody @Valid ExamBindPlanRequest request) {
		return R.ok(examService.bindPlan(id, request.planId()));
	}

	@GetMapping("/{id}/logs")
	public R<List<ResearchFlowLog>> logs(@PathVariable String id) {
		return R.ok(examService.logs(id));
	}

}
