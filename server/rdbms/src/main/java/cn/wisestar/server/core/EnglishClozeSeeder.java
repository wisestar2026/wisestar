package cn.wisestar.server.core;

import cn.wisestar.server.domain.model.EnglishScenarioPack;
import cn.wisestar.server.mapper.EnglishScenarioPackMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 英语单元完形填空内容初始化器。
 *
 * <p>启动时把 {@code english/cloze-passages.json} 按单元写入情景内容包的
 * {@code cloze_content}，格式为 {@code {"articles":[...]}}；同单元多篇按 articleNo 排序。
 * 内容与资源一致时跳过，避免每次启动重复写库。资源缺失或为空时静默跳过，
 * 学员首次访问再由 {@code EnglishClozeService} 实时生成并缓存。</p>
 *
 * @author wisestar
 * @date 2026/12/01
 */
@Slf4j
@Component
@Order(9)
@RequiredArgsConstructor
public class EnglishClozeSeeder implements ApplicationRunner {

	private final EnglishScenarioPackMapper packMapper;

	private final ObjectMapper objectMapper;

	@Override
	public void run(ApplicationArguments args) {
		try {
			List<JsonNode> articles = loadArticles();
			if (articles.isEmpty()) {
				return;
			}
			Map<String, List<JsonNode>> groups = new LinkedHashMap<>();
			for (JsonNode article : articles) {
				String key = key(article.path("version").asText(), article.path("grade").asText(),
						article.path("term").asText(), article.path("unit").asText());
				groups.computeIfAbsent(key, k -> new ArrayList<>()).add(article);
			}
			int updated = 0;
			for (Map.Entry<String, List<JsonNode>> entry : groups.entrySet()) {
				List<JsonNode> group = entry.getValue();
				group.sort(Comparator.comparingInt(node -> node.path("articleNo").asInt()));
				JsonNode first = group.get(0);
				ObjectNode wrapper = objectMapper.createObjectNode();
				ArrayNode array = wrapper.putArray("articles");
				for (JsonNode article : group) {
					array.add(article);
				}
				String json = objectMapper.writeValueAsString(wrapper);
				EnglishScenarioPack pack = packMapper.selectOne(Wrappers.<EnglishScenarioPack>lambdaQuery()
						.eq(EnglishScenarioPack::getVersion, first.path("version").asText())
						.eq(EnglishScenarioPack::getGrade, first.path("grade").asText())
						.eq(EnglishScenarioPack::getTerm, first.path("term").asText())
						.eq(EnglishScenarioPack::getUnit, first.path("unit").asText())
						.last("limit 1"));
				if (pack == null) {
					pack = new EnglishScenarioPack();
					pack.setVersion(first.path("version").asText());
					pack.setGrade(first.path("grade").asText());
					pack.setTerm(first.path("term").asText());
					pack.setUnit(first.path("unit").asText());
					pack.setWordCount(0);
					pack.setPatternCount(0);
					pack.setClozeContent(json);
					packMapper.insert(pack);
					updated++;
				}
				else {
					// 已有内容只追加带 exam 标记的真题篇目，保留后台人工维护的完形内容
					String merged = mergeExamArticles(pack.getClozeContent(), group);
					if (!merged.equals(pack.getClozeContent())) {
						pack.setClozeContent(merged);
						packMapper.updateById(pack);
						updated++;
					}
				}
			}
			if (updated > 0) {
				log.info("英语完形填空内容初始化完成：更新 {} 个单元", updated);
			}
		}
		catch (Exception e) {
			log.warn("英语完形填空内容初始化失败：{}", e.getMessage());
		}
	}

	private String mergeExamArticles(String existingJson, List<JsonNode> group) throws Exception {
		List<JsonNode> merged = new ArrayList<>();
		if (existingJson != null && !existingJson.isBlank()) {
			JsonNode root = objectMapper.readTree(existingJson);
			if (root != null && root.path("articles").isArray()) {
				root.path("articles").forEach(merged::add);
			}
		}
		java.util.Set<String> examSignatures = new java.util.HashSet<>();
		for (JsonNode article : group) {
			if (article.path("exam").asBoolean()) {
				examSignatures.add(signature(article));
			}
		}
		// 真题以 classpath 资源为准：资源中已删除的真题从库内移除，非真题内容保持不动
		boolean changed = merged.removeIf(node -> node.path("exam").asBoolean()
				&& !examSignatures.contains(signature(node)));
		java.util.Set<String> signatures = new java.util.HashSet<>();
		for (JsonNode node : merged) {
			signatures.add(signature(node));
		}
		for (JsonNode article : group) {
			if (!article.path("exam").asBoolean()) {
				continue;
			}
			if (signatures.add(signature(article))) {
				merged.add(article);
				changed = true;
			}
		}
		if (!changed && existingJson != null && !existingJson.isBlank()) {
			return existingJson;
		}
		merged.sort(Comparator.comparingInt(node -> node.path("articleNo").asInt()));
		ObjectNode wrapper = objectMapper.createObjectNode();
		ArrayNode array = wrapper.putArray("articles");
		for (JsonNode node : merged) {
			array.add(node);
		}
		return objectMapper.writeValueAsString(wrapper);
	}

	private String signature(JsonNode node) {
		return node.toString();
	}

	private List<JsonNode> loadArticles() throws Exception {
		List<JsonNode> result = new ArrayList<>();
		ClassPathResource resource = new ClassPathResource("english/cloze-passages.json");
		if (!resource.exists()) {
			return result;
		}
		try (InputStream in = resource.getInputStream()) {
			JsonNode root = objectMapper.readTree(in);
			if (root != null && root.isArray()) {
				for (JsonNode node : root) {
					result.add(node);
				}
			}
		}
		return result;
	}

	private String key(String version, String grade, String term, String unit) {
		return version + "|" + grade + "|" + term + "|" + unit;
	}

}
