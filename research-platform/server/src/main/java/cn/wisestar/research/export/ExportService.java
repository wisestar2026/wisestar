package cn.wisestar.research.export;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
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
import cn.wisestar.research.card.ResearchLessonCard;
import cn.wisestar.research.card.ResearchLessonCardMapper;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.export.dto.ExportRequest;
import cn.wisestar.research.export.dto.ExportView;
import cn.wisestar.research.lesson.LessonService;
import cn.wisestar.research.lesson.ResearchLesson;
import cn.wisestar.research.plan.PlanService;
import cn.wisestar.research.plan.ResearchPlan;
import cn.wisestar.research.resource.ResourceService;
import cn.wisestar.research.resource.dto.ResourceRef;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExportService {

	public static final String TEACHER = "TEACHER";

	public static final String PARENT = "PARENT";

	public static final String TYPE_SINGLE = "SINGLE";

	public static final String TYPE_BATCH = "BATCH";

	private static final TypeReference<List<String>> ID_LIST_TYPE = new TypeReference<>() {
	};

	private final ResearchExportRecordMapper recordMapper;

	private final ResearchLessonCardMapper cardMapper;

	private final PlanService planService;

	private final LessonService lessonService;

	private final ResourceService resourceService;

	private final ObjectMapper objectMapper;

	@Value("${research.export.dir:./data/exports}")
	private String exportDir;

	public PageResult<ExportView> list(long current, long pageSize, String docType) {
		CurrentUser user = UserContext.require();
		LambdaQueryWrapper<ResearchExportRecord> wrapper = Wrappers.lambdaQuery();
		if (!user.role().seesAllData()) {
			wrapper.eq(ResearchExportRecord::getCreateBy, user.id());
		}
		wrapper.eq(StringUtils.hasText(docType), ResearchExportRecord::getDocType, docType)
				.orderByDesc(ResearchExportRecord::getCreateAt);
		Page<ResearchExportRecord> page = recordMapper.selectPage(new Page<>(current, pageSize), wrapper);
		List<ExportView> list = page.getRecords().stream()
				.map(r -> ExportView.of(r, readIds(r.getLessonIds()))).toList();
		return new PageResult<>(page.getTotal(), list, page.getCurrent(), page.getSize());
	}

	@Transactional
	public ExportView create(ExportRequest request) {
		CurrentUser user = UserContext.require();
		String docType = normalizeDocType(request.docType());
		ResearchPlan plan = planService.requireAccessible(request.planId());
		List<ResearchLesson> lessons = resolveLessons(plan.getId(), request.lessonIds());
		ResearchExportRecord record = new ResearchExportRecord();
		record.setDocType(docType);
		record.setExportType(lessons.size() > 1 ? TYPE_BATCH : TYPE_SINGLE);
		record.setLessonIds(writeIds(lessons.stream().map(ResearchLesson::getId).toList()));
		record.setOwnerName(user.name());
		record.setStatus("RUNNING");
		recordMapper.insert(record);

		String html = TEACHER.equals(docType) ? renderTeacher(plan, lessons) : renderParent(plan, lessons);
		String fileName = record.getId() + ".html";
		try {
			Path dir = Path.of(exportDir);
			Files.createDirectories(dir);
			Files.writeString(dir.resolve(fileName), html, StandardCharsets.UTF_8);
		} catch (IOException e) {
			record.setStatus("FAILED");
			record.setErrorMessage(e.getMessage());
			recordMapper.updateById(record);
			throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "导出文件写入失败，请稍后重试");
		}
		record.setStatus("SUCCESS");
		record.setFilePath(fileName);
		recordMapper.updateById(record);
		return ExportView.of(record, readIds(record.getLessonIds()));
	}

	public ExportView detail(String id) {
		ResearchExportRecord record = requireAccessible(id);
		return ExportView.of(record, readIds(record.getLessonIds()));
	}

	/** 读取导出文件；返回值下标 0 为文件名，1 为内容。 */
	public DownloadFile download(String id) {
		ResearchExportRecord record = requireAccessible(id);
		if (!"SUCCESS".equals(record.getStatus()) || !StringUtils.hasText(record.getFilePath())) {
			throw new BizException(HttpStatus.NOT_FOUND, "导出文件尚未生成");
		}
		Path path = Path.of(exportDir).resolve(record.getFilePath());
		if (!Files.exists(path)) {
			throw new BizException(HttpStatus.NOT_FOUND, "导出文件已失效，请重新导出");
		}
		try {
			String fileName = (TEACHER.equals(record.getDocType()) ? "教学方案-教师版-" : "教学方案-家长版-")
					+ record.getId() + ".html";
			return new DownloadFile(fileName, Files.readAllBytes(path));
		} catch (IOException e) {
			throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, "导出文件读取失败");
		}
	}

	public record DownloadFile(String fileName, byte[] content) {
	}

	private ResearchExportRecord requireAccessible(String id) {
		CurrentUser user = UserContext.require();
		ResearchExportRecord record = recordMapper.selectById(id);
		if (record == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "导出记录不存在");
		}
		if (!user.role().seesAllData() && !user.id().equals(record.getCreateBy())) {
			throw new BizException(HttpStatus.FORBIDDEN, "无权查看该导出记录");
		}
		return record;
	}

	private String normalizeDocType(String docType) {
		if (TEACHER.equals(docType) || PARENT.equals(docType)) {
			return docType;
		}
		throw new BizException(HttpStatus.BAD_REQUEST, "文档类型仅支持教师版或家长版");
	}

	private List<ResearchLesson> resolveLessons(String planId, List<String> lessonIds) {
		List<ResearchLesson> result = new ArrayList<>();
		for (String lessonId : lessonIds.stream().distinct().toList()) {
			ResearchLesson lesson = lessonService.requireAccessible(lessonId);
			if (!planId.equals(lesson.getPlanId())) {
				throw new BizException(HttpStatus.BAD_REQUEST, "所选课次不属于该教学方案");
			}
			result.add(lesson);
		}
		result.sort((a, b) -> {
			int left = a.getSeq() == null ? 0 : a.getSeq();
			int right = b.getSeq() == null ? 0 : b.getSeq();
			return Integer.compare(left, right);
		});
		return result;
	}

	private List<ResearchLessonCard> cardsOf(String lessonId) {
		return cardMapper.selectList(Wrappers.<ResearchLessonCard>lambdaQuery()
				.eq(ResearchLessonCard::getLessonId, lessonId).orderByAsc(ResearchLessonCard::getSortNo));
	}

	private String renderTeacher(ResearchPlan plan, List<ResearchLesson> lessons) {
		StringBuilder html = new StringBuilder(startDocument("教学方案 · 教师版"));
		html.append(planHeader(plan));
		for (ResearchLesson lesson : lessons) {
			List<ResearchLessonCard> cards = cardsOf(lesson.getId());
			List<ResourceRef> resources = resourceService.resolveRefs(lesson.getId());
			html.append("<section class=\"lesson\">")
					.append("<h2>第 ").append(lesson.getSeq()).append(" 课时 · ").append(escape(lesson.getTitle()))
					.append("</h2>");
			html.append(field("教材篇目", lesson.getSubjectRef()));
			html.append(block("课程总目标", lesson.getTotalGoal()));
			html.append(block("板书提纲", lesson.getBoardOutline()));
			html.append(block("课程附件说明", lesson.getAttachments()));
			html.append(block("整课作业", lesson.getHomework()));
			if (!resources.isEmpty()) {
				html.append("<div class=\"field\"><span class=\"label\">推荐资源</span><ul>");
				for (ResourceRef resource : resources) {
					html.append("<li><a href=\"").append(escape(resource.url())).append("\" target=\"_blank\">")
							.append(escape(resource.name())).append("</a></li>");
				}
				html.append("</ul></div>");
			}
			html.append("<h3>知识点卡片（").append(cards.size()).append("）</h3>");
			for (ResearchLessonCard card : cards) {
				html.append("<article class=\"card\">")
						.append("<h4>").append(escape(nullSafe(card.getName())))
						.append(card.getMinutes() == null ? "" : "（约 " + card.getMinutes() + " 分钟）")
						.append("</h4>");
				html.append(block("前置学情预判", card.getPreAssess()));
				html.append(block("可观测学习目标", card.getObjectives()));
				html.append(block("需攻克题型清单", card.getQuestionTypes()));
				html.append(block("教学设计与授课策略", card.getStrategies()));
				html.append(block("典型例题", card.getExamples()));
				html.append(block("随堂练习", card.getExercises()));
				html.append(block("课后作业", card.getCardHomework()));
				html.append("</article>");
			}
			html.append("</section>");
		}
		return html.append(endDocument()).toString();
	}

	private String renderParent(ResearchPlan plan, List<ResearchLesson> lessons) {
		StringBuilder html = new StringBuilder(startDocument("教学方案 · 家长版"));
		html.append(planHeader(plan));
		html.append("<p class=\"tip\">本材料用于家长了解课程安排，仅包含课程目标与知识要点，不含具体题目与答案。</p>");
		for (ResearchLesson lesson : lessons) {
			List<ResearchLessonCard> cards = cardsOf(lesson.getId());
			html.append("<section class=\"lesson\">")
					.append("<h2>第 ").append(lesson.getSeq()).append(" 课时 · ").append(escape(lesson.getTitle()))
					.append("</h2>");
			html.append(field("教材篇目", lesson.getSubjectRef()));
			html.append(block("学习目标", lesson.getTotalGoal()));
			if (!cards.isEmpty()) {
				html.append("<div class=\"field\"><span class=\"label\">核心知识点</span><ul>");
				for (ResearchLessonCard card : cards) {
					html.append("<li>").append(escape(nullSafe(card.getName())));
					if (StringUtils.hasText(card.getObjectives())) {
						html.append("：").append(escape(card.getObjectives()));
					}
					html.append("</li>");
				}
				html.append("</ul></div>");
				html.append("<div class=\"field\"><span class=\"label\">需攻克题型</span><ul>");
				for (ResearchLessonCard card : cards) {
					if (StringUtils.hasText(card.getQuestionTypes())) {
						html.append("<li>").append(escape(card.getQuestionTypes())).append("</li>");
					}
				}
				html.append("</ul></div>");
			}
			html.append(block("课后巩固安排", lesson.getHomework()));
			StringBuilder cardHomework = new StringBuilder();
			for (ResearchLessonCard card : cards) {
				if (StringUtils.hasText(card.getCardHomework())) {
					if (!cardHomework.isEmpty()) {
						cardHomework.append('\n');
					}
					cardHomework.append(card.getName()).append("：").append(card.getCardHomework());
				}
			}
			html.append(block("分知识点巩固", cardHomework.toString()));
			html.append("</section>");
		}
		return html.append(endDocument()).toString();
	}

	private String planHeader(ResearchPlan plan) {
		StringBuilder html = new StringBuilder("<header class=\"plan-header\">");
		html.append("<h1>").append(escape(nullSafe(plan.getTitle()))).append("</h1>");
		html.append("<div class=\"meta\">");
		html.append(meta("学期", plan.getSemester())).append(meta("学科", plan.getSubject()))
				.append(meta("年级", plan.getGrade())).append(meta("课型", plan.getClassType()))
				.append(meta("课时", plan.getClassHours() == null ? null : plan.getClassHours() + " 课时"))
				.append(meta("负责人", plan.getOwnerName()));
		html.append("</div>");
		html.append(block("方案总目标", plan.getGoal()));
		html.append(block("整体框架", plan.getOutline()));
		html.append("</header>");
		return html.toString();
	}

	private String meta(String label, String value) {
		if (!StringUtils.hasText(value)) {
			return "";
		}
		return "<span><b>" + escape(label) + "：</b>" + escape(value) + "</span>";
	}

	private String field(String label, String value) {
		if (!StringUtils.hasText(value)) {
			return "";
		}
		return "<div class=\"field\"><span class=\"label\">" + escape(label) + "</span><span>"
				+ escape(value).replace("\n", "<br/>") + "</span></div>";
	}

	private String block(String label, String value) {
		if (!StringUtils.hasText(value)) {
			return "";
		}
		return "<div class=\"block\"><h3>" + escape(label) + "</h3><p>" + escape(value).replace("\n", "<br/>")
				+ "</p></div>";
	}

	private String startDocument(String title) {
		return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"/><title>" + escape(title)
				+ "</title><style>"
				+ "body{font-family:'PingFang SC','Microsoft YaHei',sans-serif;color:#1f2937;line-height:1.7;margin:0;padding:40px 48px;}"
				+ ".toolbar{position:fixed;top:16px;right:24px;z-index:10;}"
				+ ".toolbar button{border:0;background:#1677ff;color:#fff;padding:8px 18px;border-radius:6px;cursor:pointer;font-size:14px;}"
				+ ".plan-header{border-bottom:2px solid #1677ff;padding-bottom:16px;margin-bottom:24px;}"
				+ "h1{font-size:24px;margin:0 0 12px;} h2{font-size:19px;margin:28px 0 12px;padding-left:10px;border-left:4px solid #1677ff;}"
				+ "h3{font-size:15px;margin:16px 0 6px;color:#374151;} h4{font-size:15px;margin:0 0 8px;}"
				+ ".meta{display:flex;flex-wrap:wrap;gap:18px;color:#4b5563;font-size:13px;margin-bottom:12px;}"
				+ ".field{display:flex;gap:12px;margin:6px 0;font-size:14px;} .field .label{flex:0 0 96px;color:#6b7280;}"
				+ ".block{margin:10px 0;} .block p{margin:0;white-space:normal;font-size:14px;}"
				+ ".card{border:1px solid #e5e7eb;border-radius:8px;padding:14px 16px;margin:12px 0;page-break-inside:avoid;}"
				+ ".tip{background:#f0f5ff;border:1px solid #c7d9ff;color:#1e40af;padding:10px 14px;border-radius:6px;font-size:13px;}"
				+ "ul{margin:4px 0;padding-left:20px;font-size:14px;} a{color:#1677ff;}"
				+ "@media print{.toolbar{display:none;} body{padding:0;} .card{break-inside:avoid;}}"
				+ "</style></head><body><div class=\"toolbar\"><button onclick=\"window.print()\">打印 / 导出 PDF</button></div>";
	}

	private String endDocument() {
		return "</body></html>";
	}

	private String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
				.replace("'", "&#39;");
	}

	private String nullSafe(String value) {
		return value == null ? "" : value;
	}

	private String writeIds(List<String> ids) {
		try {
			return objectMapper.writeValueAsString(ids);
		} catch (Exception e) {
			throw new BizException(HttpStatus.BAD_REQUEST, "课次列表格式不正确");
		}
	}

	private List<String> readIds(String json) {
		if (!StringUtils.hasText(json)) {
			return List.of();
		}
		try {
			return objectMapper.readValue(json, ID_LIST_TYPE);
		} catch (Exception e) {
			return List.of();
		}
	}

}
