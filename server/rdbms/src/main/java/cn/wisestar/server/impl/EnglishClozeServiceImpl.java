package cn.wisestar.server.impl;

import cn.wisestar.server.core.constant.AiPromptKeys;
import cn.wisestar.server.core.uitls.AiEndpointUtils;
import cn.wisestar.server.core.uitls.EnglishExplainHint;
import cn.wisestar.server.domain.dto.SystemInfo;
import cn.wisestar.server.domain.dto.english.EnglishClozeView;
import cn.wisestar.server.domain.model.EnglishScenarioPack;
import cn.wisestar.server.domain.model.EnglishSentence;
import cn.wisestar.server.domain.model.EnglishWord;
import cn.wisestar.server.mapper.EnglishScenarioPackMapper;
import cn.wisestar.server.mapper.EnglishSentenceMapper;
import cn.wisestar.server.mapper.EnglishWordMapper;
import cn.wisestar.server.service.EnglishClozeService;
import cn.wisestar.server.service.SystemService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import javax.validation.ValidationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 英语单元完形填空服务实现。
 *
 * <p>首次读取某单元时，把单元核心单词与重点句子交给 AI，以「中考完形填空真题」为蓝本
 * 改编出一篇贴合本单元的短文，并挖 15 个空、每空给 4 个选项；结果缓存进
 * {@code t_english_scenario_pack.cloze_content}，后续直接读取，避免重复调用。</p>
 *
 * <p>短文正文用 {@code {{1}}}~{@code {{15}}} 标记空位，前端据此渲染带编号空位的文章，
 * 右侧按空号展示 4 选 1 选项。</p>
 *
 * @author wisestar
 * @date 2026/12/01
 */
@Slf4j
@Service
public class EnglishClozeServiceImpl implements EnglishClozeService {

	private static final String DEFAULT_MODEL = "deepseek-chat";

	/** 每篇空数（需求口径：15 空） */
	private static final int BLANK_TOTAL = 15;

