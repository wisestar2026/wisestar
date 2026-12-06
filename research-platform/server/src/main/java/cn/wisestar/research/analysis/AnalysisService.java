package cn.wisestar.research.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.wisestar.research.analysis.dto.KeyQuestionView;
import cn.wisestar.research.analysis.dto.KnowledgeStat;
import cn.wisestar.research.analysis.dto.LessonMatch;
import cn.wisestar.research.analysis.dto.TypeStat;
import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.card.ResearchLessonCard;
import cn.wisestar.research.card.ResearchLessonCardMapper;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.exam.ExamService;
import cn.wisestar.research.exam.ExamStatus;
import cn.wisestar.research.exam.ResearchExamPaper;
import cn.wisestar.research.exam.ResearchExamPaperMapper;
import cn.wisestar.research.exam.ResearchExamQuestion;
import cn.wisestar.research.exam.ResearchExamQuestionMapper;
import cn.wisestar.research.exam.dto.KpRef;
import cn.wisestar.research.lesson.ResearchLesson;
import cn.wisestar.research.lesson.ResearchLessonMapper;
import cn.wisestar.research.plan.PlanService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnalysisService {

	private static final TypeReference<List<KpRef>> KP_REF_TYPE = new TypeReference<>() {
	};

	private final ResearchExamPaperMapper paperMapper;

	private final ResearchExamQuestionMapper questionMapper;

	private final ResearchLessonMapper lessonMapper;

	private final ResearchLessonCardMapper cardMapper;

	private final ExamService examService;

	private final PlanService planService;

	private final ObjectMapper objectMapper;

	public List<KnowledgeStat> knowledge(String semester, String grade, String subject, List<String> paperIds) {
		PaperScope scope = loadScope(semester, grade, subject, paperIds);
		if (scope.questions().isEmpty()) {
			return new ArrayList<>();
		}
		Map<String, KpAgg> stats = new HashMap<>();
		BigDecimal total = BigDecimal.ZERO;
		for (ResearchExamQuestion question : scope.questions()) {
			BigDecimal score = nullSafe(question.getScore());
			total = total.add(score);
			for (KpRef ref : parseKpRefs(question.getKpRefs())) {
				if (!StringUtils.hasText(ref.name())) {
					continue;
				}
				String key = StringUtils.hasText(ref.id()) ? ref.id() : ref.name();
				KpAgg agg = stats.computeIfAbsent(key, k -> new KpAgg(key, ref.name()));
				agg.count++;
				agg.score = agg.score.add(score);
			}
		}
		BigDecimal denominator = total;
		return stats.values().stream()
				.sorted((a, b) -> {
					int byScore = b.score.compareTo(a.score);
					return byScore != 0 ? byScore : Integer.compare(b.count, a.count);
				})
				.map(agg -> new KnowledgeStat(agg.id, agg.name, agg.count, agg.score,
						denominator.signum() == 0 ? 0d
								: agg.score.multiply(BigDecimal.valueOf(100))
										.divide(denominator, 1, RoundingMode.HALF_UP).doubleValue()))
				.toList();
	}

	public List<TypeStat> types(String semester, String grade, String subject, List<String> paperIds) {
		PaperScope scope = loadScope(semester, grade, subject, paperIds);
		Map<String, TypeAgg> stats = new HashMap<>();
		for (ResearchExamQuestion question : scope.questions()) {
			String type = StringUtils.hasText(question.getType()) ? question.getType() : "未分类";
			TypeAgg agg = stats.computeIfAbsent(type, TypeAgg::new);
			agg.count++;
			agg.score = agg.score.add(nullSafe(question.getScore()));
		}
		return stats.values().stream()
				.sorted((a, b) -> {
					int byScore = b.score.compareTo(a.score);
					return byScore != 0 ? byScore : Integer.compare(b.count, a.count);
				})
				.map(agg -> new TypeStat(agg.type, agg.count, agg.score))
				.toList();
	}

	public List<KeyQuestionView> keyQuestions(String semester, String grade, String subject,
			List<String> paperIds) {
		PaperScope scope = loadScope(semester, grade, subject, paperIds);
		Map<String, String> paperNames = scope.papers().stream()
				.collect(Collectors.toMap(ResearchExamPaper::getId, ResearchExamPaper::getName));
		return scope.questions().stream()
				.filter(q -> q.getIsKey() != null && q.getIsKey() == 1)
				.map(q -> new KeyQuestionView(q.getPaperId(), paperNames.get(q.getPaperId()), q.getNo(), q.getType(),
						nullSafe(q.getScore()),
						parseKpRefs(q.getKpRefs()).stream().map(KpRef::name).filter(StringUtils::hasText).toList()))
				.toList();
	}

	public List<LessonMatch> lessonMatches(String paperId, String planId) {
		ResearchExamPaper paper = examService.requireAccessible(paperId);
		if (!ExamStatus.ARCHIVED.equals(paper.getStatus())) {
			throw new BizException(HttpStatus.BAD_REQUEST, "只有已归档真题可以做课次匹配");
		}
		planService.requireAccessible(planId);
		Set<String> kpNames = new LinkedHashSet<>();
		for (ResearchExamQuestion question : scopeQuestions(List.of(paperId))) {
			parseKpRefs(question.getKpRefs()).stream()
					.map(KpRef::name)
					.filter(StringUtils::hasText)
					.forEach(kpNames::add);
		}
		if (kpNames.isEmpty()) {
			return new ArrayList<>();
		}
		List<ResearchLesson> lessons = lessonMapper.selectList(Wrappers.<ResearchLesson>lambdaQuery()
				.eq(ResearchLesson::getPlanId, planId).orderByAsc(ResearchLesson::getSeq));
		if (lessons.isEmpty()) {
			return new ArrayList<>();
		}
		List<String> lessonIds = lessons.stream().map(ResearchLesson::getId).toList();
		List<ResearchLessonCard> cards = cardMapper.selectList(Wrappers.<ResearchLessonCard>lambdaQuery()
				.in(ResearchLessonCard::getLessonId, lessonIds));
		Map<String, StringBuilder> textByLesson = new HashMap<>();
		for (ResearchLessonCard card : cards) {
			textByLesson.computeIfAbsent(card.getLessonId(), k -> new StringBuilder())
					.append(' ').append(nullSafe(card.getName()))
					.append(' ').append(nullSafe(card.getPreAssess()))
					.append(' ').append(nullSafe(card.getObjectives()))
					.append(' ').append(nullSafe(card.getQuestionTypes()))
					.append(' ').append(nullSafe(card.getStrategies()));
		}
		List<LessonMatch> matches = new ArrayList<>();
		for (ResearchLesson lesson : lessons) {
			String text = nullSafe(lesson.getTitle()) + ' ' + nullSafe(lesson.getSubjectRef())
					+ textByLesson.getOrDefault(lesson.getId(), new StringBuilder());
			List<String> matched = kpNames.stream().filter(text::contains).toList();
			if (!matched.isEmpty()) {
				matches.add(new LessonMatch(lesson.getId(), lesson.getSeq(), lesson.getTitle(), matched,
						matched.size()));
			}
		}
		return matches.stream()
				.sorted((a, b) -> {
					int byCount = Integer.compare(b.matchCount(), a.matchCount());
					return byCount != 0 ? byCount : Integer.compare(a.seq(), b.seq());
				})
				.limit(10)
				.toList();
	}

	private PaperScope loadScope(String semester, String grade, String subject, List<String> paperIds) {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchExamPaper> wrapper = Wrappers.lambdaQuery();
		wrapper.eq(ResearchExamPaper::getStatus, ExamStatus.ARCHIVED)
				.eq(!user.role().seesAllData(), ResearchExamPaper::getCreateBy, user.id())
				.eq(StringUtils.hasText(semester), ResearchExamPaper::getSemester, semester)
				.eq(StringUtils.hasText(grade), ResearchExamPaper::getGrade, grade)
				.eq(StringUtils.hasText(subject), ResearchExamPaper::getSubject, subject)
				.in(paperIds != null && !paperIds.isEmpty(), ResearchExamPaper::getId, paperIds)
				.orderByDesc(ResearchExamPaper::getUpdateAt);
		List<ResearchExamPaper> papers = paperMapper.selectList(wrapper);
		List<String> ids = papers.stream().map(ResearchExamPaper::getId).toList();
		return new PaperScope(papers, ids.isEmpty() ? new ArrayList<>() : scopeQuestions(ids));
	}

	private List<ResearchExamQuestion> scopeQuestions(List<String> paperIds) {
		return questionMapper.selectList(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.in(ResearchExamQuestion::getPaperId, paperIds)
				.orderByAsc(ResearchExamQuestion::getPaperId).orderByAsc(ResearchExamQuestion::getSortNo));
	}

	private List<KpRef> parseKpRefs(String json) {
		if (!StringUtils.hasText(json)) {
			return new ArrayList<>();
		}
		try {
			return objectMapper.readValue(json, KP_REF_TYPE);
		}
		catch (Exception e) {
			return new ArrayList<>();
		}
	}

	private BigDecimal nullSafe(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

	private String nullSafe(String value) {
		return value == null ? "" : value;
	}

	private record PaperScope(List<ResearchExamPaper> papers, List<ResearchExamQuestion> questions) {
	}

	private static final class KpAgg {

		private final String id;

		private final String name;

		private int count;

		private BigDecimal score = BigDecimal.ZERO;

		private KpAgg(String id, String name) {
			this.id = id;
			this.name = name;
		}

	}

	private static final class TypeAgg {

		private final String type;

		private int count;

		private BigDecimal score = BigDecimal.ZERO;

		private TypeAgg(String type) {
			this.type = type;
		}

	}

}
