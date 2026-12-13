package cn.wisestar.research.remote;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.wisestar.research.common.BizException;
import cn.wisestar.research.remote.dto.RemoteChapterView;
import cn.wisestar.research.remote.dto.RemoteKnowledgePointView;
import cn.wisestar.research.remote.dto.RemotePageView;
import cn.wisestar.research.remote.dto.RemoteQuestionView;
import cn.wisestar.research.remote.dto.RemoteSectionView;
import cn.wisestar.research.remote.dto.RemoteSubjectView;
import lombok.extern.slf4j.Slf4j;

/**
 * 远端只读客户端：代理 AI 自习室开放接口（/open/research/v1/**）。
 *
 * <p>教材树与题库数据的唯一真源在主站，本平台只读展示、不落库；失败时按
 * 503 降级，本地业务（方案/课次/真题/组卷）不受影响。短缓存用于降低
 * 频繁翻页对主站的压力，缓存只存成功结果。</p>
 */
@Slf4j
@Component
public class RemoteResearchClient {

	private static final int MAX_CACHE_ENTRIES = 500;

	private final RestTemplate restTemplate;

	private final String baseUrl;

	private final String token;

	private final ObjectMapper objectMapper;

	private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

	public RemoteResearchClient(RestTemplateBuilder builder, ObjectMapper objectMapper,
			@Value("${research.remote.base-url}") String baseUrl,
			@Value("${research.remote.token}") String token,
			@Value("${research.remote.connect-timeout-ms:1000}") long connectTimeoutMs,
			@Value("${research.remote.read-timeout-ms:3000}") long readTimeoutMs) {
		this.restTemplate = builder.setConnectTimeout(Duration.ofMillis(connectTimeoutMs))
				.setReadTimeout(Duration.ofMillis(readTimeoutMs)).build();
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
		this.token = token;
		this.objectMapper = objectMapper;
	}

	public List<RemoteSubjectView> subjects() {
		return cached("/knowledge/subjects", UriComponentsBuilder.newInstance(), Duration.ofMinutes(10),
				new TypeReference<List<RemoteSubjectView>>() {
				});
	}

	public List<RemoteChapterView> chapters(String subjectId, String grade, String term) {
		UriComponentsBuilder builder = UriComponentsBuilder.newInstance();
		append(builder, "subjectId", subjectId);
		append(builder, "grade", grade);
		append(builder, "term", term);
		return cached("/knowledge/chapters", builder, Duration.ofMinutes(10),
				new TypeReference<List<RemoteChapterView>>() {
				});
	}

	public List<RemoteSectionView> sections(String chapterId, String grade, String term) {
		UriComponentsBuilder builder = UriComponentsBuilder.newInstance();
		append(builder, "chapterId", chapterId);
		append(builder, "grade", grade);
		append(builder, "term", term);
		return cached("/knowledge/sections", builder, Duration.ofMinutes(10),
				new TypeReference<List<RemoteSectionView>>() {
				});
	}

	public List<RemoteKnowledgePointView> knowledgePoints(String sectionId, String chapterId, String subjectId,
			String grade, String term) {
		UriComponentsBuilder builder = UriComponentsBuilder.newInstance();
		append(builder, "sectionId", sectionId);
		append(builder, "chapterId", chapterId);
		append(builder, "subjectId", subjectId);
		append(builder, "grade", grade);
		append(builder, "term", term);
		return cached("/knowledge/knowledge-points", builder, Duration.ofMinutes(10),
				new TypeReference<List<RemoteKnowledgePointView>>() {
				});
	}

	public RemotePageView<RemoteQuestionView> searchQuestions(long current, long pageSize, String subject,
			String grade, String type, String difficulty, String knowledgePoint, String keyword) {
		UriComponentsBuilder builder = UriComponentsBuilder.newInstance().queryParam("current", current)
				.queryParam("pageSize", pageSize);
		append(builder, "subject", subject);
		append(builder, "grade", grade);
		append(builder, "type", type);
		append(builder, "difficulty", difficulty);
		append(builder, "knowledgePoint", knowledgePoint);
		append(builder, "keyword", keyword);
		return cached("/questions", builder, Duration.ofSeconds(60),
				new TypeReference<RemotePageView<RemoteQuestionView>>() {
				});
	}

	public RemoteQuestionView question(String id) {
		return cached("/questions/" + id, UriComponentsBuilder.newInstance(), Duration.ofMinutes(10),
				new TypeReference<RemoteQuestionView>() {
				});
	}

	private <T> T cached(String path, UriComponentsBuilder builder, Duration ttl, TypeReference<T> type) {
		String uri = builder.build().toUriString();
		String key = path + "?" + uri;
		CacheEntry entry = cache.get(key);
		if (entry != null && entry.expireAt > System.currentTimeMillis()) {
			return objectMapper.convertValue(entry.value, type);
		}
		Object data = get(path, builder);
		if (cache.size() > MAX_CACHE_ENTRIES) {
			cache.clear();
		}
		cache.put(key, new CacheEntry(data, System.currentTimeMillis() + ttl.toMillis()));
		return objectMapper.convertValue(data, type);
	}

	private Object get(String path, UriComponentsBuilder builder) {
		HttpHeaders headers = new HttpHeaders();
		headers.set("X-Research-Token", token);
		String url = baseUrl + "/open/research/v1" + path + builder.build().toUriString();
		try {
			ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers),
					Map.class);
			Map<String, Object> body = response.getBody();
			if (body == null) {
				throw new BizException(HttpStatus.BAD_GATEWAY, "主站返回为空");
			}
			Object code = body.get("code");
			if (code instanceof Number && ((Number) code).intValue() != 200) {
				throw new BizException(HttpStatus.BAD_GATEWAY,
						String.valueOf(body.getOrDefault("message", "主站只读接口返回异常")));
			}
			return body.get("data");
		}
		catch (HttpStatusCodeException e) {
			log.warn("主站只读接口失败: {} {} {}", path, e.getStatusCode(), e.getResponseBodyAsString());
			throw new BizException(HttpStatus.BAD_GATEWAY, "主站只读接口返回异常");
		}
		catch (ResourceAccessException e) {
			log.warn("主站只读接口不可达: {} {}", path, e.getMessage());
			throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "主站不可用，暂时无法加载远端数据");
		}
	}

	private static void append(UriComponentsBuilder builder, String name, String value) {
		if (StringUtils.hasText(value)) {
			builder.queryParam(name, value.trim());
		}
	}

	private record CacheEntry(Object value, long expireAt) {
	}

}