	/** 每空选项数 */
	private static final int OPTION_TOTAL = 4;

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*(\\d+)\\s*\\}\\}");

	private static final Pattern HAS_CJK = Pattern.compile("[\\u4e00-\\u9fa5]");

	private final SystemService systemService;
	private final EnglishScenarioPackMapper packMapper;
	private final EnglishWordMapper wordMapper;
	private final EnglishSentenceMapper sentenceMapper;
	private final ObjectMapper objectMapper;
	private final ObjectMapper lenientMapper;
	private final RestTemplate restTemplate;

	public EnglishClozeServiceImpl(SystemService systemService, EnglishScenarioPackMapper packMapper,
			EnglishWordMapper wordMapper, EnglishSentenceMapper sentenceMapper) {
		this.systemService = systemService;
		this.packMapper = packMapper;
		this.wordMapper = wordMapper;
		this.sentenceMapper = sentenceMapper;
		this.objectMapper = new ObjectMapper();
		this.lenientMapper = new ObjectMapper()
				.configure(JsonParser.Feature.ALLOW_TRAILING_COMMA, true)
				.configure(JsonParser.Feature.ALLOW_SINGLE_QUOTES, true)
				.configure(JsonParser.Feature.ALLOW_UNQUOTED_FIELD_NAMES, true)
				.configure(JsonParser.Feature.ALLOW_COMMENTS, true)
				.configure(JsonParser.Feature.ALLOW_UNQUOTED_CONTROL_CHARS, true)
				.configure(JsonParser.Feature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER, true);
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(15_000);
		factory.setReadTimeout(600_000);
		this.restTemplate = new RestTemplate(factory);
	}

	@Override
	public List<EnglishClozeView> getClozes(String version, String grade, String term, String unit) {
		requireText(version, "教材版本");
		requireText(grade, "年级");
		requireText(term, "册别");
		requireText(unit, "单元");
		EnglishScenarioPack pack = findPack(version, grade, term, unit);
		if (pack != null && StringUtils.hasText(pack.getClozeContent())) {
			List<EnglishClozeView> cached = parseCached(pack.getClozeContent());
			if (!cached.isEmpty()) {
				return shuffleBlankOptions(cached);
			}
		}
		return generateArticles(version, grade, term, unit, 2);
	}

	@Override
	public List<EnglishClozeView> generateArticles(String version, String grade, String term, String unit,
			int count) {
		requireText(version, "教材版本");
		requireText(grade, "年级");
		requireText(term, "册别");
		requireText(unit, "单元");
		int total = Math.max(1, Math.min(3, count));
		List<EnglishClozeView> articles = new ArrayList<>();
		List<String> avoid = new ArrayList<>();
		for (int no = 1; no <= total; no++) {
			EnglishClozeView view = null;
			RuntimeException lastError = null;
			for (int attempt = 0; attempt < 5; attempt++) {
				try {
					EnglishClozeView candidate = generateOnce(grade, unit, avoid);
					if (!tooSimilar(candidate, articles)) {
						view = candidate;
						break;
					}
				}
				catch (RuntimeException e) {
					lastError = e;
					log.warn("english cloze attempt {} failed: {}", attempt + 1, e.getMessage());
					if (isRateLimited(e) && attempt < 4) {
						try {
							Thread.sleep(5_000L * (attempt + 1));
						}
						catch (InterruptedException interrupted) {
							Thread.currentThread().interrupt();
							break;
						}
					}
				}
			}
			if (view == null) {
				if (!articles.isEmpty()) {
					log.warn("english cloze: 第 {} 篇生成失败，保留已成功的 {} 篇", no, articles.size());
					break;
				}
				if (lastError != null) {
					throw lastError;
				}
				view = generateOnce(grade, unit, avoid);
			}
			view.setArticleNo(no);
			if (StringUtils.hasText(view.getTitle())) {
				avoid.add(view.getTitle());
			}
			articles.add(view);
		}
		saveArticles(version, grade, term, unit, articles);
		return shuffleBlankOptions(articles);
	}

	/** 打乱每空的选项顺序；正确项位置按空内容稳定乱序。 */
	private List<EnglishClozeView> shuffleBlankOptions(List<EnglishClozeView> articles) {
		for (EnglishClozeView article : articles) {
			fillExplainHints(article);
			for (EnglishClozeView.Blank blank : article.getBlanks()) {
				String key = "cloze:" + article.getTitle() + ":" + blank.getNo() + ":"
						+ String.join("|", blank.getOptions());
				blank.setAnswerIndex(EnglishOptionShuffler.shuffle(blank.getOptions(),
						blank.getAnswerIndex(), key));
			}
		}
		return articles;
	}

	private EnglishScenarioPack findPack(String version, String grade, String term, String unit) {
		return packMapper.selectOne(Wrappers.<EnglishScenarioPack>lambdaQuery()
				.eq(EnglishScenarioPack::getVersion, version)
				.eq(EnglishScenarioPack::getGrade, grade)
				.eq(EnglishScenarioPack::getTerm, term)
				.eq(EnglishScenarioPack::getUnit, unit)
				.last("limit 1"));
	}

	/** 与已生成篇目比对标题/开头，避免同单元多篇高度雷同。 */
	private boolean tooSimilar(EnglishClozeView candidate, List<EnglishClozeView> existing) {
		if (candidate == null || !StringUtils.hasText(candidate.getPassage())) {
			return true;
		}
		String head = normalizeText(candidate.getPassage());
		head = head.length() > 80 ? head.substring(0, 80) : head;
		for (EnglishClozeView article : existing) {
			if (StringUtils.hasText(candidate.getTitle())
					&& normalizeText(candidate.getTitle()).equals(normalizeText(article.getTitle()))) {
				return true;
			}
			String other = normalizeText(article.getPassage());
			other = other.length() > 80 ? other.substring(0, 80) : other;
			if (commonPrefixLength(head, other) >= 40) {
				return true;
			}
		}
		return false;
	}

	private int commonPrefixLength(String left, String right) {
		int limit = Math.min(left.length(), right.length());
		int i = 0;
		while (i < limit && left.charAt(i) == right.charAt(i)) {
			i++;
		}
		return i;
	}

	private String normalizeText(String text) {
		if (text == null) {
			return "";
		}
		return text.toLowerCase().replaceAll("\\{\\{\\s*\\d+\\s*\\}\\}", " ")
				.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
	}

	/** 整体覆盖写入单元完形内容（多篇）。 */
	private void saveArticles(String version, String grade, String term, String unit,
			List<EnglishClozeView> articles) {
		try {
			Map<String, Object> wrapper = new HashMap<>();
			wrapper.put("articles", articles);
			String json = objectMapper.writeValueAsString(wrapper);
			EnglishScenarioPack pack = findPack(version, grade, term, unit);
			if (pack == null) {
				pack = new EnglishScenarioPack();
				pack.setVersion(version);
				pack.setGrade(grade);
				pack.setTerm(term);
				pack.setUnit(unit);
				pack.setWordCount(0);
				pack.setPatternCount(0);
				pack.setClozeContent(json);
				packMapper.insert(pack);
			}
			else {
				pack.setClozeContent(json);
				packMapper.updateById(pack);
			}
		}
		catch (Exception e) {
			log.warn("english cloze cache save failed: {}", e.getMessage());
		}
	}

	/** 解析已缓存的完形内容，兼容单篇对象与 {@code {"articles":[...]}} 两种格式。 */
	private List<EnglishClozeView> parseCached(String json) {
		List<EnglishClozeView> result = new ArrayList<>();
		try {
			JsonNode root = parseTree(json);
			JsonNode articles = root.path("articles");
			if (articles.isArray()) {
				for (JsonNode node : articles) {
					EnglishClozeView view = lenientMapper.treeToValue(node, EnglishClozeView.class);
					fillExplainHints(view);
					result.add(view);
				}
			}
			else if (root.isObject()) {
				EnglishClozeView view = lenientMapper.treeToValue(root, EnglishClozeView.class);
				fillExplainHints(view);
				result.add(view);
			}
			result.sort((left, right) -> {
				int a = left.getArticleNo() == null ? Integer.MAX_VALUE : left.getArticleNo();
				int b = right.getArticleNo() == null ? Integer.MAX_VALUE : right.getArticleNo();
				return Integer.compare(a, b);
			});
		}
		catch (Exception e) {
			log.warn("english cloze cache parse failed, regenerate: {}", e.getMessage());
			result.clear();
		}
		return result;
	}

	/** 为每个空补充「考点 / 做题技巧」独立字段（不改动原解析文本）。 */
	private void fillExplainHints(EnglishClozeView view) {
		if (view == null || view.getBlanks() == null) {
			return;
		}
		for (EnglishClozeView.Blank blank : view.getBlanks()) {
			String[] hint = EnglishExplainHint.cloze(blank.getOptions(), blank.getExplanation());
			blank.setKnowledgePoint(hint[0]);
			blank.setTip(hint[1]);
		}
	}

	/** 判断是否为模型限流/过载，命中时在重试间退避等待。 */
	private boolean isRateLimited(RuntimeException e) {
		String msg = e.getMessage();
		if (msg == null) {
			return false;
		}
		return msg.contains("429") || msg.contains("访问量过大") || msg.contains("速率限制")
				|| msg.toLowerCase().contains("too many requests");
	}

	private EnglishClozeView generateOnce(String grade, String unit, List<String> avoid) {
		List<EnglishWord> words = wordMapper.selectList(Wrappers.<EnglishWord>lambdaQuery()
				.eq(EnglishWord::getGrade, grade)
				.eq(EnglishWord::getUnit, unit)
				.orderByAsc(EnglishWord::getSpell)
				.last("LIMIT 40"));
		List<EnglishSentence> sentences = sentenceMapper.selectList(Wrappers.<EnglishSentence>lambdaQuery()
				.eq(EnglishSentence::getGrade, grade)
				.eq(EnglishSentence::getUnit, unit)
				.orderByAsc(EnglishSentence::getSort)
				.last("LIMIT 30"));
		if (words.isEmpty() && sentences.isEmpty()) {
			throw new ValidationException("本单元暂无完形填空素材，请先完善单元单词与句子");
		}
		String content = postChat(buildUserPrompt(grade, unit, words, sentences, avoid), 0.5);
		return normalizeOrThrow(content);
	}

	/**
	 * 调一次大模型并原样返回文本内容。
	 */
	private String postChat(String userPrompt, double temperature) {
		SystemInfo.AiSetting aiSetting = systemService.getSystemAiSetting();
		if (aiSetting == null || aiSetting.getEnabled() == null || !aiSetting.getEnabled()) {
			throw new ValidationException("AI 服务未启用：请先在系统设置中开启 AI");
		}
		String token = aiSetting.getToken();
		if (!StringUtils.hasText(token)) {
			throw new ValidationException("AI Token 未配置：请先在系统设置中填写 AI 平台 Token");
		}
		String model = (aiSetting.getModels() != null && !aiSetting.getModels().isEmpty())
				? aiSetting.getModels().get(0) : DEFAULT_MODEL;
		try {
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.APPLICATION_JSON);
			headers.setBearerAuth(token.trim());
			List<Map<String, String>> messages = new ArrayList<>();
			messages.add(message("system", AiPromptKeys.resolve(aiSetting, AiPromptKeys.EN_CLOZE, null)));
			messages.add(message("user", userPrompt));
			Map<String, Object> body = new HashMap<>();
			body.put("model", model);
			body.put("messages", messages);
			body.put("temperature", temperature);
			body.put("max_tokens", 8192);
			body.put("stream", false);
			AiEndpointUtils.applyReasoningControl(body, model);
			JsonNode resp = objectMapper.readTree(restTemplate.postForObject(
					AiEndpointUtils.resolveChatUrl(aiSetting.getBaseUrl()),
					new HttpEntity<>(body, headers), String.class));
			JsonNode choices = resp.path("choices");
			if (choices.isArray() && choices.size() > 0) {
				String content = choices.get(0).path("message").path("content").asText("");
				if (StringUtils.hasText(content)) {
					return content;
				}
			}
			throw new ValidationException("AI 返回内容为空，请稍后重试");
		}
		catch (ValidationException e) {
			throw e;
		}
		catch (Exception e) {
			log.error("english cloze generate failed: {}", e.getMessage(), e);
			throw new ValidationException("完形填空生成失败：" + e.getMessage());
		}
	}

	private EnglishClozeView normalizeOrThrow(String raw) {
		try {
			return normalize(raw);
		}
		catch (ValidationException e) {
			throw e;
		}
		catch (Exception e) {
			throw new ValidationException("完形填空解析失败：" + e.getMessage());
		}
	}

	/**
	 * 宽松解析 AI 返回的 JSON：先直接解析，失败则做轻量修复（去尾逗号、统一弯引号）后重试。
	 */
	private JsonNode parseTree(String text) throws Exception {
		try {
			return lenientMapper.readTree(text);
		}
		catch (Exception first) {
			return lenientMapper.readTree(repairJson(text));
		}
	}

	private String repairJson(String text) {
		String repaired = text.replace('\uFEFF', ' ').trim();
		repaired = escapeStrayQuotes(repaired);
		repaired = repaired.replaceAll(",\\s*([}\\]])", "$1");
		return repaired;
	}

	/**
	 * 修复字符串值里未转义的双引号：正常引号后面紧跟 , : } ] 或结尾，否则视为内容引号并转义。
	 */
	private String escapeStrayQuotes(String s) {
		StringBuilder out = new StringBuilder(s.length() + 32);
		boolean inString = false;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (!inString) {
				out.append(c);
				if (c == '"') {
					inString = true;
				}
				continue;
			}
			if (c == '\\') {
				out.append(c);
				if (i + 1 < s.length()) {
					out.append(s.charAt(i + 1));
					i++;
				}
				continue;
			}
			if (c == '"') {
				int j = i + 1;
				while (j < s.length() && Character.isWhitespace(s.charAt(j))) {
					j++;
				}
				char next = j < s.length() ? s.charAt(j) : '\0';
				if (next == '\0' || next == ',' || next == '}' || next == ']' || next == ':') {
					out.append('"');
					inString = false;
				}
				else {
					out.append("\\\"");
				}
				continue;
			}
			out.append(c);
		}
		return out.toString();
	}

	private String buildUserPrompt(String grade, String unit, List<EnglishWord> words,
			List<EnglishSentence> sentences, List<String> avoid) {
		StringBuilder sb = new StringBuilder();
		sb.append("请以「中考英语完形填空真题」为蓝本，改编出一篇贴合下面单元、并挖 ").append(BLANK_TOTAL)
				.append(" 个空的完形填空：\n");
		sb.append("年级：").append(grade).append("\n");
		sb.append("单元：").append(unit).append("\n");
		sb.append("核心单词：\n");
		for (EnglishWord word : words) {
			if (StringUtils.hasText(word.getSpell())) {
				sb.append("- ").append(word.getSpell());
				if (StringUtils.hasText(word.getMeaning())) {
					sb.append("（").append(cleanMeaning(word.getMeaning())).append("）");
				}
				sb.append("\n");
			}
		}
		sb.append("重点句式（仅作结构参考，内容必须按故事改写，不要整句照抄）：\n");
		for (EnglishSentence sentence : sentences) {
			if (StringUtils.hasText(sentence.getEn())) {
				sb.append("- ").append(sentence.getEn());
				if (StringUtils.hasText(sentence.getZh())) {
					sb.append("（").append(sentence.getZh()).append("）");
				}
				sb.append("\n");
			}
		}
		if (avoid != null && !avoid.isEmpty()) {
			sb.append("\n本单元已有以下完形，必须换一个主角、场景与主线，禁止复用这些标题或开头：\n");
			for (String item : avoid) {
				sb.append("- ").append(item).append("\n");
			}
		}
		sb.append("\n【写作硬性要求】\n");
		sb.append("1) 写成一篇有完整主线的记叙文或说明文：开头交代时间/地点/人物，中间按一条线发展，结尾收束；"
				+ "全篇只允许一个叙述者、一个主要场景，不得中途换主角或跳话题。\n");
		sb.append("2) 以近年中考完形填空常见的成长、助人、坚持、亲情、校园生活等题材为蓝本进行改编，"
				+ "把上面的单元单词、重点句式自然融进情节，禁止逐条拼贴原句。\n");
		sb.append("3) 词汇与语法难度符合该年级水平，避免超纲抽象词；全篇英文，禁止出现中文（中文只写在 passageZh 与 explanation）。\n");
		sb.append("\n【挖空与出题要求】\n");
		sb.append("1) 全文 220~280 词，篇幅要足够容纳 15 个空；全文必须且只能有 ").append(BLANK_TOTAL).append(" 个空，正文里 {{1}}、{{2}} … {{")
				.append(BLANK_TOTAL).append("}} 必须各出现一次；先写完这段带全部占位符的正文，再写 blanks 数组，"
				+ "两者数量必须都是 ").append(BLANK_TOTAL).append(" 且一一对应。\n");
		sb.append("2) 每个空给出 4 个选项、只有 1 个正确；干扰项必须与上下文语法一致但语义不符，"
				+ "不得出现「All of the above」「None of the above」或两个都说得通的选项。\n");
		sb.append("3) 选项文本不要带 A./B./C./D. 前缀；每题必须恰好 4 个互不相同的选项，正确项唯一。\n");
		sb.append("4) 每空的正确答案必须能由上下文唯一确定；解析用简短中文说明依据。\n");
		sb.append("\n请严格按下面的固定文本格式逐行输出，不要使用 JSON、不要加代码块或任何额外说明：\n");
		sb.append("TITLE: 短文标题(中文简短)\n");
		sb.append("PASSAGE: 含 {{1}} … {{").append(BLANK_TOTAL).append("}} 的英文短文（可分段，但每个占位符出现且仅出现一次）\n");
		sb.append("TRANSLATION: 短文中文参考译文\n");
		sb.append("BLANK 1: 选项A | 选项B | 选项C | 选项D | ANSWER: A | 解析: 简短中文解析\n");
		sb.append("BLANK 2: 选项A | 选项B | 选项C | 选项D | ANSWER: B | 解析: 简短中文解析\n");
		sb.append("……依次写到……\n");
		sb.append("BLANK ").append(BLANK_TOTAL).append(": 选项A | 选项B | 选项C | 选项D | ANSWER: A | 解析: 简短中文解析\n");
		sb.append("要求每个 BLANK 独占一行，共 ").append(BLANK_TOTAL).append(" 行；ANSWER 用 A/B/C/D 表示正确项。");
		return sb.toString();
	}

	private EnglishClozeView normalize(String raw) throws Exception {
		String text = stripFences(raw);
		if (isDelimited(text)) {
			return normalizeDelimited(text);
		}
		return normalizeJson(text);
	}

	private String stripFences(String raw) {
		String text = raw == null ? "" : raw.trim();
		if (text.contains("```")) {
			int first = text.indexOf("```");
			int last = text.lastIndexOf("```");
			if (last > first) {
				text = text.substring(first + 3, last).trim();
			}
			int newline = text.indexOf('\n');
			if (newline > 0) {
				String head = text.substring(0, newline).trim().toLowerCase();
				if (head.startsWith("json") || head.startsWith("text") || head.startsWith("txt")) {
					text = text.substring(newline + 1).trim();
				}
			}
		}
		return text;
	}

	private boolean isDelimited(String text) {
		String up = text.toUpperCase();
		return up.contains("BLANK 1") || up.contains("PASSAGE:") || up.contains("PASSAGE：");
	}

	private EnglishClozeView normalizeJson(String raw) throws Exception {
		String text = raw.trim();
		if (text.contains("```")) {
			int first = text.indexOf("```");
			int last = text.lastIndexOf("```");
			if (last > first) {
				text = text.substring(first + 3, last).trim();
			}
			int newline = text.indexOf('\n');
			if (newline > 0 && text.substring(0, newline).trim().toLowerCase().startsWith("json")) {
				text = text.substring(newline + 1).trim();
			}
		}
		int start = text.indexOf('{');
		int end = text.lastIndexOf('}');
		if (start >= 0 && end > start) {
			text = text.substring(start, end + 1);
		}
		JsonNode root = parseTree(text);
		EnglishClozeView view = new EnglishClozeView();
		view.setTitle(text(root, "title"));
		view.setPassage(normalizeMarkers(text(root, "passage", "text", "content")));
		view.setPassageZh(text(root, "passageZh", "translation", "zh"));
		view.setSource("中考真题改编");
		if (!StringUtils.hasText(view.getPassage())) {
			throw new ValidationException("AI 未返回短文内容，请重试");
		}
		if (HAS_CJK.matcher(view.getPassage()).find()) {
			throw new ValidationException("AI 短文混入中文，请重试");
		}
		Set<Integer> markers = new LinkedHashSet<>();
		Matcher matcher = PLACEHOLDER.matcher(view.getPassage());
		while (matcher.find()) {
			markers.add(Integer.parseInt(matcher.group(1)));
		}
		if (markers.size() != BLANK_TOTAL) {
			throw new ValidationException("完形空位数量应为 " + BLANK_TOTAL + "，实际 " + markers.size());
		}
		JsonNode blanks = firstNode(root, "blanks", "questions", "items");
		if (blanks == null || !blanks.isArray()) {
			throw new ValidationException("AI 未返回空位选项，请重试");
		}
		int parsedBlankCount = blanks.size();
		for (JsonNode node : blanks) {
			EnglishClozeView.Blank blank = new EnglishClozeView.Blank();
			blank.setNo(node.path("no").isNumber() ? node.path("no").asInt() : parseNo(node));
			blank.setExplanation(text(node, "explanation", "analysis"));
			JsonNode options = firstNode(node, "options", "choices");
			if (options != null && options.isArray()) {
				for (JsonNode option : options) {
					String value = option.isValueNode() ? option.asText("") : text(option, "text", "label", "value");
					value = stripOptionPrefix(value);
					if (StringUtils.hasText(value)) {
						blank.getOptions().add(value.trim());
					}
				}
			}
			String answer = text(node, "answer", "correct");
			int textIndex = indexOfAnswer(answer, blank.getOptions());
			JsonNode answerIndex = node.get("answerIndex");
			if (textIndex >= 0) {
				blank.setAnswerIndex(textIndex);
			}
			else if (answerIndex != null && answerIndex.isNumber()) {
				blank.setAnswerIndex(answerIndex.asInt());
			}
			else {
				blank.setAnswerIndex(-1);
			}
			boolean metaOption = blank.getOptions().stream()
					.anyMatch(option -> option.matches("(?i)^(all|none) of (the )?above.*"));
			boolean valid = blank.getNo() != null && blank.getNo() >= 1 && blank.getNo() <= BLANK_TOTAL
					&& blank.getOptions().size() == OPTION_TOTAL
					&& blank.getAnswerIndex() != null && blank.getAnswerIndex() >= 0
					&& blank.getAnswerIndex() < OPTION_TOTAL
					&& !metaOption
					&& new HashSet<>(blank.getOptions()).size() == OPTION_TOTAL
					&& blank.getOptions().stream().noneMatch(this::hasCjk);
			if (!valid) {
				continue;
			}
			view.getBlanks().add(blank);
		}
		view.getBlanks().sort((a, b) -> Integer.compare(a.getNo(), b.getNo()));
		if (view.getBlanks().size() != BLANK_TOTAL) {
			throw new ValidationException("AI 返回的有效空位 " + view.getBlanks().size() + " 个（共 "
					+ parsedBlankCount + " 个），应为 " + BLANK_TOTAL + " 个，请重试");
		}
		return view;
	}

	/**
	 * 解析行式文本格式（比 15 空的 JSON 更稳定，避免模型少转义引号导致解析失败）。
	 */
	private EnglishClozeView normalizeDelimited(String text) {
		String body = text.replace("\r\n", "\n").replace('\r', '\n');
		EnglishClozeView view = new EnglishClozeView();
		view.setTitle(firstValue(body, "TITLE", "标题"));
		view.setSource("中考真题改编");
		String passage = section(body, "PASSAGE",
				"TRANSLATION\\s*[:：]|BLANK\\s*\\d+\\s*[:：]");
		if (!StringUtils.hasText(passage)) {
			passage = section(body, "正文", "翻译\\s*[:：]|BLANK\\s*\\d+\\s*[:：]");
		}
		view.setPassage(normalizeMarkers(passage));
		view.setPassage(renumberPlaceholders(
				view.getPassage() == null ? null : view.getPassage().replaceAll("_{3,}", "{{0}}")));
		String translation = section(body, "TRANSLATION", "BLANK\\s*\\d+\\s*[:：]");
		if (!StringUtils.hasText(translation)) {
			translation = section(body, "翻译", "BLANK\\s*\\d+\\s*[:：]");
		}
		view.setPassageZh(translation);

		Matcher bm = Pattern.compile("(?im)^\\s*BLANK\\s*(\\d+)\\s*[:：]\\s*(.+)$").matcher(body);
		int parsedBlankCount = 0;
		while (bm.find()) {
			parsedBlankCount++;
			EnglishClozeView.Blank blank = new EnglishClozeView.Blank();
			blank.setNo(Integer.parseInt(bm.group(1)));
			String line = bm.group(2).trim();
			int ansPos = indexOfIgnoreCase(line, "ANSWER");
			int ansZh = line.indexOf("答案");
			if (ansZh >= 0 && (ansPos < 0 || ansZh < ansPos)) {
				ansPos = ansZh;
			}
			String optionsPart = ansPos >= 0 ? line.substring(0, ansPos) : line;
			String tail = ansPos >= 0 ? line.substring(ansPos) : "";
			blank.getOptions().addAll(splitOptions(optionsPart));
			Matcher am = Pattern.compile("(?:ANSWER|答案)\\s*[:：]?\\s*([A-Da-d]|[0-3])", Pattern.CASE_INSENSITIVE)
					.matcher(tail);
			if (am.find()) {
				String value = am.group(1);
				blank.setAnswerIndex(value.matches("[0-3]")
						? Integer.parseInt(value) : Character.toUpperCase(value.charAt(0)) - 'A');
			}
			else {
				blank.setAnswerIndex(-1);
			}
			Matcher em = Pattern.compile("(?:解析|说明|EXP\\w*)\\s*[:：]\\s*(.+)$", Pattern.CASE_INSENSITIVE)
					.matcher(tail);
			blank.setExplanation(em.find() ? em.group(1).trim() : null);
			if (blankValid(blank)) {
				view.getBlanks().add(blank);
			}
		}
		return finishView(view, parsedBlankCount);
	}

	private String firstValue(String body, String... labels) {
		for (String label : labels) {
			Matcher m = Pattern.compile("(?im)^\\s*" + Pattern.quote(label) + "\\s*[:：]\\s*(.+)$").matcher(body);
			if (m.find()) {
				return m.group(1).trim();
			}
		}
		return null;
	}

	/** 取某个标签到下一个停止标签之间的整段内容（支持多行）。 */
	private String section(String body, String label, String stopRegex) {
		Pattern p = Pattern.compile("(?ims)^\\s*" + Pattern.quote(label) + "\\s*[:：]\\s*(.*?)(?=^\\s*(?:"
				+ stopRegex + ")|\\z)");
		Matcher m = p.matcher(body);
		return m.find() ? m.group(1).trim() : "";
	}

	private int indexOfIgnoreCase(String text, String needle) {
		return text.toUpperCase().indexOf(needle.toUpperCase());
	}

	/** 按出现顺序把正文里的空位重新编号为 {{1}}~{{15}}，容忍模型编号重复或跳号。 */
	private String renumberPlaceholders(String passage) {
		if (passage == null) {
			return null;
		}
		Matcher matcher = PLACEHOLDER.matcher(passage);
		StringBuilder sb = new StringBuilder();
		int count = 0;
		int last = 0;
		while (matcher.find()) {
			count++;
			sb.append(passage, last, matcher.start()).append("{{").append(count).append("}}");
			last = matcher.end();
		}
		sb.append(passage.substring(last));
		if (count != BLANK_TOTAL) {
			throw new ValidationException("正文空位应为 " + BLANK_TOTAL + " 个，实际 " + count);
		}
		return sb.toString();
	}

	private boolean blankValid(EnglishClozeView.Blank blank) {
		boolean metaOption = blank.getOptions().stream()
				.anyMatch(option -> option.matches("(?i)^(all|none) of (the )?above.*"));
		return blank.getNo() != null && blank.getNo() >= 1 && blank.getNo() <= BLANK_TOTAL
				&& blank.getOptions().size() == OPTION_TOTAL
				&& blank.getAnswerIndex() != null && blank.getAnswerIndex() >= 0
				&& blank.getAnswerIndex() < OPTION_TOTAL
				&& !metaOption
				&& new HashSet<>(blank.getOptions()).size() == OPTION_TOTAL
				&& blank.getOptions().stream().noneMatch(this::hasCjk);
	}

	private EnglishClozeView finishView(EnglishClozeView view, int parsedBlankCount) {
		if (!StringUtils.hasText(view.getPassage())) {
			throw new ValidationException("AI 未返回短文内容，请重试");
		}
		if (HAS_CJK.matcher(view.getPassage()).find()) {
			throw new ValidationException("AI 短文混入中文，请重试");
		}
		Set<Integer> markers = new LinkedHashSet<>();
		Matcher matcher = PLACEHOLDER.matcher(view.getPassage());
		while (matcher.find()) {
			markers.add(Integer.parseInt(matcher.group(1)));
		}
		boolean allMarkers = markers.size() == BLANK_TOTAL;
		for (int i = 1; i <= BLANK_TOTAL; i++) {
			if (!markers.contains(i)) {
				allMarkers = false;
				break;
			}
		}
		if (!allMarkers) {
			throw new ValidationException("完形空位应为 " + BLANK_TOTAL + " 个（{{1}}~{{" + BLANK_TOTAL
					+ "}}），实际 " + markers.size());
		}
		view.getBlanks().sort((a, b) -> Integer.compare(a.getNo(), b.getNo()));
		if (view.getBlanks().size() != BLANK_TOTAL) {
			throw new ValidationException("AI 返回的有效空位 " + view.getBlanks().size() + " 个（共 "
					+ parsedBlankCount + " 个），应为 " + BLANK_TOTAL + " 个，请重试");
		}
		return view;
	}

	/** 兼容 AI 常见的几种空位标记写法，统一成 {{n}}。 */
	private String normalizeMarkers(String passage) {
		if (passage == null) {
			return null;
		}
		String result = passage;
		result = result.replaceAll("\\[\\s*(\\d+)\\s*\\]", "{{$1}}");
		result = result.replaceAll("\\(\\s*(\\d+)\\s*\\)", "{{$1}}");
		result = result.replaceAll("_{2,}\\s*(\\d+)\\s*_{2,}", "{{$1}}");
		result = result.replaceAll("\\{\\{\\s*(\\d+)\\s*\\}\\}", "{{$1}}");
		return result;
	}

	private Integer parseNo(JsonNode node) {
		for (String key : new String[] { "no", "index", "blankNo", "number", "id" }) {
			JsonNode value = node.get(key);
			if (value != null && value.isNumber()) {
				return value.asInt();
			}
			if (value != null && value.isTextual() && value.asText("").matches("\\d+")) {
				return Integer.parseInt(value.asText());
			}
		}
		return null;
	}

	private boolean hasCjk(String value) {
		return value != null && HAS_CJK.matcher(value).find();
	}

	private String cleanMeaning(String meaning) {
		if (meaning == null) {
			return "";
		}
		String value = meaning.trim();
		int cut = value.indexOf('；');
		if (cut < 0) {
			cut = value.indexOf(';');
		}
		if (cut > 0) {
			value = value.substring(0, cut);
		}
		return value.replaceAll("(?i)^\\s*(?:v|n|adj|adv|prep|pron|conj|num|art|phr|abbr|aux|interj)\\.\\s*", "")
				.trim();
	}

	/** 切分选项：优先按竖线（含全角），不足 4 个再按「A. / B.」字母序号兜底。 */
	private List<String> splitOptions(String optionsPart) {
		List<String> result = new ArrayList<>();
		String text = optionsPart == null ? "" : optionsPart.trim();
		if (!StringUtils.hasText(text)) {
			return result;
		}
		for (String part : text.split("[|｜]")) {
			addOption(result, part);
		}
		if (result.size() < OPTION_TOTAL) {
			List<String> byLetter = new ArrayList<>();
			for (String part : text.split("\\s+(?=[A-Da-d]\\s*[.、．)）]\\s)")) {
				addOption(byLetter, part);
			}
			if (byLetter.size() > result.size()) {
				result = byLetter;
			}
		}
		return result;
	}

	private void addOption(List<String> target, String raw) {
		String option = stripOptionPrefix(raw);
		if (StringUtils.hasText(option)) {
			target.add(option.trim());
		}
	}

	/** 去掉选项开头的字母序号前缀（AI 常写成「A. xxx」「b) xxx」）。 */
	private String stripOptionPrefix(String value) {
		if (value == null) {
			return "";
		}
		String text = value.trim();
		Matcher matcher = Pattern.compile("^[A-Da-d]\\s*[.、．:：)\\]]\\s*").matcher(text);
		return matcher.find() ? text.substring(matcher.end()).trim() : text;
	}

	private int indexOfAnswer(String answer, List<String> options) {
		if (!StringUtils.hasText(answer)) {
			return -1;
		}
		String value = answer.trim();
		for (int i = 0; i < options.size(); i++) {
			if (options.get(i).trim().equalsIgnoreCase(value)) {
				return i;
			}
		}
		String normalized = normalizeAnswerText(value);
		for (int i = 0; i < options.size(); i++) {
			if (normalizeAnswerText(options.get(i)).equals(normalized)) {
				return i;
			}
		}
		if (value.length() == 1) {
			char letter = Character.toUpperCase(value.charAt(0));
			if (letter >= 'A' && letter <= 'D') {
				return letter - 'A';
			}
		}
		return -1;
	}

	private String normalizeAnswerText(String value) {
		return value == null ? "" : value.trim().toLowerCase()
				.replaceAll("\\s+", " ")
				.replaceAll("^[\"'“”‘’]+|[\"'“”‘’]+$", "")
				.replaceAll("[.。!！?？]+$", "")
				.trim();
	}

	private Map<String, String> message(String role, String content) {
		Map<String, String> message = new HashMap<>();
		message.put("role", role);
		message.put("content", content);
		return message;
	}

	private JsonNode firstNode(JsonNode root, String... keys) {
		for (String key : keys) {
			JsonNode node = root.get(key);
			if (node != null && !node.isNull()) {
				return node;
			}
		}
		return null;
	}

	private String text(JsonNode node, String... keys) {
		JsonNode value = firstNode(node, keys);
		return value == null ? null : value.asText("");
	}

	private void requireText(String value, String name) {
		if (!StringUtils.hasText(value)) {
			throw new ValidationException(name + "不能为空");
		}
	}

}
