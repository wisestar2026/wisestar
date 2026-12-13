package cn.wisestar.research.lesson;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.card.ResearchLessonCard;
import cn.wisestar.research.card.ResearchLessonCardMapper;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.flow.FlowLogService;
import cn.wisestar.research.flow.ResearchFlowLog;
import cn.wisestar.research.lesson.dto.LessonKnowledgeRef;
import cn.wisestar.research.lesson.dto.LessonReorderRequest;
import cn.wisestar.research.lesson.dto.LessonReviewRequest;
import cn.wisestar.research.lesson.dto.LessonSaveRequest;
import cn.wisestar.research.lesson.dto.LessonView;
import cn.wisestar.research.plan.PlanStatus;
import cn.wisestar.research.plan.PlanService;
import cn.wisestar.research.plan.ResearchPlan;
import cn.wisestar.research.resource.ResourceService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LessonService {

	public static final int MAX_LESSONS = 20;

	private static final String BIZ_TYPE = "LESSON";

	private final ResearchLessonMapper lessonMapper;

	private final ResearchLessonCardMapper cardMapper;

	private final ResearchLessonKnowledgeMapper knowledgeMapper;

	private final PlanService planService;

	private final FlowLogService flowLogService;

	private final ResourceService resourceService;

	public PageResult<LessonView> list(String planId, long current, long pageSize, String status, String keyword) {
		planService.requireAccessible(planId);
		LambdaQueryWrapper<ResearchLesson> wrapper = Wrappers.lambdaQuery();
		wrapper.eq(ResearchLesson::getPlanId, planId)
				.eq(StringUtils.hasText(status), ResearchLesson::getStatus, status)
				.like(StringUtils.hasText(keyword), ResearchLesson::getTitle, keyword)
				.orderByAsc(ResearchLesson::getSeq);
		Page<ResearchLesson> page = lessonMapper.selectPage(new Page<>(current, pageSize), wrapper);
		return new PageResult<>(page.getTotal(), page.getRecords().stream().map(this::toView).toList(),
				page.getCurrent(), page.getSize());
	}

	public LessonView detail(String id) {
		return toView(requireAccessible(id));
	}

	public ResearchLesson requireAccessible(String id) {
		ResearchLesson lesson = lessonMapper.selectById(id);
		if (lesson == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "课次不存在或已删除");
		}
		// 通过所属方案做数据权限校验：老师仅能访问本人方案的课次
		planService.requireAccessible(lesson.getPlanId());
		return lesson;
	}

	public ResearchLesson requireEditable(String id) {
		ResearchLesson lesson = requireAccessible(id);
		ResearchPlan plan = planService.requireAccessible(lesson.getPlanId());
		if (!PlanStatus.APPROVED.equals(plan.getStatus())) {
			throw new BizException("方案尚未发布，不能维护课次");
		}
		if (LessonStatus.PENDING.equals(lesson.getStatus())) {
			throw new BizException("课次正在审核，请先撤回后再修改");
		}
		return lesson;
	}

	public void revertToDraftIfFinal(ResearchLesson lesson) {
		if (LessonStatus.FINAL.equals(lesson.getStatus())) {
			CurrentUser user = UserContext.require();
			lesson.setStatus(LessonStatus.DRAFT);
			lessonMapper.updateById(lesson);
			flowLogService.record(BIZ_TYPE, lesson.getId(), "REOPEN", LessonStatus.FINAL, LessonStatus.DRAFT, user,
					"定稿后修改，需重新提交审核");
		}
	}

	@Transactional
	public LessonView create(String planId, LessonSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchPlan plan = planService.requireAccessible(planId);
		if (!PlanStatus.APPROVED.equals(plan.getStatus())) {
			throw new BizException("方案尚未发布，不能新增课次");
		}
		long count = lessonMapper.selectCount(Wrappers.<ResearchLesson>lambdaQuery()
				.eq(ResearchLesson::getPlanId, planId));
		if (count >= MAX_LESSONS) {
			throw new BizException(HttpStatus.CONFLICT, "单个方案最多 20 节课次");
		}
		ResearchLesson lesson = new ResearchLesson();
		lesson.setPlanId(planId);
		lesson.setSeq(nextSeq(planId));
		lesson.setStatus(LessonStatus.DRAFT);
		apply(lesson, request);
		lessonMapper.insert(lesson);
		resourceService.replaceLessonRefs(lesson.getId(), request.resourceIds());
		replaceLessonKnowledge(lesson.getId(), request.knowledgeRefs());
		flowLogService.record(BIZ_TYPE, lesson.getId(), "CREATE", null, LessonStatus.DRAFT, user, null);
		return toView(lesson);
	}

	@Transactional
	public LessonView update(String id, LessonSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchLesson lesson = requireEditable(id);
		boolean wasFinal = LessonStatus.FINAL.equals(lesson.getStatus());
		apply(lesson, request);
		lessonMapper.updateById(lesson);
		resourceService.replaceLessonRefs(id, request.resourceIds());
		replaceLessonKnowledge(id, request.knowledgeRefs());
		flowLogService.record(BIZ_TYPE, id, "UPDATE", lesson.getStatus(), lesson.getStatus(), user, null);
		if (wasFinal) {
			revertToDraftIfFinal(lesson);
		}
		return toView(lessonMapper.selectById(id));
	}

	@Transactional
	public void delete(String id) {
		CurrentUser user = UserContext.require();
		ResearchLesson lesson = requireEditable(id);
		lessonMapper.deleteById(id);
		resourceService.deleteLessonRefs(id);
		knowledgeMapper.delete(Wrappers.<ResearchLessonKnowledge>lambdaQuery()
				.eq(ResearchLessonKnowledge::getLessonId, id));
		resequence(lesson.getPlanId());
		flowLogService.record(BIZ_TYPE, id, "DELETE", lesson.getStatus(), null, user, null);
	}

	@Transactional
	public void reorder(LessonReorderRequest request) {
		ResearchPlan plan = planService.requireAccessible(request.planId());
		if (!PlanStatus.APPROVED.equals(plan.getStatus())) {
			throw new BizException("方案尚未发布，不能调整课次顺序");
		}
		List<ResearchLesson> existing = activeLessons(request.planId());
		List<String> existingIds = existing.stream().map(ResearchLesson::getId).toList();
		if (existingIds.size() != request.ids().size()
				|| !new HashSet<>(existingIds).equals(new HashSet<>(request.ids()))) {
			throw new BizException("课次列表已变化，请刷新后重试");
		}
		Map<String, ResearchLesson> byId = existing.stream()
				.collect(Collectors.toMap(ResearchLesson::getId, lesson -> lesson));
		for (int i = 0; i < request.ids().size(); i++) {
			ResearchLesson lesson = byId.get(request.ids().get(i));
			lesson.setSeq(i + 1);
			lessonMapper.updateById(lesson);
		}
	}

	@Transactional
	public LessonView submit(String id) {
		CurrentUser user = UserContext.require();
		ResearchLesson lesson = requireEditable(id);
		if (!LessonStatus.DRAFT.equals(lesson.getStatus())) {
			throw new BizException("只有草稿课次可以提交审核");
		}
		lesson.setStatus(LessonStatus.PENDING);
		lesson.setSubmitBy(user.name());
		lesson.setSubmitAt(LocalDateTime.now());
		lesson.setReviewRemark(null);
		lessonMapper.updateById(lesson);
		flowLogService.record(BIZ_TYPE, id, "SUBMIT", LessonStatus.DRAFT, LessonStatus.PENDING, user, null);
		return toView(lesson);
	}

	@Transactional
	public LessonView review(String id, LessonReviewRequest request) {
		CurrentUser user = UserContext.require();
		if (!user.role().canReview()) {
			throw new BizException(HttpStatus.FORBIDDEN, "只有教学主管可以审核课次");
		}
		ResearchLesson lesson = requireAccessible(id);
		if (!LessonStatus.PENDING.equals(lesson.getStatus())) {
			throw new BizException("只有待审核课次可以审核");
		}
		if (!request.approve() && !StringUtils.hasText(request.remark())) {
			throw new BizException("驳回时必须填写审核意见");
		}
		if (request.approve()) {
			lesson.setStatus(LessonStatus.FINAL);
			lesson.setApproveBy(user.name());
			lesson.setApproveAt(LocalDateTime.now());
			lesson.setReviewRemark(request.remark());
			lessonMapper.updateById(lesson);
			flowLogService.record(BIZ_TYPE, id, "APPROVE", LessonStatus.PENDING, LessonStatus.FINAL, user,
					request.remark());
		}
		else {
			lesson.setStatus(LessonStatus.DRAFT);
			lesson.setReviewRemark(request.remark());
			lesson.setApproveBy(user.name());
			lesson.setApproveAt(LocalDateTime.now());
			lessonMapper.updateById(lesson);
			flowLogService.record(BIZ_TYPE, id, "REJECT", LessonStatus.PENDING, LessonStatus.DRAFT, user,
					request.remark());
		}
		return toView(lesson);
	}

	@Transactional
	public LessonView withdraw(String id) {
		CurrentUser user = UserContext.require();
		ResearchLesson lesson = requireAccessible(id);
		if (!LessonStatus.PENDING.equals(lesson.getStatus())) {
			throw new BizException("只有待审核课次可以撤回");
		}
		lesson.setStatus(LessonStatus.DRAFT);
		lesson.setSubmitBy(null);
		lesson.setSubmitAt(null);
		lessonMapper.updateById(lesson);
		flowLogService.record(BIZ_TYPE, id, "WITHDRAW", LessonStatus.PENDING, LessonStatus.DRAFT, user, null);
		return toView(lesson);
	}

	public List<ResearchFlowLog> logs(String id) {
		requireAccessible(id);
		return flowLogService.list(BIZ_TYPE, id);
	}

	private List<ResearchLesson> activeLessons(String planId) {
		return lessonMapper.selectList(Wrappers.<ResearchLesson>lambdaQuery()
				.eq(ResearchLesson::getPlanId, planId).orderByAsc(ResearchLesson::getSeq));
	}

	private int nextSeq(String planId) {
		List<ResearchLesson> list = lessonMapper.selectList(Wrappers.<ResearchLesson>lambdaQuery()
				.eq(ResearchLesson::getPlanId, planId).orderByDesc(ResearchLesson::getSeq));
		return list.isEmpty() ? 1 : list.get(0).getSeq() + 1;
	}

	private void resequence(String planId) {
		List<ResearchLesson> list = activeLessons(planId);
		for (int i = 0; i < list.size(); i++) {
			ResearchLesson lesson = list.get(i);
			if (!Integer.valueOf(i + 1).equals(lesson.getSeq())) {
				lesson.setSeq(i + 1);
				lessonMapper.updateById(lesson);
			}
		}
	}

	private void apply(ResearchLesson lesson, LessonSaveRequest request) {
		lesson.setTitle(request.title().trim());
		lesson.setTotalGoal(request.totalGoal());
		lesson.setSubjectRef(request.subjectRef());
		lesson.setBoardOutline(request.boardOutline());
		lesson.setAttachments(request.attachments());
		lesson.setHomework(request.homework());
	}

	private LessonView toView(ResearchLesson lesson) {
		long total = cardMapper.selectCount(Wrappers.<ResearchLessonCard>lambdaQuery()
				.eq(ResearchLessonCard::getLessonId, lesson.getId()));
		long done = cardMapper.selectCount(Wrappers.<ResearchLessonCard>lambdaQuery()
				.eq(ResearchLessonCard::getLessonId, lesson.getId()).eq(ResearchLessonCard::getCompleted, 1));
		List<LessonKnowledgeRef> knowledgeRefs = knowledgeMapper.selectList(Wrappers
				.<ResearchLessonKnowledge>lambdaQuery()
				.eq(ResearchLessonKnowledge::getLessonId, lesson.getId())
				.orderByAsc(ResearchLessonKnowledge::getSortNo))
				.stream()
				.map(item -> new LessonKnowledgeRef(item.getChapterId(), item.getChapterName(), item.getSectionId(),
						item.getSectionName(), item.getKnowledgePointId(), item.getKnowledgePointName(),
						item.getSubjectName()))
				.toList();
		return LessonView.of(lesson, (int) total, (int) done, resourceService.resolveRefs(lesson.getId()),
				knowledgeRefs);
	}

	private void replaceLessonKnowledge(String lessonId, List<LessonKnowledgeRef> refs) {
		knowledgeMapper.delete(Wrappers.<ResearchLessonKnowledge>lambdaQuery()
				.eq(ResearchLessonKnowledge::getLessonId, lessonId));
		if (refs == null || refs.isEmpty()) {
			return;
		}
		Set<String> seen = new HashSet<>();
		int sort = 1;
		for (LessonKnowledgeRef ref : refs) {
			if (ref == null || !StringUtils.hasText(ref.knowledgePointId())
					|| !StringUtils.hasText(ref.knowledgePointName()) || !seen.add(ref.knowledgePointId().trim())) {
				continue;
			}
			ResearchLessonKnowledge item = new ResearchLessonKnowledge();
			item.setLessonId(lessonId);
			item.setChapterId(trimTo(ref.chapterId(), 64));
			item.setChapterName(trimTo(ref.chapterName(), 200));
			item.setSectionId(trimTo(ref.sectionId(), 64));
			item.setSectionName(trimTo(ref.sectionName(), 200));
			item.setKnowledgePointId(trimTo(ref.knowledgePointId(), 64));
			item.setKnowledgePointName(trimTo(ref.knowledgePointName(), 200));
			item.setSubjectName(trimTo(ref.subjectName(), 64));
			item.setSortNo(sort++);
			knowledgeMapper.insert(item);
		}
	}

	private static String trimTo(String value, int max) {
		if (!StringUtils.hasText(value)) {
			return null;
		}
		String text = value.trim();
		return text.length() <= max ? text : text.substring(0, max);
	}

}
