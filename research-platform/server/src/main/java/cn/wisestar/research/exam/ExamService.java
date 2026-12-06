package cn.wisestar.research.exam;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.exam.dto.ExamDetailView;
import cn.wisestar.research.exam.dto.ExamPaperView;
import cn.wisestar.research.exam.dto.ExamQuestionSaveRequest;
import cn.wisestar.research.exam.dto.ExamQuestionView;
import cn.wisestar.research.exam.dto.ExamReviewRequest;
import cn.wisestar.research.exam.dto.ExamSaveRequest;
import cn.wisestar.research.exam.dto.KpRef;
import cn.wisestar.research.flow.FlowLogService;
import cn.wisestar.research.flow.ResearchFlowLog;
import cn.wisestar.research.plan.PlanStatus;
import cn.wisestar.research.plan.PlanService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExamService {

	private static final String BIZ_TYPE = "EXAM";

	private static final TypeReference<List<KpRef>> KP_REF_TYPE = new TypeReference<>() {
	};

	private final ResearchExamPaperMapper paperMapper;

	private final ResearchExamQuestionMapper questionMapper;

	private final PlanService planService;

	private final FlowLogService flowLogService;

	private final ObjectMapper objectMapper;

	public PageResult<ExamPaperView> list(long current, long pageSize, String semester, String grade, String subject,
			String status, String keyword) {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchExamPaper> wrapper = Wrappers.lambdaQuery();
		if (!user.role().seesAllData()) {
			wrapper.eq(ResearchExamPaper::getCreateBy, user.id());
		}
		wrapper.eq(StringUtils.hasText(semester), ResearchExamPaper::getSemester, semester)
				.eq(StringUtils.hasText(grade), ResearchExamPaper::getGrade, grade)
				.eq(StringUtils.hasText(subject), ResearchExamPaper::getSubject, subject)
				.eq(StringUtils.hasText(status), ResearchExamPaper::getStatus, status)
				.and(StringUtils.hasText(keyword),
						w -> w.like(ResearchExamPaper::getName, keyword).or().like(ResearchExamPaper::getSchool, keyword)
								.or().like(ResearchExamPaper::getDistrict, keyword))
				.orderByDesc(ResearchExamPaper::getUpdateAt);
		Page<ResearchExamPaper> page = paperMapper.selectPage(new Page<>(current, pageSize), wrapper);
		List<String> ids = page.getRecords().stream().map(ResearchExamPaper::getId).toList();
		Map<String, Totals> totals = questionTotals(ids);
		return new PageResult<>(page.getTotal(),
				page.getRecords().stream().map(p -> toView(p, totals.get(p.getId()))).toList(), page.getCurrent(),
				page.getSize());
	}

	public ExamDetailView detail(String id) {
		ResearchExamPaper paper = requireAccessible(id);
		List<ExamQuestionView> questions = activeQuestions(id).stream()
				.map(q -> ExamQuestionView.of(q, parseKpRefs(q.getKpRefs()))).toList();
		Totals totals = totalsOf(questions);
		return new ExamDetailView(toView(paper, totals), questions);
	}

	public ResearchExamPaper requireAccessible(String id) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = paperMapper.selectById(id);
		if (paper == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "试卷不存在或已删除");
		}
		if (!user.role().seesAllData() && !user.id().equals(paper.getCreateBy())) {
			throw new BizException(HttpStatus.FORBIDDEN, "无权查看该试卷");
		}
		return paper;
	}

	@Transactional
	public ExamPaperView create(ExamSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = new ResearchExamPaper();
		apply(paper, request);
		paper.setStatus(ExamStatus.DRAFT);
		paper.setOwnerName(user.name());
		paperMapper.insert(paper);
		flowLogService.record(BIZ_TYPE, paper.getId(), "CREATE", null, ExamStatus.DRAFT, user, null);
		return toView(paper, new Totals(0, BigDecimal.ZERO));
	}

	@Transactional
	public ExamPaperView update(String id, ExamSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = requireEditable(id);
		apply(paper, request);
		paperMapper.updateById(paper);
		flowLogService.record(BIZ_TYPE, id, "UPDATE", paper.getStatus(), paper.getStatus(), user, null);
		return toView(paper, totalsById(id));
	}

	@Transactional
	public void delete(String id) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = requireEditable(id);
		questionMapper.delete(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.eq(ResearchExamQuestion::getPaperId, id));
		paperMapper.deleteById(id);
		flowLogService.record(BIZ_TYPE, id, "DELETE", paper.getStatus(), null, user, null);
	}

	@Transactional
	public ExamQuestionView addQuestion(String paperId, ExamQuestionSaveRequest request) {
		ResearchExamPaper paper = requireEditable(paperId);
		ResearchExamQuestion question = new ResearchExamQuestion();
		question.setPaperId(paperId);
		question.setSortNo(nextSort(paperId));
		apply(question, request);
		questionMapper.insert(question);
		flowLogService.record(BIZ_TYPE, paper.getId(), "ADD_QUESTION", paper.getStatus(), paper.getStatus(),
				UserContext.require(), "新增第 " + question.getNo() + " 题");
		return ExamQuestionView.of(question, parseKpRefs(question.getKpRefs()));
	}

	@Transactional
	public ExamQuestionView updateQuestion(String questionId, ExamQuestionSaveRequest request) {
		ResearchExamQuestion question = requireQuestion(questionId);
		ResearchExamPaper paper = requireEditable(question.getPaperId());
		apply(question, request);
		questionMapper.updateById(question);
		flowLogService.record(BIZ_TYPE, paper.getId(), "UPDATE_QUESTION", paper.getStatus(), paper.getStatus(),
				UserContext.require(), "修改第 " + question.getNo() + " 题");
		return ExamQuestionView.of(question, parseKpRefs(question.getKpRefs()));
	}

	@Transactional
	public void deleteQuestion(String questionId) {
		ResearchExamQuestion question = requireQuestion(questionId);
		ResearchExamPaper paper = requireEditable(question.getPaperId());
		questionMapper.deleteById(questionId);
		resequence(question.getPaperId());
		flowLogService.record(BIZ_TYPE, paper.getId(), "DELETE_QUESTION", paper.getStatus(), paper.getStatus(),
				UserContext.require(), "删除第 " + question.getNo() + " 题");
	}

	@Transactional
	public ExamPaperView submit(String id) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = requireEditable(id);
		long count = questionMapper.selectCount(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.eq(ResearchExamQuestion::getPaperId, id));
		if (count == 0) {
			throw new BizException("请先录入至少一道真题再提交审核");
		}
		paper.setStatus(ExamStatus.PENDING);
		paper.setSubmitBy(user.name());
		paper.setSubmitAt(LocalDateTime.now());
		paper.setRejectReason(null);
		paperMapper.updateById(paper);
		flowLogService.record(BIZ_TYPE, id, "SUBMIT", ExamStatus.DRAFT, ExamStatus.PENDING, user, null);
		return toView(paper, totalsById(id));
	}

	@Transactional
	public ExamPaperView review(String id, ExamReviewRequest request) {
		CurrentUser user = UserContext.require();
		if (!user.role().canReview()) {
			throw new BizException(HttpStatus.FORBIDDEN, "只有教学主管可以审核真题");
		}
		ResearchExamPaper paper = requireAccessible(id);
		if (!ExamStatus.PENDING.equals(paper.getStatus())) {
			throw new BizException("只有待审核试卷可以审核");
		}
		if (!request.approve() && !StringUtils.hasText(request.remark())) {
			throw new BizException("驳回时必须填写审核意见");
		}
		if (request.approve()) {
			paper.setStatus(ExamStatus.ARCHIVED);
			paper.setApproveBy(user.name());
			paper.setApproveAt(LocalDateTime.now());
			paper.setRejectReason(null);
			paperMapper.updateById(paper);
			flowLogService.record(BIZ_TYPE, id, "ARCHIVE", ExamStatus.PENDING, ExamStatus.ARCHIVED, user,
					request.remark());
		}
		else {
			paper.setStatus(ExamStatus.DRAFT);
			paper.setRejectReason(request.remark());
			paper.setApproveBy(user.name());
			paper.setApproveAt(LocalDateTime.now());
			paperMapper.updateById(paper);
			flowLogService.record(BIZ_TYPE, id, "REJECT", ExamStatus.PENDING, ExamStatus.DRAFT, user,
					request.remark());
		}
		return toView(paper, totalsById(id));
	}

	@Transactional
	public ExamPaperView bindPlan(String id, String planId) {
		CurrentUser user = UserContext.require();
		ResearchExamPaper paper = requireAccessible(id);
		if (!ExamStatus.ARCHIVED.equals(paper.getStatus())) {
			throw new BizException("只有已归档真题可以绑定班课方案");
		}
		if (!PlanStatus.APPROVED.equals(planService.requireAccessible(planId).getStatus())) {
			throw new BizException("只能绑定已发布方案");
		}
		paper.setPlanId(planId);
		paperMapper.updateById(paper);
		flowLogService.record(BIZ_TYPE, id, "BIND_PLAN", paper.getStatus(), paper.getStatus(), user, planId);
		return toView(paper, totalsById(id));
	}

	public List<ResearchFlowLog> logs(String id) {
		requireAccessible(id);
		return flowLogService.list(BIZ_TYPE, id);
	}

	private ResearchExamPaper requireEditable(String id) {
		ResearchExamPaper paper = requireAccessible(id);
		if (!ExamStatus.DRAFT.equals(paper.getStatus())) {
			throw new BizException("只有草稿真题可以录入或修改题目");
		}
		return paper;
	}

	private ResearchExamQuestion requireQuestion(String id) {
		ResearchExamQuestion question = questionMapper.selectById(id);
		if (question == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "题目不存在或已删除");
		}
		return question;
	}

	private List<ResearchExamQuestion> activeQuestions(String paperId) {
		return questionMapper.selectList(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.eq(ResearchExamQuestion::getPaperId, paperId).orderByAsc(ResearchExamQuestion::getSortNo));
	}

	private int nextSort(String paperId) {
		List<ResearchExamQuestion> list = questionMapper.selectList(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.eq(ResearchExamQuestion::getPaperId, paperId).orderByDesc(ResearchExamQuestion::getSortNo));
		return list.isEmpty() ? 1 : list.get(0).getSortNo() + 1;
	}

	private void resequence(String paperId) {
		List<ResearchExamQuestion> list = activeQuestions(paperId);
		for (int i = 0; i < list.size(); i++) {
			ResearchExamQuestion question = list.get(i);
			if (!Integer.valueOf(i + 1).equals(question.getSortNo())) {
				question.setSortNo(i + 1);
				questionMapper.updateById(question);
			}
		}
	}

	private Map<String, Totals> questionTotals(List<String> paperIds) {
		Map<String, Totals> result = new HashMap<>();
		if (paperIds.isEmpty()) {
			return result;
		}
		List<ResearchExamQuestion> questions = questionMapper.selectList(Wrappers.<ResearchExamQuestion>lambdaQuery()
				.in(ResearchExamQuestion::getPaperId, paperIds));
		for (ResearchExamQuestion question : questions) {
			result.merge(question.getPaperId(), new Totals(1, nullSafe(question.getScore())), Totals::plus);
		}
		return result;
	}

	private Totals totalsById(String paperId) {
		return questionTotals(List.of(paperId)).getOrDefault(paperId, new Totals(0, BigDecimal.ZERO));
	}

	private Totals totalsOf(List<ExamQuestionView> questions) {
		BigDecimal score = questions.stream().map(q -> nullSafe(q.score())).reduce(BigDecimal.ZERO, BigDecimal::add);
		return new Totals(questions.size(), score);
	}

	private ExamPaperView toView(ResearchExamPaper paper, Totals totals) {
		Totals safe = totals == null ? new Totals(0, BigDecimal.ZERO) : totals;
		return ExamPaperView.of(paper, safe.count(), safe.score());
	}

	private void apply(ResearchExamPaper paper, ExamSaveRequest request) {
		paper.setName(request.name().trim());
		paper.setDistrict(request.district());
		paper.setSchool(request.school());
		paper.setSemester(request.semester());
		paper.setGrade(request.grade());
		paper.setSubject(request.subject());
		paper.setExamType(request.examType());
		paper.setTotalScore(request.totalScore() == null ? BigDecimal.ZERO : request.totalScore());
		paper.setPdfUrl(request.pdfUrl());
	}

	private void apply(ResearchExamQuestion question, ExamQuestionSaveRequest request) {
		question.setNo(request.no().trim());
		question.setType(request.type());
		question.setScore(request.score() == null ? BigDecimal.ZERO : request.score());
		question.setDifficulty(request.difficulty());
		question.setStem(request.stem());
		question.setAnswer(request.answer());
		question.setAnalysis(request.analysis());
		question.setKpRefs(writeKpRefs(request.kpRefs()));
		question.setIsKey(Boolean.TRUE.equals(request.key()) ? 1 : 0);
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

	private String writeKpRefs(List<KpRef> refs) {
		if (refs == null || refs.isEmpty()) {
			return null;
		}
		try {
			return objectMapper.writeValueAsString(refs);
		}
		catch (Exception e) {
			throw new BizException("知识点引用格式错误");
		}
	}

	private BigDecimal nullSafe(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

	private record Totals(int count, BigDecimal score) {

		Totals plus(Totals other) {
			return new Totals(count + other.count, score.add(other.score));
		}

	}

}
