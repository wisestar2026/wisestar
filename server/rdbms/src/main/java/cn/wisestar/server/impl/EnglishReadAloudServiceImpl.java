package cn.wisestar.server.impl;

import cn.wisestar.server.core.common.PaginationResponse;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudAdminView;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudQuery;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudSaveRequest;
import cn.wisestar.server.domain.dto.english.EnglishReadAloudView;
import cn.wisestar.server.domain.model.EnglishReadAloud;
import cn.wisestar.server.mapper.EnglishReadAloudMapper;
import cn.wisestar.server.service.EnglishReadAloudService;
import cn.wisestar.server.service.EnglishTtsService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.validation.ValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 英语课文跟读服务实现。
 *
 * @author wisestar
 * @date 2026/10/19
 */
@Slf4j
@Service
public class EnglishReadAloudServiceImpl implements EnglishReadAloudService {

	private final EnglishReadAloudMapper readAloudMapper;

	private final EnglishTtsService ttsService;

	private final ObjectMapper objectMapper = new ObjectMapper();

	public EnglishReadAloudServiceImpl(EnglishReadAloudMapper readAloudMapper, EnglishTtsService ttsService) {
		this.readAloudMapper = readAloudMapper;
		this.ttsService = ttsService;
	}

	@Override
	public List<EnglishReadAloudView> getPassages(String version, String grade, String term, String unit) {
		List<EnglishReadAloudView> result = new ArrayList<>();
		if (!StringUtils.hasText(version) || !StringUtils.hasText(grade) || !StringUtils.hasText(term)
				|| !StringUtils.hasText(unit)) {
			return result;
		}
		List<EnglishReadAloud> passages = readAloudMapper.selectList(Wrappers.<EnglishReadAloud>lambdaQuery()
				.eq(EnglishReadAloud::getVersion, version)
				.eq(EnglishReadAloud::getGrade, grade)
				.eq(EnglishReadAloud::getTerm, term)
				.eq(EnglishReadAloud::getUnit, unit)
				.orderByAsc(EnglishReadAloud::getSort));
		for (EnglishReadAloud passage : passages) {
			EnglishReadAloudView view = new EnglishReadAloudView();
			view.setId(passage.getId());
			view.setTitle(passage.getTitle());
			view.setSource(passage.getSource());
			view.setSort(passage.getSort());
			view.setLines(parseLines(passage));
			if (!view.getLines().isEmpty()) {
				result.add(view);
			}
		}
		warmUpAudio(result);
		return result;
	}

	@Override
	public PaginationResponse<EnglishReadAloudAdminView> listPassages(EnglishReadAloudQuery query) {
		LambdaQueryWrapper<EnglishReadAloud> wrapper = Wrappers.<EnglishReadAloud>lambdaQuery()
				.eq(StringUtils.hasText(query.getVersion()), EnglishReadAloud::getVersion, query.getVersion())
				.eq(StringUtils.hasText(query.getGrade()), EnglishReadAloud::getGrade, query.getGrade())
				.eq(StringUtils.hasText(query.getTerm()), EnglishReadAloud::getTerm, query.getTerm())
				.eq(StringUtils.hasText(query.getUnit()), EnglishReadAloud::getUnit, query.getUnit())
				.like(StringUtils.hasText(query.getKeyword()), EnglishReadAloud::getTitle, query.getKeyword())
				.orderByAsc(EnglishReadAloud::getVersion)
				.orderByAsc(EnglishReadAloud::getGrade)
				.orderByAsc(EnglishReadAloud::getTerm)
				.orderByAsc(EnglishReadAloud::getUnit)
				.orderByAsc(EnglishReadAloud::getSort);
		Page<EnglishReadAloud> page = new Page<>(query.getCurrent(), query.getPageSize());
		Page<EnglishReadAloud> result = readAloudMapper.selectPage(page, wrapper);
		List<EnglishReadAloudAdminView> views = result.getRecords().stream()
				.map(this::toAdminView).collect(Collectors.toList());
		return new PaginationResponse<>(result.getTotal(), views);
	}

	@Override
	public EnglishReadAloudAdminView getPassage(String id) {
		EnglishReadAloud passage = readAloudMapper.selectById(id);
		if (passage == null) {
			throw new ValidationException("课文不存在或已被删除");
		}
		return toAdminView(passage);
	}

