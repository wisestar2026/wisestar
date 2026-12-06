package cn.wisestar.research.resource;

import java.util.ArrayList;
import java.util.Collections;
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
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.wisestar.research.auth.CurrentUser;
import cn.wisestar.research.auth.UserContext;
import cn.wisestar.research.common.BizException;
import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.exam.dto.KpRef;
import cn.wisestar.research.resource.dto.ResourceRef;
import cn.wisestar.research.resource.dto.ResourceSaveRequest;
import cn.wisestar.research.resource.dto.ResourceView;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ResourceService {

	private static final TypeReference<List<KpRef>> KP_REF_TYPE = new TypeReference<>() {
	};

	private final ResearchResourceMapper resourceMapper;

	private final ResearchLessonResourceMapper lessonResourceMapper;

	private final ObjectMapper objectMapper;

	public PageResult<ResourceView> list(long current, long pageSize, String category, String subject, String grade,
			String keyword) {
		UserContext.require();
		LambdaQueryWrapper<ResearchResource> wrapper = Wrappers.lambdaQuery();
		wrapper.eq(StringUtils.hasText(category), ResearchResource::getCategory, category)
				.eq(StringUtils.hasText(subject), ResearchResource::getSubject, subject)
				.eq(StringUtils.hasText(grade), ResearchResource::getGrade, grade)
				.and(StringUtils.hasText(keyword), w -> w.like(ResearchResource::getName, keyword).or()
						.like(ResearchResource::getIntro, keyword))
				.orderByDesc(ResearchResource::getUpdateAt);
		Page<ResearchResource> page = resourceMapper.selectPage(new Page<>(current, pageSize), wrapper);
		List<ResourceView> list = page.getRecords().stream()
				.map(r -> ResourceView.of(r, readRefs(r.getKpRefs()))).toList();
		return new PageResult<>(page.getTotal(), list, page.getCurrent(), page.getSize());
	}

	public ResourceView detail(String id) {
		UserContext.require();
		ResearchResource resource = requireExisting(id);
		return ResourceView.of(resource, readRefs(resource.getKpRefs()));
	}

	@Transactional
	public ResourceView create(ResourceSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchResource resource = new ResearchResource();
		apply(resource, request);
		resource.setOwnerName(user.name());
		resourceMapper.insert(resource);
		return ResourceView.of(resource, readRefs(resource.getKpRefs()));
	}

	@Transactional
	public ResourceView update(String id, ResourceSaveRequest request) {
		CurrentUser user = UserContext.require();
		ResearchResource resource = requireExisting(id);
		requireEditable(user, resource);
		apply(resource, request);
		resourceMapper.updateById(resource);
		return ResourceView.of(resource, readRefs(resource.getKpRefs()));
	}

	@Transactional
	public void delete(String id) {
		CurrentUser user = UserContext.require();
		ResearchResource resource = requireExisting(id);
		requireEditable(user, resource);
		lessonResourceMapper.delete(Wrappers.<ResearchLessonResource>lambdaQuery()
				.eq(ResearchLessonResource::getResourceId, id));
		resourceMapper.deleteById(id);
	}

	/** 课次引用的资源，按 sort_no 返回；被删除的资源自动忽略。 */
	public List<ResourceRef> resolveRefs(String lessonId) {
		if (!StringUtils.hasText(lessonId)) {
			return List.of();
		}
		List<ResearchLessonResource> links = lessonResourceMapper.selectList(Wrappers
				.<ResearchLessonResource>lambdaQuery().eq(ResearchLessonResource::getLessonId, lessonId)
				.orderByAsc(ResearchLessonResource::getSortNo));
		if (links.isEmpty()) {
			return List.of();
		}
		List<String> ids = links.stream().map(ResearchLessonResource::getResourceId).distinct().toList();
		Map<String, ResearchResource> map = resourceMapper.selectBatchIds(ids).stream()
				.collect(Collectors.toMap(ResearchResource::getId, r -> r));
		List<ResourceRef> refs = new ArrayList<>();
		for (ResearchLessonResource link : links) {
			ResearchResource resource = map.get(link.getResourceId());
			if (resource != null) {
				refs.add(ResourceRef.of(resource));
			}
		}
		return refs;
	}

	/** 用给定的资源 id 列表整体替换课次引用，保持顺序，去重且忽略不存在的资源。 */
	@Transactional
	public void replaceLessonRefs(String lessonId, List<String> resourceIds) {
		lessonResourceMapper.delete(Wrappers.<ResearchLessonResource>lambdaQuery()
				.eq(ResearchLessonResource::getLessonId, lessonId));
		if (resourceIds == null || resourceIds.isEmpty()) {
			return;
		}
		Set<String> existing = resourceMapper.selectBatchIds(resourceIds).stream()
				.map(ResearchResource::getId).collect(Collectors.toSet());
		List<String> ordered = resourceIds.stream().filter(existing::contains).distinct().toList();
		int sort = 1;
		for (String resourceId : ordered) {
			ResearchLessonResource link = new ResearchLessonResource();
			link.setLessonId(lessonId);
			link.setResourceId(resourceId);
			link.setSortNo(sort++);
			lessonResourceMapper.insert(link);
		}
	}

	public void deleteLessonRefs(String lessonId) {
		lessonResourceMapper.delete(Wrappers.<ResearchLessonResource>lambdaQuery()
				.eq(ResearchLessonResource::getLessonId, lessonId));
	}

	private ResearchResource requireExisting(String id) {
		ResearchResource resource = resourceMapper.selectById(id);
		if (resource == null) {
			throw new BizException(HttpStatus.NOT_FOUND, "资源不存在或已删除");
		}
		return resource;
	}

	private void requireEditable(CurrentUser user, ResearchResource resource) {
		if (!user.role().seesAllData() && !user.id().equals(resource.getCreateBy())) {
			throw new BizException(HttpStatus.FORBIDDEN, "只能修改本人录入的资源");
		}
	}

	private void apply(ResearchResource resource, ResourceSaveRequest request) {
		String url = request.url().trim();
		if (!url.startsWith("http://") && !url.startsWith("https://")) {
			throw new BizException(HttpStatus.BAD_REQUEST, "资源链接需以 http:// 或 https:// 开头");
		}
		resource.setName(request.name().trim());
		resource.setUrl(url);
		resource.setSubject(request.subject());
		resource.setGrade(request.grade());
		resource.setCategory(request.category());
		resource.setIntro(request.intro());
		resource.setKpRefs(writeRefs(request.kpRefs()));
	}

	private String writeRefs(List<KpRef> refs) {
		if (refs == null || refs.isEmpty()) {
			return null;
		}
		try {
			return objectMapper.writeValueAsString(refs);
		} catch (Exception e) {
			throw new BizException(HttpStatus.BAD_REQUEST, "知识点引用格式不正确");
		}
	}

	public List<KpRef> readRefs(String json) {
		if (!StringUtils.hasText(json)) {
			return List.of();
		}
		try {
			return objectMapper.readValue(json, KP_REF_TYPE);
		} catch (Exception e) {
			return Collections.emptyList();
		}
	}

}
