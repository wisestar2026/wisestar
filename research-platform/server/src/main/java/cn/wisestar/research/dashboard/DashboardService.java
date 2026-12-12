package cn.wisestar.research.dashboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.dashboard.dto.DashboardOverview;
import cn.wisestar.research.dashboard.dto.DashboardOverview.CourseNode;
import cn.wisestar.research.dashboard.dto.DashboardOverview.LessonNode;
import cn.wisestar.research.dashboard.dto.DashboardOverview.SubjectGroup;
import cn.wisestar.research.lesson.LessonStatus;
import cn.wisestar.research.lesson.ResearchLesson;
import cn.wisestar.research.lesson.ResearchLessonMapper;
import cn.wisestar.research.plan.PlanStatus;
import cn.wisestar.research.plan.ResearchPlan;
import cn.wisestar.research.plan.ResearchPlanMapper;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DashboardService {

	private final ResearchPlanMapper planMapper;

	private final ResearchLessonMapper lessonMapper;

	public DashboardOverview overview() {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchPlan> wrapper = Wrappers.lambdaQuery();
		if (!user.role().seesAllData()) {
			wrapper.eq(ResearchPlan::getCreateBy, user.id());
		}
		wrapper.orderByAsc(ResearchPlan::getSubject)
				.orderByAsc(ResearchPlan::getGrade)
				.orderByDesc(ResearchPlan::getUpdateAt);
		List<ResearchPlan> plans = planMapper.selectList(wrapper);

		Map<String, List<ResearchLesson>> lessonsByPlan = new LinkedHashMap<>();
		if (!plans.isEmpty()) {
			List<String> planIds = plans.stream().map(ResearchPlan::getId).toList();
			List<ResearchLesson> lessons = lessonMapper.selectList(Wrappers.<ResearchLesson>lambdaQuery()
					.in(ResearchLesson::getPlanId, planIds)
					.orderByAsc(ResearchLesson::getPlanId)
					.orderByAsc(ResearchLesson::getSeq));
			lessonsByPlan = lessons.stream().collect(Collectors.groupingBy(ResearchLesson::getPlanId));
		}

		Map<String, List<ResearchPlan>> bySubject = new LinkedHashMap<>();
		for (ResearchPlan plan : plans) {
			bySubject.computeIfAbsent(plan.getSubject(), key -> new ArrayList<>()).add(plan);
		}

		List<SubjectGroup> subjects = new ArrayList<>();
		int courseCount = 0;
		int lessonCount = 0;
		int publishedCourseCount = 0;
		for (Map.Entry<String, List<ResearchPlan>> entry : bySubject.entrySet()) {
			List<CourseNode> courses = new ArrayList<>();
			int subjectLessons = 0;
			for (ResearchPlan plan : entry.getValue()) {
				List<LessonNode> lessonNodes = lessonsByPlan.getOrDefault(plan.getId(), List.of())
						.stream()
						.map(this::toLessonNode)
						.toList();
				courses.add(new CourseNode(plan.getId(), plan.getTitle(), plan.getSemester(), plan.getGrade(),
						plan.getClassType(), plan.getClassHours(), plan.getStatus(),
						PlanStatus.name(plan.getStatus()), plan.getOwnerName(), plan.getGoal(), plan.getOutline(),
						lessonNodes.size(), lessonNodes));
				subjectLessons += lessonNodes.size();
				courseCount++;
				lessonCount += lessonNodes.size();
				if (PlanStatus.APPROVED.equals(plan.getStatus())) {
					publishedCourseCount++;
				}
			}
			subjects.add(new SubjectGroup(entry.getKey(), courses.size(), subjectLessons, courses));
		}

		return new DashboardOverview(subjects.size(), courseCount, lessonCount, publishedCourseCount, subjects);
	}

	private LessonNode toLessonNode(ResearchLesson lesson) {
		String summary = StringUtils.hasText(lesson.getTotalGoal()) ? lesson.getTotalGoal()
				: (StringUtils.hasText(lesson.getBoardOutline()) ? lesson.getBoardOutline() : "");
		return new LessonNode(lesson.getSeq(), lesson.getTitle(), lesson.getStatus(),
				LessonStatus.name(lesson.getStatus()), lesson.getSubjectRef(), lesson.getTotalGoal(),
				lesson.getBoardOutline(), summary);
	}

}