	@Override
	public EnglishReadAloudAdminView savePassage(EnglishReadAloudSaveRequest request) {
		requireText(request.getVersion(), "教材版本");
		requireText(request.getGrade(), "年级");
		requireText(request.getTerm(), "册别");
		requireText(request.getUnit(), "单元");
		requireText(request.getTitle(), "课文标题");
		requireText(request.getContent(), "逐句内容");
		JsonNode lines = parseContent(request.getContent());
		int lineCount = countValidLines(lines);
		if (lineCount == 0) {
			throw new ValidationException("逐句内容至少需要一句有效英文");
		}
		EnglishReadAloud passage = StringUtils.hasText(request.getId())
				? readAloudMapper.selectById(request.getId()) : null;
		if (passage == null) {
			passage = new EnglishReadAloud();
		}
		// 同单元标题唯一，避免 Seeder 与后台编辑互相覆盖
		EnglishReadAloud sameTitle = readAloudMapper.selectOne(Wrappers.<EnglishReadAloud>lambdaQuery()
				.eq(EnglishReadAloud::getVersion, request.getVersion())
				.eq(EnglishReadAloud::getGrade, request.getGrade())
				.eq(EnglishReadAloud::getTerm, request.getTerm())
				.eq(EnglishReadAloud::getUnit, request.getUnit())
				.eq(EnglishReadAloud::getTitle, request.getTitle())
				.last("limit 1"));
		if (sameTitle != null && !sameTitle.getId().equals(passage.getId())) {
			throw new ValidationException("同单元已存在同名课文，请修改标题");
		}
		passage.setVersion(request.getVersion());
		passage.setGrade(request.getGrade());
		passage.setTerm(request.getTerm());
		passage.setUnit(request.getUnit());
		passage.setTitle(request.getTitle());
		passage.setSource(request.getSource());
		passage.setContent(lines.toString());
		passage.setLineCount(lineCount);
		if (request.getSort() != null) {
			passage.setSort(request.getSort());
		}
		else if (passage.getSort() == null) {
			passage.setSort(nextSort(request.getVersion(), request.getGrade(), request.getTerm(), request.getUnit()));
		}
		if (passage.getId() == null) {
			readAloudMapper.insert(passage);
		}
		else {
			readAloudMapper.updateById(passage);
		}
		return toAdminView(passage);
	}

	@Override
	public void deletePassage(String id) {
		readAloudMapper.deleteById(id);
	}

	private EnglishReadAloudAdminView toAdminView(EnglishReadAloud passage) {
		EnglishReadAloudAdminView view = new EnglishReadAloudAdminView();
		view.setId(passage.getId());
		view.setVersion(passage.getVersion());
		view.setGrade(passage.getGrade());
		view.setTerm(passage.getTerm());
		view.setUnit(passage.getUnit());
		view.setTitle(passage.getTitle());
		view.setSource(passage.getSource());
		view.setSort(passage.getSort());
		view.setContent(passage.getContent());
		view.setLineCount(passage.getLineCount());
		view.setCreateAt(passage.getCreateAt());
		return view;
	}

	private JsonNode parseContent(String content) {
		try {
			JsonNode root = objectMapper.readTree(content);
			if (root == null || !root.isArray()) {
				throw new ValidationException("逐句内容必须是 JSON 数组：[{\"en\":\"...\",\"zh\":\"...\"}]");
			}
			return root;
		}
		catch (ValidationException e) {
			throw e;
		}
		catch (Exception e) {
			throw new ValidationException("逐句内容 JSON 格式不正确：" + e.getMessage());
		}
	}

	private int countValidLines(JsonNode lines) {
		int count = 0;
		for (JsonNode node : lines) {
			if (StringUtils.hasText(node.path("en").asText(""))) {
				count++;
			}
		}
		return count;
	}

	private int nextSort(String version, String grade, String term, String unit) {
		EnglishReadAloud last = readAloudMapper.selectOne(Wrappers.<EnglishReadAloud>lambdaQuery()
				.eq(EnglishReadAloud::getVersion, version)
				.eq(EnglishReadAloud::getGrade, grade)
				.eq(EnglishReadAloud::getTerm, term)
				.eq(EnglishReadAloud::getUnit, unit)
				.orderByDesc(EnglishReadAloud::getSort)
				.last("limit 1"));
		return last == null || last.getSort() == null ? 1 : last.getSort() + 1;
	}

	private static void requireText(String value, String name) {
		if (!StringUtils.hasText(value)) {
			throw new ValidationException("请填写" + name);
		}
	}

	/**
	 * 后台预热整篇课文的朗读音频：Piper 首次合成要加载模型（2~4 秒），预热后学员点「听原音」基本命中缓存。
	 */
	private void warmUpAudio(List<EnglishReadAloudView> passages) {
		List<String> lines = new ArrayList<>();
		for (EnglishReadAloudView passage : passages) {
			for (EnglishReadAloudView.Line line : passage.getLines()) {
				if (StringUtils.hasText(line.getEn())) {
					lines.add(line.getEn());
				}
			}
		}
		if (!lines.isEmpty()) {
			ttsService.warmUp(lines);
		}
	}

	private List<EnglishReadAloudView.Line> parseLines(EnglishReadAloud passage) {
		List<EnglishReadAloudView.Line> lines = new ArrayList<>();
		if (!StringUtils.hasText(passage.getContent())) {
			return lines;
		}
		try {
			JsonNode root = objectMapper.readTree(passage.getContent());
			if (!root.isArray()) {
				return lines;
			}
			for (JsonNode node : root) {
				String en = node.path("en").asText("");
				String zh = node.path("zh").asText("");
				if (StringUtils.hasText(en)) {
					EnglishReadAloudView.Line line = new EnglishReadAloudView.Line();
					line.setEn(en);
					line.setZh(zh);
					lines.add(line);
				}
			}
		}
		catch (Exception e) {
			log.warn("english read-aloud content parse failed, id={}: {}", passage.getId(), e.getMessage());
		}
		return lines;
	}

}
