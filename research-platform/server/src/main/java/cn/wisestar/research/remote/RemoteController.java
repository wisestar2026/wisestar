package cn.wisestar.research.remote;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.common.R;
import cn.wisestar.research.remote.dto.RemoteChapterView;
import cn.wisestar.research.remote.dto.RemoteKnowledgePointView;
import cn.wisestar.research.remote.dto.RemotePageView;
import cn.wisestar.research.remote.dto.RemoteQuestionView;
import cn.wisestar.research.remote.dto.RemoteSectionView;
import cn.wisestar.research.remote.dto.RemoteSubjectView;
import lombok.RequiredArgsConstructor;

/**
 * 远端只读接口：教材树与题库检索（代理 AI 自习室 OpenAPI）。
 *
 * <p>只读、不落库；远端不可用时返回 503，前端提示后本地功能继续可用。</p>
 */
@RestController
@RequestMapping("/remote")
@RequiredArgsConstructor
public class RemoteController {

	private final RemoteResearchClient remoteClient;

	@GetMapping("/subjects")
	public R<List<RemoteSubjectView>> subjects() {
		return R.ok(remoteClient.subjects());
	}

	@GetMapping("/chapters")
	public R<List<RemoteChapterView>> chapters(@RequestParam(required = false) String subjectId,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String term) {
		return R.ok(remoteClient.chapters(subjectId, grade, term));
	}

	@GetMapping("/sections")
	public R<List<RemoteSectionView>> sections(@RequestParam(required = false) String chapterId,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String term) {
		return R.ok(remoteClient.sections(chapterId, grade, term));
	}

	@GetMapping("/knowledge-points")
	public R<List<RemoteKnowledgePointView>> knowledgePoints(@RequestParam(required = false) String sectionId,
			@RequestParam(required = false) String chapterId, @RequestParam(required = false) String subjectId,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String term) {
		return R.ok(remoteClient.knowledgePoints(sectionId, chapterId, subjectId, grade, term));
	}

	@GetMapping("/questions")
	public R<RemotePageView<RemoteQuestionView>> questions(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String type,
			@RequestParam(required = false) String difficulty, @RequestParam(required = false) String knowledgePoint,
			@RequestParam(required = false) String keyword) {
		return R.ok(remoteClient.searchQuestions(current, pageSize, subject, grade, type, difficulty, knowledgePoint,
				keyword));
	}

	@GetMapping("/questions/{id}")
	public R<RemoteQuestionView> question(@PathVariable String id) {
		return R.ok(remoteClient.question(id));
	}

}
