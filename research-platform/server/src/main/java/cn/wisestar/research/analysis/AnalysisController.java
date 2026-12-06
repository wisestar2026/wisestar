package cn.wisestar.research.analysis;

import java.util.Arrays;
import java.util.List;

import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.analysis.dto.KeyQuestionView;
import cn.wisestar.research.analysis.dto.KnowledgeStat;
import cn.wisestar.research.analysis.dto.LessonMatch;
import cn.wisestar.research.analysis.dto.TypeStat;
import cn.wisestar.research.common.R;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/analysis")
@RequiredArgsConstructor
public class AnalysisController {

	private final AnalysisService analysisService;

	@GetMapping("/knowledge")
	public R<List<KnowledgeStat>> knowledge(@RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String paperIds) {
		return R.ok(analysisService.knowledge(semester, grade, subject, splitIds(paperIds)));
	}

	@GetMapping("/types")
	public R<List<TypeStat>> types(@RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String paperIds) {
		return R.ok(analysisService.types(semester, grade, subject, splitIds(paperIds)));
	}

	@GetMapping("/key-questions")
	public R<List<KeyQuestionView>> keyQuestions(@RequestParam(required = false) String semester,
			@RequestParam(required = false) String grade, @RequestParam(required = false) String subject,
			@RequestParam(required = false) String paperIds) {
		return R.ok(analysisService.keyQuestions(semester, grade, subject, splitIds(paperIds)));
	}

	@GetMapping("/lesson-matches")
	public R<List<LessonMatch>> lessonMatches(@RequestParam String paperId, @RequestParam String planId) {
		return R.ok(analysisService.lessonMatches(paperId, planId));
	}

	private List<String> splitIds(String paperIds) {
		if (!StringUtils.hasText(paperIds)) {
			return List.of();
		}
		return Arrays.stream(paperIds.split(",")).map(String::trim).filter(StringUtils::hasText).toList();
	}

}
