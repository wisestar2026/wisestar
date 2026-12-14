package cn.wisestar.server.impl;

import cn.wisestar.server.core.uitls.EnglishDifficultyUtil;
import cn.wisestar.server.domain.dto.SurveySchema;
import cn.wisestar.server.domain.model.EnglishGrammar;
import cn.wisestar.server.domain.model.EnglishSentence;
import cn.wisestar.server.domain.model.EnglishWord;
import cn.wisestar.server.mapper.EnglishGrammarMapper;
import cn.wisestar.server.mapper.EnglishSentenceMapper;
import cn.wisestar.server.mapper.EnglishWordMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 英语单元融合题派生器。
 *
 * <p>不依赖管理端重新生成内容包，直接从单元句子、单词、语法例句派生三类题目：</p>
 * <ul>
 *   <li>单词：以单元重点句为题干，挖空句中的核心单词，给出四词词库；</li>
 *   <li>句式：原句短语挖空、换人称改写、生活情景选课本原句；</li>
 *   <li>语法：从本单元语法例句中挖出 am/is/are、do/does、情态动词、冠词、介词等语法词。</li>
 * </ul>
 *
 * <p>所有题目的内容键只依赖单元内稳定 ID 与题型的组合，保证组卷与交卷回读一致。</p>
 *
 * @author wisestar
 * @date 2026/10/18
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnglishFusionQuestionFactory {

	private static final Pattern WORD_TOKEN = Pattern.compile("[A-Za-z][A-Za-z'’\\-]*");

	private static final Pattern BE = Pattern.compile("\\b(am|is|are|was|were)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern MODAL = Pattern.compile("\\b(can|could|should|must|may|will|would)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern DO = Pattern.compile("\\b(do|does|did)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern ARTICLE = Pattern.compile("\\b(a|an|the)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern PREPOSITION = Pattern.compile(
			"\\b(next to|behind|under|about|near|from|with|for|in|on|at|by|to|of)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern PRONOUN = Pattern.compile(
			"\\b(i|you|he|she|it|we|they|my|your|his|her|its|our|their|this|that|these|those)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern PHRASE = Pattern.compile(
			"\\b(?:next to|behind|under|about|near|from|with|for|in|on|at|by|to)\\s+"
					+ "[A-Za-z][A-Za-z'’\\-]*(?:\\s+[A-Za-z][A-Za-z'’\\-]*){0,3}(?=[,.!?;]|$)");

	private static final Set<String> STOPWORDS = new HashSet<>(Arrays.asList(
			"a", "an", "the", "and", "or", "but", "so", "because", "if", "then",
			"is", "am", "are", "was", "were", "be", "do", "does", "did", "can", "could",
			"should", "must", "may", "will", "would", "have", "has", "had",
			"i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them",
			"my", "your", "his", "its", "our", "their", "this", "that", "these", "those",
			"in", "on", "at", "by", "with", "for", "to", "from", "of", "under", "behind",
			"near", "about", "some", "any", "much", "many", "very", "too", "not", "no", "yes",
			"what", "where", "who", "whose", "how", "why", "when", "here", "there",
			"don't", "doesn't", "didn't", "isn't", "aren't", "can't", "shouldn't", "i'm",
			"let's", "please", "thanks", "thank", "hello", "hi", "good", "nice", "ok", "okay"));

	private static final Set<String> VERBS = new HashSet<>(Arrays.asList(
			"eat", "drink", "have", "like", "love", "want", "need", "go", "come", "play", "read",
			"write", "draw", "sing", "dance", "run", "jump", "swim", "walk", "talk", "speak",
			"watch", "see", "look", "listen", "buy", "take", "bring", "give", "make", "get",
			"put", "open", "close", "stand", "sit", "help", "work", "study", "learn", "teach",
			"live", "stay", "visit", "clean", "wash", "cook", "ride", "drive", "fly", "use",
			"know", "think", "say", "tell", "ask", "answer", "start", "finish", "try", "wear",
			"carry", "catch", "find", "turn", "show", "share", "choose", "send", "wait", "wake"));

	private static final Map<String, String> IRREGULAR_THIRD = Map.of(
			"have", "has", "go", "goes", "do", "does", "be", "is", "say", "says");

	private static final Map<String, String> IRREGULAR_PAST = pairs(
			"go", "went", "do", "did", "have", "had", "eat", "ate", "drink", "drank",
			"come", "came", "see", "saw", "take", "took", "bring", "brought", "buy", "bought",
			"make", "made", "get", "got", "give", "gave", "write", "wrote", "read", "read",
			"run", "ran", "swim", "swam", "fly", "flew", "say", "said", "tell", "told",
			"think", "thought", "find", "found", "wear", "wore", "ride", "rode", "become", "became",
			"begin", "began", "break", "broke", "build", "built", "catch", "caught", "choose", "chose",
			"cost", "cost", "cut", "cut", "draw", "drew", "drive", "drove", "fall", "fell",
			"feel", "felt", "fight", "fought", "forget", "forgot", "grow", "grew", "hear", "heard",
			"hold", "held", "keep", "kept", "know", "knew", "leave", "left", "lend", "lent",
			"let", "let", "lose", "lost", "meet", "met", "pay", "paid", "put", "put",
			"send", "sent", "set", "set", "sing", "sang", "sit", "sat", "sleep", "slept",
			"speak", "spoke", "spend", "spent", "stand", "stood", "steal", "stole", "teach", "taught",
			"throw", "threw", "understand", "understood", "wake", "woke", "win", "won", "hang", "hung",
			"hurt", "hurt", "mean", "meant", "rise", "rose", "shake", "shook", "shut", "shut",
			"spread", "spread", "sell", "sold", "show", "showed", "smell", "smelt", "sweep", "swept",
			"feed", "fed", "lead", "led", "light", "lit", "seek", "sought", "strike", "struck",
			"bear", "bore", "beat", "beat", "bind", "bound", "bite", "bit", "blow", "blew",
			"burn", "burnt", "deal", "dealt", "dig", "dug", "dream", "dreamt", "freeze", "froze",
			"hide", "hid", "hit", "hit", "kneel", "knelt", "lay", "laid", "quit", "quit",
			"ring", "rang", "sink", "sank", "slide", "slid", "stick", "stuck", "sting", "stung",
			"tear", "tore");

	private static final Map<String, String> PAST_PARTICIPLE = pairs(
			"be", "been", "go", "gone", "do", "done", "have", "had", "eat", "eaten", "drink", "drunk",
			"come", "come", "see", "seen", "take", "taken", "bring", "brought", "buy", "bought",
			"make", "made", "get", "got", "give", "given", "write", "written", "read", "read",
			"run", "run", "swim", "swum", "fly", "flown", "say", "said", "tell", "told",
			"think", "thought", "find", "found", "wear", "worn", "ride", "ridden", "become", "become",
			"begin", "begun", "break", "broken", "build", "built", "catch", "caught", "choose", "chosen",
			"cost", "cost", "cut", "cut", "draw", "drawn", "drive", "driven", "fall", "fallen",
			"feel", "felt", "fight", "fought", "forget", "forgotten", "grow", "grown", "hear", "heard",
			"hold", "held", "keep", "kept", "know", "known", "leave", "left", "lend", "lent",
			"let", "let", "lose", "lost", "meet", "met", "pay", "paid", "put", "put",
			"send", "sent", "set", "set", "sing", "sung", "sit", "sat", "sleep", "slept",
			"speak", "spoken", "spend", "spent", "stand", "stood", "steal", "stolen", "teach", "taught",
			"throw", "thrown", "understand", "understood", "wake", "woken", "win", "won", "hang", "hung",
			"hurt", "hurt", "mean", "meant", "rise", "risen", "shake", "shaken", "shut", "shut",
			"spread", "spread", "sell", "sold", "show", "shown", "smell", "smelt", "sweep", "swept",
			"feed", "fed", "lead", "led", "light", "lit", "seek", "sought", "strike", "struck",
			"bear", "borne", "beat", "beaten", "bind", "bound", "bite", "bitten", "blow", "blown",
			"burn", "burnt", "deal", "dealt", "dig", "dug", "dream", "dreamt", "freeze", "frozen",
			"hide", "hidden", "hit", "hit", "kneel", "knelt", "lay", "laid", "quit", "quit",
			"ring", "rung", "sink", "sunk", "slide", "slid", "stick", "stuck", "sting", "stung",
			"tear", "torn");

	private static final Map<String, String> PAST_TO_BASE = reversePast();

	private static final Set<String> PARTICIPLE_TOKENS = new HashSet<>(PAST_PARTICIPLE.values());

	/** 以 -ed 结尾但属于形容词的词，避免被动语态误判。 */
	private static final Set<String> ED_ADJECTIVES = Set.of("tired", "excited", "interested", "bored",
			"surprised", "worried", "scared", "pleased", "married", "dressed", "crowded", "talented",
			"experienced", "retired", "wounded", "aged", "used", "closed", "opened", "finished");

	private static final Pattern MORE_MOST = Pattern.compile("\\b(more|most)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern RELATIVE = Pattern.compile("\\b(that|which|who|whose|whom)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern CLAUSE_MARKER = Pattern.compile("\\b(that|if|whether)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern WH_WORD = Pattern.compile("\\b(what|where|when|who|whose|how|why)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern CONJUNCTION = Pattern.compile(
			"\\b(and|but|because|although|though|until|unless|while|so|or|if)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern ORDINAL = Pattern.compile(
			"\\b(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|eleventh|twelfth|thirteenth|twentieth)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern REFLEXIVE = Pattern.compile(
			"\\b(myself|yourself|himself|herself|itself|ourselves|yourselves|themselves)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern INDEFINITE = Pattern.compile(
			"\\b(someone|anyone|everyone|nobody|somebody|anybody|everybody|something|anything|everything|nothing|somewhere|anywhere|everywhere|nowhere)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern THAN = Pattern.compile("\\b(than)\\b", Pattern.CASE_INSENSITIVE);

	/** 最高级前的定冠词：the + -est 形容词 / most。 */
	private static final Pattern SUPERLATIVE_THE = Pattern.compile(
			"\\b(the)\\s+([A-Za-z]+est|most)\\b", Pattern.CASE_INSENSITIVE);

	/** 以 -est 结尾但并非最高级的常见词，避免误挖 the。 */
	private static final Set<String> NON_SUPERLATIVE_EST = Set.of("interest", "interests", "honest",
			"forest", "forests", "harvest", "modest", "contest", "contests", "protest", "protests",
			"request", "requests", "suggest", "suggests", "arrest", "arrests", "digest", "invest",
			"invests", "chest", "chests", "vest", "vests", "rest", "rests", "west", "test", "tests",
			"nest", "nests", "guest", "guests", "earnest");

	private static final Set<String> SUBJECT_PRONOUNS = Set.of("i", "you", "he", "she", "it", "we", "they");

	private static final Pattern NUMERIC_ORDINAL = Pattern.compile(
			"\\b(\\d+)(?:st|nd|rd|th)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern OR_WORD = Pattern.compile("\\b(or)\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern AS_SOON_AS = Pattern.compile("\\bas\\s+soon\\s+as\\b", Pattern.CASE_INSENSITIVE);

	private static final Pattern EXCLAMATORY = Pattern.compile("^\\s*(what|how)\\b", Pattern.CASE_INSENSITIVE);

	/** 语法模块题量目标：按语法点挖空后，用单元句子补足到该数量。 */
	private static final int GRAMMAR_CLOZE_TARGET = 24;

	private static Map<String, String> pairs(String... values) {
		Map<String, String> map = new HashMap<>();
		for (int i = 0; i + 1 < values.length; i += 2) {
			map.put(values[i], values[i + 1]);
		}
		return Map.copyOf(map);
	}

	private static Map<String, String> reversePast() {
		Map<String, String> map = new HashMap<>();
		IRREGULAR_PAST.forEach((base, past) -> map.putIfAbsent(past, base));
		return Map.copyOf(map);
	}

	private final EnglishSentenceMapper sentenceMapper;

	private final EnglishWordMapper wordMapper;

	private final EnglishGrammarMapper grammarMapper;

	private final ObjectMapper objectMapper;

	/**
	 * 派生一个单元的三模块题目。
	 */
	public List<DerivedQuestion> build(String version, String grade, String term, String unit) {
		List<EnglishSentence> sentences = loadSentences(version, grade, term, unit);
		if (sentences.isEmpty()) {
			return Collections.emptyList();
		}
		List<EnglishWord> words = loadWords(version, grade, term, unit);
		List<EnglishGrammar> grammars = loadGrammars(grade, term, unit);
		List<DerivedQuestion> result = new ArrayList<>();
		Set<String> keys = new LinkedHashSet<>();
		result.addAll(wordCloze(version, grade, term, unit, sentences, words, keys));
		result.addAll(patternQuestions(version, grade, term, unit, sentences, words, keys));
		result.addAll(grammarQuestions(version, grade, term, unit, grammars, sentences, keys));
		return result;
	}

	private List<EnglishSentence> loadSentences(String version, String grade, String term, String unit) {
		return sentenceMapper.selectList(Wrappers.<EnglishSentence>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishSentence::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishSentence::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishSentence::getTerm, term)
				.eq(EnglishSentence::getUnit, unit)
				.orderByAsc(EnglishSentence::getSort)
				.orderByAsc(EnglishSentence::getId));
	}

	private List<EnglishWord> loadWords(String version, String grade, String term, String unit) {
		return wordMapper.selectList(Wrappers.<EnglishWord>lambdaQuery()
				.eq(StringUtils.hasText(version), EnglishWord::getVersion, version)
				.eq(StringUtils.hasText(grade), EnglishWord::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishWord::getTerm, term)
				.eq(EnglishWord::getUnit, unit)
				.orderByAsc(EnglishWord::getId));
	}

	private List<EnglishGrammar> loadGrammars(String grade, String term, String unit) {
		return grammarMapper.selectList(Wrappers.<EnglishGrammar>lambdaQuery()
				.eq(StringUtils.hasText(grade), EnglishGrammar::getGrade, grade)
				.eq(StringUtils.hasText(term), EnglishGrammar::getTerm, term)
				.eq(EnglishGrammar::getUnit, unit)
				.orderByAsc(EnglishGrammar::getSort)
				.orderByAsc(EnglishGrammar::getId));
	}

	// ============================ 单词：句内选词填空 ============================

	private List<DerivedQuestion> wordCloze(String version, String grade, String term, String unit,
			List<EnglishSentence> sentences, List<EnglishWord> words, Set<String> keys) {
		List<DerivedQuestion> result = new ArrayList<>();
		Map<String, EnglishWord> unitWords = new HashMap<>();
		for (EnglishWord word : words) {
			if (word != null && StringUtils.hasText(word.getSpell())) {
				unitWords.put(word.getSpell().trim().toLowerCase(Locale.ROOT), word);
			}
		}
		Set<String> pool = new LinkedHashSet<>();
		for (EnglishSentence sentence : sentences) {
			for (String part : splitSentences(sentence.getEn())) {
				pool.addAll(contentWords(part));
			}
		}
		unitWords.keySet().forEach(pool::add);

		int index = 0;
		for (EnglishSentence sentence : sentences) {
			for (String part : splitSentences(sentence.getEn())) {
				List<String> candidates = rankedWords(part, unitWords);
				if (candidates.isEmpty()) {
					continue;
				}
				String target = candidates.get(0);
				String key = contentKey("word", version, grade, term, unit, sentence.getId(), target);
				if (!keys.add(key)) {
					continue;
				}
				String blanked = blankOut(part, target);
				if (blanked == null) {
					continue;
				}
				List<String> bank = wordBank(target, pool, unitWords, key);
				if (bank.size() < 4) {
					continue;
				}
				String zh = StringUtils.hasText(sentence.getZh()) ? sentence.getZh().trim() : "根据句意选择单词";
				String title = "选词填空：选择合适的单词补全句子。（" + String.join(" / ", bank) + "）\n"
						+ blanked + " （" + zh + "）";
				result.add(new DerivedQuestion(key, "单词", unit + "·单词", "选词填空",
						"词汇", "理解", difficulty(part, grade, EnglishDifficultyUtil.Demand.CUED, bank, target), title, SurveySchema.QuestionType.FillBlank,
						target, null, null, "根据句意和词库选择正确的单词。"));
				index++;
				// 每个句子最多派生两道单词题，避免同一句反复挖空。
				if (index % 2 == 0 && candidates.size() > 1) {
					String second = candidates.get(1);
					String secondKey = contentKey("word", version, grade, term, unit, sentence.getId(), second);
					String secondBlanked = blankOut(part, second);
					if (secondBlanked != null && keys.add(secondKey)) {
						List<String> secondBank = wordBank(second, pool, unitWords, secondKey);
						if (secondBank.size() >= 4) {
							String secondTitle = "选词填空：选择合适的单词补全句子。（" + String.join(" / ", secondBank) + "）\n"
									+ secondBlanked + " （" + zh + "）";
							result.add(new DerivedQuestion(secondKey, "单词", unit + "·单词", "选词填空",
									"词汇", "理解", difficulty(part, grade, EnglishDifficultyUtil.Demand.CUED, secondBank, second), secondTitle,
									SurveySchema.QuestionType.FillBlank, second, null, null,
									"根据句意和词库选择正确的单词。"));
						}
					}
				}
			}
		}
		return result;
	}

	private List<String> rankedWords(String sentence, Map<String, EnglishWord> unitWords) {
		List<String> candidates = contentWords(sentence);
		if (candidates.isEmpty()) {
			return candidates;
		}
		PriorityQueue<String> queue = new PriorityQueue<>((a, b) -> {
			int score = Integer.compare(scoreWord(b, unitWords), scoreWord(a, unitWords));
			return score != 0 ? score : a.compareToIgnoreCase(b);
		});
		queue.addAll(candidates);
		List<String> ranked = new ArrayList<>();
		while (!queue.isEmpty()) {
			ranked.add(queue.poll());
		}
		return ranked.size() > 3 ? ranked.subList(0, 3) : ranked;
	}

	private int scoreWord(String word, Map<String, EnglishWord> unitWords) {
		String lower = word.toLowerCase(Locale.ROOT);
		int score = 0;
		EnglishWord unitWord = unitWords.get(lower);
		if (unitWord == null) {
			for (Map.Entry<String, EnglishWord> entry : unitWords.entrySet()) {
				if (lower.equals(entry.getKey() + "s") || lower.equals(entry.getKey() + "es")) {
					unitWord = entry.getValue();
					break;
				}
			}
		}
		if (unitWord != null) {
			score += 100;
			String meaning = unitWord.getMeaning() == null ? "" : unitWord.getMeaning().trim();
			if (meaning.startsWith("n.")) {
				score += 20;
			}
			else if (meaning.startsWith("v.")) {
				score += 18;
			}
			else if (meaning.startsWith("adj.")) {
				score += 16;
			}
			else if (meaning.startsWith("adv.")) {
				score += 12;
			}
		}
		score += Math.min(word.length(), 10);
		return score;
	}

	private boolean isWordBankChoice(String word) {
		if (!StringUtils.hasText(word) || word.length() < 3) {
			return false;
		}
		// 词库只放实词，缩写（They're / won't）和功能词会破坏选词填空的干扰项质量。
		if (word.contains("'") || word.contains("’") || word.contains("-")) {
			return false;
		}
		return word.matches("[A-Za-z]+") && !STOPWORDS.contains(word.toLowerCase(Locale.ROOT));
	}

	private List<String> wordBank(String target, Set<String> pool, Map<String, EnglishWord> unitWords,
			String key) {
		List<String> candidates = new ArrayList<>();
		for (String word : pool) {
			if (!word.equalsIgnoreCase(target) && isWordBankChoice(word)) {
				candidates.add(word);
			}
		}
		if (candidates.size() < 3) {
			candidates.addAll(unitWords.keySet());
		}
		candidates.removeIf(word -> word.equalsIgnoreCase(target) || !isWordBankChoice(word));
		candidates = new ArrayList<>(new LinkedHashSet<>(candidates));
		Collections.shuffle(candidates, new Random(key.hashCode()));
		List<String> bank = new ArrayList<>();
		bank.add(target);
		for (String word : candidates) {
			if (!bank.contains(word)) {
				bank.add(word);
			}
			if (bank.size() >= 4) {
				break;
			}
		}
		Collections.shuffle(bank, new Random(key.hashCode() * 31L));
		return bank;
	}

	// ============================ 句式：原句挖空 / 换人称 / 情景选句 ============================

	private List<DerivedQuestion> patternQuestions(String version, String grade, String term, String unit,
			List<EnglishSentence> sentences, List<EnglishWord> words, Set<String> keys) {
		List<DerivedQuestion> result = new ArrayList<>();
		Map<String, EnglishWord> unitWords = new HashMap<>();
		for (EnglishWord word : words) {
			if (word != null && StringUtils.hasText(word.getSpell())) {
				unitWords.put(word.getSpell().trim().toLowerCase(Locale.ROOT), word);
			}
		}
		List<String> originals = new ArrayList<>();
		for (EnglishSentence sentence : sentences) {
			originals.addAll(splitSentences(sentence.getEn()));
		}
		for (EnglishSentence sentence : sentences) {
			List<String> enParts = splitSentences(sentence.getEn());
			List<String> zhParts = splitSentencesZh(sentence.getZh());
			// 多句原文必须逐句对齐中文提示；对不上时退回整段中文，仅用于挖空题（空位唯一）。
			boolean aligned = zhParts.size() == enParts.size();
			for (int i = 0; i < enParts.size(); i++) {
				String part = enParts.get(i);
				String partZh = aligned ? zhParts.get(i) : sentence.getZh();
				String key = contentKey("pattern-cloze", version, grade, term, unit, sentence.getId(), part);
				if (keys.add(key)) {
					DerivedQuestion cloze = phraseCloze(key, grade, unit, part, partZh);
					if (cloze != null) {
						result.add(cloze);
					}
				}
				String personKey = contentKey("pattern-person", version, grade, term, unit,
						sentence.getId(), part);
				if (keys.add(personKey)) {
					DerivedQuestion person = personQuestion(personKey, grade, unit, part, unitWords);
					if (person != null) {
						result.add(person);
					}
				}
			}
		}
		int choiceCount = 0;
		for (EnglishSentence sentence : sentences) {
			List<String> enParts = splitSentences(sentence.getEn());
			List<String> zhParts = splitSentencesZh(sentence.getZh());
			boolean aligned = zhParts.size() == enParts.size();
			// 情景选句的选项都是单句，多句原文若中文没逐句对齐，一个中文提示会同时命中多个选项，
			// 造成「怎么选都对」。对不齐就整段跳过，只保留单句原文的情景题。
			if (!aligned && enParts.size() > 1) {
				continue;
			}
			for (int i = 0; i < enParts.size(); i++) {
				if (choiceCount >= 6) {
					break;
				}
				String part = enParts.get(i);
				String partZh = aligned ? zhParts.get(i) : sentence.getZh();
				String key = contentKey("pattern-choose", version, grade, term, unit, sentence.getId(), part);
				if (!keys.add(key)) {
					continue;
				}
				DerivedQuestion choose = sceneChoice(key, grade, unit, part, partZh, originals);
				if (choose != null) {
					result.add(choose);
					choiceCount++;
				}
			}
		}
		return result;
	}

	private DerivedQuestion phraseCloze(String key, String grade, String unit, String sentence, String zh) {
		String phrase = phraseToBlank(sentence);
		if (!StringUtils.hasText(phrase)) {
			return null;
		}
		String blanked = blankOut(sentence, phrase);
		if (blanked == null) {
			return null;
		}
		String cue = StringUtils.hasText(zh) ? zh.trim() : "补全句子";
		String title = "原句挖空：根据中文提示补全句子。\n" + blanked + "\n（" + cue + "）";
		return new DerivedQuestion(key, "句式", unit + "·句式", "原句挖空",
				"语用", "理解", difficulty(sentence, grade, EnglishDifficultyUtil.Demand.CUED, null, phrase), title, SurveySchema.QuestionType.FillBlank,
				phrase, null, null, "回看单元原句，注意固定搭配和语序。");
	}

	private String phraseToBlank(String sentence) {
		Matcher phrase = PHRASE.matcher(sentence);
		while (phrase.find()) {
			String value = phrase.group().trim();
			if (value.split("\\s+").length >= 2 && value.split("\\s+").length <= 5) {
				return value;
			}
		}
		// 没有介词短语时挖句尾 1~3 个词，但不能把整句都挖空。
		String[] words = sentence.replaceAll("[.!?]+$", "").trim().split("\\s+");
		for (int size = Math.min(3, words.length - 1); size >= 1; size--) {
			String value = String.join(" ", Arrays.copyOfRange(words, words.length - size, words.length));
			if (!allStopwords(value)) {
				return value;
			}
		}
		return null;
	}

	private DerivedQuestion personQuestion(String key, String grade, String unit, String sentence,
			Map<String, EnglishWord> unitWords) {
		if (sentence.length() < 6 || sentence.endsWith("?") || sentence.endsWith("？")) {
			return null;
		}
		String expanded = expandContractions(sentence.trim());
		Matcher matcher = Pattern.compile("^(I|We|You|They|He|She|It)\\s+(.+)$", Pattern.CASE_INSENSITIVE)
				.matcher(expanded);
		if (!matcher.find()) {
			return null;
		}
		String subject = matcher.group(1);
		String rest = matcher.group(2).trim();
		String first = rest.split("\\s+")[0];
		String lowerFirst = first.toLowerCase(Locale.ROOT)
				.replaceAll("[.!?,;:]$", "");
		String targetSubject = isThirdPerson(subject) ? "They" : "He";
		String verb;
		String answer;
		String hint;
		if (Arrays.asList("am", "is", "are", "was", "were").contains(lowerFirst)) {
			answer = isThirdPerson(subject) ? "are" : "is";
			verb = lowerFirst;
			hint = "be 动词要跟着主语变化。";
		}
		else if ("have".equals(lowerFirst) || "has".equals(lowerFirst)) {
			answer = isThirdPerson(subject) ? "have" : "has";
			verb = lowerFirst;
			hint = "主语变成第三人称单数后，have 要变成 has。";
		}
		else if (VERBS.contains(lowerFirst) || isUnitVerb(lowerFirst, unitWords)) {
			verb = lowerFirst;
			answer = isThirdPerson(subject) ? baseForm(verb) : thirdPerson(verb);
			if (isThirdPerson(subject) && answer.equals(verb)) {
				return null;
			}
			hint = "一般现在时中，主语是第三人称单数时动词加 -s/-es。";
		}
		else {
			return null;
		}
		if (!rest.startsWith(first)) {
			return null;
		}
		String afterVerb = rest.substring(first.length()).trim();
		// 复数主语改成单数主语时，若表语是复数名词（friends / twins 等），改写后语义不成立，直接跳过。
		if (("am".equals(lowerFirst) || "are".equals(lowerFirst)) && !afterVerb.isEmpty()) {
			String predicate = afterVerb.split("\\s+")[0].toLowerCase(Locale.ROOT);
			if (predicate.length() > 3 && predicate.endsWith("s")) {
				return null;
			}
		}
		String blanked = targetSubject + " _____" + (afterVerb.isEmpty() ? "" : " " + afterVerb);
		String title = "换人称改写：把原句中的 " + subject + " 换成 " + targetSubject
				+ "，填写正确的动词形式。\n原句：" + sentence.trim() + "\n改写：" + blanked;
		return new DerivedQuestion(key, "句式", unit + "·句式", "换人称改写",
				"语法", "应用", difficulty(sentence, grade, EnglishDifficultyUtil.Demand.APPLICATION, null, answer), title, SurveySchema.QuestionType.FillBlank,
				answer, null, null, hint);
	}

	private DerivedQuestion sceneChoice(String key, String grade, String unit, String sentence, String zh,
			List<String> originals) {
		// 课本种子把多个可选说法用斜杠压成一句（Are they pandas/elephants?），这种句子做情景题既不像
		// 正常选项，也无法确定唯一中文对应，整题跳过。
		if (sentence.contains("/")) {
			return null;
		}
		List<String> options = new ArrayList<>();
		options.add(sentence);
		Set<String> seen = new HashSet<>();
		seen.add(sceneSignature(sentence));
		for (String other : originals) {
			if (options.size() >= 4) {
				break;
			}
			if (other.equalsIgnoreCase(sentence) || !isCleanSceneOption(other)) {
				continue;
			}
			// 只差形容词/数量/单复数的近义句（如 the balloons / the red balloon）都会满足同一个中文提示，
			// 放进来必然一题多解；按词干集合判为互相包含时直接不作为干扰项。
			if (isSceneParaphrase(sentence, other)) {
				continue;
			}
			if (!seen.add(sceneSignature(other))) {
				continue;
			}
			options.add(other);
		}
		// 干扰项不足两个时放弃该题，避免二三选一里出现「怎么选都对」。
		if (options.size() < 3) {
			return null;
		}
		Collections.shuffle(options, new Random(key.hashCode()));
		String cue = StringUtils.hasText(zh) ? zh.trim() : "选出符合情景的句子";
		String title = "情景选原句：想表达“" + cue + "”时，应该用哪句英文？";
		return new DerivedQuestion(key, "句式", unit + "·句式", "情景选原句",
				"语用", "应用", difficulty(sentence, grade, EnglishDifficultyUtil.Demand.RECOGNITION, options, sentence), title, SurveySchema.QuestionType.Radio,
				sentence, null, options, "回到单元原句，找到与中文意思对应的表达。");
	}

	// ============================ 语法：从单元语法例句派生 ============================

	private List<DerivedQuestion> grammarQuestions(String version, String grade, String term, String unit,
			List<EnglishGrammar> grammars, List<EnglishSentence> sentences, Set<String> keys) {
		List<DerivedQuestion> result = new ArrayList<>();
		if (grammars.isEmpty()) {
			return result;
		}
		Set<String> sentenceKeys = new HashSet<>();
		Set<String> buildAnswers = new HashSet<>();
		// 已用于语法选择题（挖空）的句子，不再用连词成句等其它题型重复考察
		Set<String> clozeSentences = new HashSet<>();
		// 同一单元内不同语法点常共享例句/练习，按题干签名去重，避免同一道题重复出现
		Set<String> questionSignatures = new HashSet<>();
		for (EnglishSentence sentence : sentences) {
			String normalized = normalizeSentenceKey(sentence.getEn());
			if (StringUtils.hasText(normalized)) {
				sentenceKeys.add(normalized);
			}
		}
		for (EnglishGrammar grammar : grammars) {
			List<String> examples = parseExamples(grammar.getExamples());
			boolean focusSpecific = isFocusSpecific(grammar.getTitle());
			List<String> clozeSources = new ArrayList<>(examples);
			if (focusSpecific) {
				clozeSources.addAll(parseExamples(grammar.getSamples()));
				clozeSources.addAll(parseExamples(grammar.getTextbook()));
			}
			Set<String> clozeTexts = new HashSet<>();
			int index = 0;
			for (String example : clozeSources) {
				for (String sentence : splitGrammarSentences(example)) {
					if (sentence.length() < 4) {
						continue;
					}
					String normalizedCloze = normalizeSentenceKey(sentence);
					if (!StringUtils.hasText(normalizedCloze) || !clozeTexts.add(normalizedCloze)) {
						continue;
					}
					String keyBase = contentKey("grammar", version, grade, term, unit,
							grammar.getId(), String.valueOf(index++));
					boolean clozeAdded = false;
					for (DerivedQuestion question : grammarCloze(keyBase, grade, unit, grammar.getTitle(), sentence)) {
						if (keys.add(question.key())
								&& addGrammarQuestion(result, questionSignatures, question)) {
							clozeAdded = true;
						}
					}
					if (clozeAdded) {
						clozeSentences.add(normalizedCloze);
					}
				}
			}
			// 学习页例句同时作为「连词成句」；优先选不与句式模块原句重复的句子，
			// 若该语法点全部例句都来自课本原句，则回退到例句本身，保证语法模块两种题型混排。
			List<String> samples = parseExamples(grammar.getSamples());
			List<String> buildSources = samples.isEmpty() ? examples : samples;
			int buildIndex = 0;
			int buildsBefore = result.size();
			for (String source : buildSources) {
				for (String sentence : splitGrammarSentences(source)) {
					if (addGrammarBuild(result, keys, buildAnswers, version, grade, term, unit, grammar,
							sentence, buildIndex, false, sentenceKeys, clozeSentences)) {
						buildIndex++;
					}
				}
			}
			if (result.size() == buildsBefore) {
				for (String source : buildSources) {
					for (String sentence : splitGrammarSentences(source)) {
						if (addGrammarBuild(result, keys, buildAnswers, version, grade, term, unit, grammar,
								sentence, buildIndex, true, sentenceKeys, clozeSentences)) {
							buildIndex++;
							break;
						}
					}
					if (result.size() > buildsBefore) {
						break;
					}
				}
			}
			// 后台/内容包配置的练习题优先入池，题型支持选择与连词成句。
			List<JsonNode> exercises = parseExercises(grammar.getExercises());
			int exerciseIndex = 0;
			for (JsonNode exercise : exercises) {
				DerivedQuestion question = grammarExercise(version, grade, term, unit, grammar, exercise,
						exerciseIndex++, sentenceKeys, buildAnswers, clozeSentences);
				if (question != null && keys.add(question.key())) {
					addGrammarQuestion(result, questionSignatures, question);
				}
			}
		}
		// 按语法点挖空后题量可能不足，用本单元课内句子按同一考点补足，保证 20+ 题。
		if (result.size() < GRAMMAR_CLOZE_TARGET && grammars.stream()
				.anyMatch(grammar -> isFocusSpecific(grammar.getTitle()))) {
			Set<String> topUpSentences = new HashSet<>();
			for (EnglishSentence sentence : sentences) {
				if (result.size() >= GRAMMAR_CLOZE_TARGET) {
					break;
				}
				for (String part : splitSentences(sentence.getEn())) {
					if (result.size() >= GRAMMAR_CLOZE_TARGET) {
						break;
					}
					String normalized = normalizeSentenceKey(part);
					if (!StringUtils.hasText(normalized) || !topUpSentences.add(normalized)) {
						continue;
					}
					for (EnglishGrammar grammar : grammars) {
						if (!isFocusSpecific(grammar.getTitle())) {
							continue;
						}
						String keyBase = contentKey("grammar-topup", version, grade, term, unit,
								sentence.getId(), normalized);
						for (DerivedQuestion question : grammarCloze(keyBase, grade, unit,
								grammar.getTitle(), part)) {
							if (keys.add(question.key())
									&& addGrammarQuestion(result, questionSignatures, question)) {
								break;
							}
						}
						if (result.size() >= GRAMMAR_CLOZE_TARGET) {
							break;
						}
					}
				}
			}
		}
		return result;
	}

	/** 同一单元内不同语法点可能共享例句/练习，按题干签名去重，避免同题重复出现。 */
	private boolean addGrammarQuestion(List<DerivedQuestion> result, Set<String> signatures,
			DerivedQuestion question) {
		// 题干可能含中文提示，直接按去空白后的标题做签名，不能用 normalizeSentenceKey（会清空中文）
		String signature = question.type() + "|" + question.title().trim().replaceAll("\\s+", " ");
		if (!signatures.add(signature)) {
			return false;
		}
		result.add(question);
		return true;
	}

	/** 追加一道语法连词成句；allowSentenceDuplicate=true 仅在例句全部来自课本原句时兜底。 */
	private boolean addGrammarBuild(List<DerivedQuestion> result, Set<String> keys, Set<String> buildAnswers,
			String version, String grade, String term, String unit, EnglishGrammar grammar, String sentence,
			int index, boolean allowSentenceDuplicate, Set<String> sentenceKeys, Set<String> clozeSentences) {
		String normalizedSentence = normalizeSentenceKey(sentence);
		if (sentence.length() < 4 || clozeSentences.contains(normalizedSentence)
				|| (!allowSentenceDuplicate && sentenceKeys.contains(normalizedSentence))
				|| buildAnswers.contains(normalizedSentence)) {
			return false;
		}
		String key = contentKey("grammar-build", version, grade, term, unit, grammar.getId(), String.valueOf(index));
		List<String> bank = sentenceWords(sentence);
		if (bank.size() < 2 || !keys.add(key)) {
			return false;
		}
		buildAnswers.add(normalizedSentence);
		Collections.shuffle(bank, new Random(key.hashCode()));
		String title = "连词成句，用所给单词连成句子\n（" + String.join(" / ", bank) + "）";
		result.add(new DerivedQuestion(key, "语法", unit + "·语法", "连词成句",
				"语法", "产出", difficulty(sentence, grade, EnglishDifficultyUtil.Demand.FULL, bank, sentence),
				title, SurveySchema.QuestionType.FillBlank, sentence, null, null,
				"语法点：" + grammar.getTitle() + "。注意词序、大小写与句末标点。"));
		return true;
	}

	/** 把后台配置的语法练习转成题目：有 options 视为选择，否则视为连词成句。 */
	private DerivedQuestion grammarExercise(String version, String grade, String term, String unit,
			EnglishGrammar grammar, JsonNode exercise, int index, Set<String> sentenceKeys,
			Set<String> buildAnswers, Set<String> clozeSentences) {
		if (exercise == null || !exercise.isObject()) {
			return null;
		}
		String stem = text(exercise, "q", "stem", "question");
		String explanation = text(exercise, "explanation", "analysis", "note");
		String answer = text(exercise, "answer", "correct", "key");
		String type = text(exercise, "type", "kind");
		List<String> options = new ArrayList<>();
		JsonNode optionsNode = exercise.has("options") ? exercise.get("options") : exercise.get("choices");
		if (optionsNode != null && optionsNode.isArray()) {
			for (JsonNode option : optionsNode) {
				if (option.isTextual() && StringUtils.hasText(option.asText())) {
					options.add(option.asText().trim());
				}
			}
		}
		if (options.isEmpty() && !"build".equalsIgnoreCase(type)) {
			return null;
		}
		if (options.isEmpty()) {
			String sentence = StringUtils.hasText(answer) ? answer : stem;
			String normalized = normalizeSentenceKey(sentence);
			if (!StringUtils.hasText(sentence) || clozeSentences.contains(normalized)
					|| sentenceKeys.contains(normalized) || !buildAnswers.add(normalized)) {
				return null;
			}
			List<String> bank = sentenceWords(sentence);
			if (bank.size() < 2) {
				return null;
			}
			String key = contentKey("grammar-custom-build", version, grade, term, unit,
					grammar.getId(), String.valueOf(index));
			Collections.shuffle(bank, new Random(key.hashCode()));
			String cue = StringUtils.hasText(stem) ? stem.trim() : "用所给单词连成句子";
			String title = "连词成句，用所给单词连成句子\n" + cue + "（" + String.join(" / ", bank) + "）";
			return new DerivedQuestion(key, "语法", unit + "·语法", "连词成句", "语法", "产出",
					difficulty(sentence, grade, EnglishDifficultyUtil.Demand.FULL, bank, sentence),
					title, SurveySchema.QuestionType.FillBlank, sentence, null, null,
					StringUtils.hasText(explanation) ? explanation : "语法点：" + grammar.getTitle() + "。");
		}
		// 答案可能给字母 A/B/C/D，统一还原为选项文本
		if (StringUtils.hasText(answer) && answer.trim().length() == 1) {
			int optionIndex = Character.toUpperCase(answer.trim().charAt(0)) - 'A';
			if (optionIndex >= 0 && optionIndex < options.size()) {
				answer = options.get(optionIndex);
			}
		}
		if (!StringUtils.hasText(answer)) {
			return null;
		}
		if (!options.contains(answer)) {
			options.add(answer);
		}
		List<String> unique = new ArrayList<>();
		for (String option : options) {
			if (!unique.contains(option)) {
				unique.add(option);
			}
		}
		if (unique.size() < 2) {
			return null;
		}
		String key = contentKey("grammar-custom-choice", version, grade, term, unit,
				grammar.getId(), String.valueOf(index));
		Collections.shuffle(unique, new Random(key.hashCode()));
		String questionTitle = "选正确形式，从选项中选出最合适的一项。\n" + (StringUtils.hasText(stem) ? stem.trim() : answer);
		return new DerivedQuestion(key, "语法", unit + "·语法", "语法选择", "语法", "应用",
				difficulty(stem, grade, EnglishDifficultyUtil.Demand.APPLICATION, unique, answer),
				questionTitle, SurveySchema.QuestionType.Radio, answer, null, unique,
				StringUtils.hasText(explanation) ? explanation : "语法点：" + grammar.getTitle() + "。");
	}

	/** 读取对象字段中的第一个非空文本。 */
	private String text(JsonNode node, String... fields) {
		for (String field : fields) {
			JsonNode value = node.get(field);
			if (value != null && value.isValueNode() && StringUtils.hasText(value.asText())) {
				return value.asText().trim();
			}
		}
		return "";
	}

	/** 连词成句词库：按空格切词并保留词尾标点。 */
	private List<String> sentenceWords(String sentence) {
		List<String> result = new ArrayList<>();
		if (!StringUtils.hasText(sentence)) {
			return result;
		}
		for (String word : sentence.trim().split("\\s+")) {
			if (StringUtils.hasText(word)) {
				result.add(word);
			}
		}
		return result;
	}

	/** 句子去重键：忽略大小写、标点与多余空格。 */
	private String normalizeSentenceKey(String sentence) {
		return sentence == null ? ""
				: sentence.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", "").replaceAll("\\s+", " ").trim();
	}

	/** 解析语法练习 JSON，兼容 exercises 为数组或包在对象中的情况。 */
	private List<JsonNode> parseExercises(String json) {
		List<JsonNode> result = new ArrayList<>();
		if (!StringUtils.hasText(json)) {
			return result;
		}
		try {
			JsonNode node = objectMapper.readTree(json);
			if (node.isTextual()) {
				node = objectMapper.readTree(node.asText());
			}
			JsonNode array = node;
			if (node.isObject()) {
				array = node.has("exercises") ? node.get("exercises") : node.get("items");
			}
			if (array != null && array.isArray()) {
				for (JsonNode item : array) {
					if (item.isObject()) {
						result.add(item);
					}
				}
			}
		}
		catch (Exception e) {
			log.debug("english fusion: parse grammar exercises failed", e);
		}
		return result;
	}

	/**
	 * 语法题只挖本语法点真正考察的成分：时态挖谓语动词/助动词，被动挖 be，
	 * 从句挖引导词/关系词，比较级挖 more/most/as，冠词介词代词才挖对应虚词。
	 * 标题能识别出具体语法点时，不再退化成挖 a/of/your 之类与考点无关的词。
	 */
	private List<DerivedQuestion> grammarCloze(String keyBase, String grade, String unit, String grammarTitle,
			String sentence) {
		List<DerivedQuestion> result = new ArrayList<>();
		if (!StringUtils.hasText(grammarTitle) || !StringUtils.hasText(sentence)) {
			return result;
		}
		String title = grammarTitle.trim();
		String text = normalizeGrammarText(sentence);
		String lowerTitle = title.toLowerCase(Locale.ROOT);
		GrammarFocus focus = detectFocus(lowerTitle);
		List<Target> ordered = focus == GrammarFocus.GENERIC
				? legacyTargets(text, lowerTitle, keyBase) : focusTargets(focus, text, keyBase);
		if (ordered.isEmpty()) {
			return result;
		}
		Set<String> usedTokens = new LinkedHashSet<>();
		int variant = 0;
		for (Target target : ordered) {
			if (variant >= 3) {
				break;
			}
			String token = target.token();
			if (!usedTokens.add(token.toLowerCase(Locale.ROOT))) {
				continue;
			}
			String blanked = target.blanked() != null ? target.blanked() : blankOut(text, token);
			if (blanked == null) {
				continue;
			}
			List<String> options = new ArrayList<>();
			options.add(token.toLowerCase(Locale.ROOT));
			for (String option : target.options()) {
				if (!options.contains(option.toLowerCase(Locale.ROOT))) {
					options.add(option.toLowerCase(Locale.ROOT));
				}
				if (options.size() >= 4) {
					break;
				}
			}
			if (options.size() < 2) {
				continue;
			}
			variant++;
			String key = keyBase + "-" + variant;
			Collections.shuffle(options, new Random(key.hashCode()));
			// 题干隐藏语法点，避免直接提示答案；语法点只在交卷后的答案解析中展示
			String questionTitle = "选正确形式，从选项中选出最合适的单词或语法形态。\n" + blanked;
			result.add(new DerivedQuestion(key, "语法", unit + "·语法", "语法变形", "语法", "应用",
					difficulty(blanked, grade, EnglishDifficultyUtil.Demand.APPLICATION, options, token),
					questionTitle, SurveySchema.QuestionType.Radio, token, null, options,
					"语法点：" + title + "。结合该语法点判断正确形式。"));
		}
		return result;
	}

	/** 未识别出具体语法点时沿用原有虚词挖空，保证老内容包题量不下降。 */
	private List<Target> legacyTargets(String sentence, String lowerTitle, String key) {
		Target beTarget = findTarget(sentence, BE, "be 动词", List.of("am", "is", "are", "was"), key);
		Target doTarget = findTarget(sentence, DO, "助动词", List.of("do", "does", "did", "doing"), key);
		Target modalTarget = findTarget(sentence, MODAL, "情态动词",
				List.of("can", "should", "must", "will"), key);
		Target articleTarget = findTarget(sentence, ARTICLE, "冠词",
				List.of("a", "an", "the", "some"), key);
		Target prepositionTarget = findTarget(sentence, PREPOSITION, "介词",
				List.of("in", "on", "at", "for", "with"), key);
		Target pronounTarget = findTarget(sentence, PRONOUN, "代词",
				List.of("I", "you", "he", "she", "they"), key);
		Target verbTarget = (lowerTitle.contains("祈使") || lowerTitle.contains("一般现在时"))
				? findVerbTarget(sentence, key) : null;
		List<Target> ordered = new ArrayList<>();
		addTarget(ordered, beTarget, lowerTitle.contains("be"));
		addTarget(ordered, modalTarget,
				lowerTitle.contains("情态") || lowerTitle.contains("can") || lowerTitle.contains("should")
						|| lowerTitle.contains("will"));
		addTarget(ordered, doTarget,
				lowerTitle.contains("一般现在时") || lowerTitle.contains("助动词") || lowerTitle.contains("do"));
		addTarget(ordered, articleTarget, lowerTitle.contains("冠词"));
		addTarget(ordered, prepositionTarget,
				lowerTitle.contains("介词") || lowerTitle.contains("方位"));
		addTarget(ordered, pronounTarget,
				lowerTitle.contains("代词") || lowerTitle.contains("物主"));
		addTarget(ordered, verbTarget, lowerTitle.contains("祈使") || lowerTitle.contains("一般现在时"));
		addTarget(ordered, beTarget, false);
		addTarget(ordered, doTarget, false);
		addTarget(ordered, modalTarget, false);
		addTarget(ordered, articleTarget, false);
		addTarget(ordered, prepositionTarget, false);
		addTarget(ordered, pronounTarget, false);
		return ordered;
	}

	/** 按语法点焦点挑选挖空目标，返回按优先级排序的目标列表。 */
	private List<Target> focusTargets(GrammarFocus focus, String sentence, String key) {
		List<Target> list = new ArrayList<>();
		if (focus == GrammarFocus.BE) {
			addIfNotNull(list, findTarget(sentence, BE, "be 动词",
					List.of("am", "is", "are", "was", "were"), key));
		}
		else if (focus == GrammarFocus.DO) {
			addIfNotNull(list, findTarget(sentence, DO, "助动词", List.of("do", "does", "did", "doing"), key));
			addIfNotNull(list, findVerbTarget(sentence, key));
		}
		else if (focus == GrammarFocus.MODAL) {
			addIfNotNull(list, findTarget(sentence, MODAL, "情态动词",
					List.of("can", "could", "should", "must", "will", "would"), key));
		}
		else if (focus == GrammarFocus.ARTICLE) {
			addIfNotNull(list, findTarget(sentence, ARTICLE, "冠词", List.of("a", "an", "the", "some"), key));
		}
		else if (focus == GrammarFocus.PREPOSITION) {
			addIfNotNull(list, findTarget(sentence, PREPOSITION, "介词",
					List.of("in", "on", "at", "for", "with", "of", "to"), key));
		}
		else if (focus == GrammarFocus.PRONOUN) {
			addIfNotNull(list, findTarget(sentence, PRONOUN, "代词",
					List.of("I", "you", "he", "she", "they", "my", "your", "our", "their"), key));
		}
		else if (focus == GrammarFocus.IMPERATIVE) {
			addIfNotNull(list, findVerbTarget(sentence, key));
		}
		else if (focus == GrammarFocus.TENSE_PAST) {
			addIfNotNull(list, findPastVerbTarget(sentence, key));
			addIfNotNull(list, findUsedToTarget(sentence, key));
			addIfNotNull(list, findTarget(sentence, BE, "过去时 be 动词",
					List.of("was", "were", "am", "is"), key));
			addIfNotNull(list, findTarget(sentence, DO, "过去时助动词",
					List.of("did", "do", "does", "doing"), key));
		}
		else if (focus == GrammarFocus.TENSE_PERFECT) {
			addIfNotNull(list, findPerfectAuxTarget(sentence, key));
			addIfNotNull(list, findParticipleTarget(sentence, key));
		}
		else if (focus == GrammarFocus.COMPARE_PAST_PERFECT) {
			addIfNotNull(list, findPastVerbTarget(sentence, key));
			addIfNotNull(list, findPerfectAuxTarget(sentence, key));
			addIfNotNull(list, findParticipleTarget(sentence, key));
			addIfNotNull(list, findUsedToTarget(sentence, key));
			addIfNotNull(list, findTarget(sentence, BE, "be 动词",
					List.of("was", "were", "am", "is"), key));
		}
		else if (focus == GrammarFocus.TENSE_CONTINUOUS) {
			if (containsIngWord(sentence)) {
				addIfNotNull(list, findTarget(sentence, BE, "进行时 be 动词",
						List.of("am", "is", "are", "was", "were"), key));
			}
		}
		else if (focus == GrammarFocus.TENSE_FUTURE) {
			addIfNotNull(list, findTarget(sentence, MODAL, "将来时助动词",
					List.of("will", "would", "shall", "can"), key));
			if (sentence.toLowerCase(Locale.ROOT).contains("going to")) {
				addIfNotNull(list, findTarget(sentence, BE, "be going to 的 be",
						List.of("am", "is", "are", "was"), key));
			}
		}
		else if (focus == GrammarFocus.PASSIVE) {
			addIfNotNull(list, findPassiveTarget(sentence, key));
		}
		else if (focus == GrammarFocus.COMPARATIVE) {
			addIfNotNull(list, findTarget(sentence, MORE_MOST, "比较级/最高级",
					List.of("more", "most", "much", "many"), key));
			addIfNotNull(list, findSuperlativeTheTarget(sentence));
			addIfNotNull(list, findTarget(sentence, THAN, "比较级 than",
					List.of("than", "as", "so", "for"), key));
			addIfNotNull(list, findAsAsTarget(sentence, key));
		}
		else if (focus == GrammarFocus.RELATIVE) {
			addIfNotNull(list, findTarget(sentence, RELATIVE, "关系代词",
					List.of("that", "which", "who", "whose"), key));
		}
		else if (focus == GrammarFocus.OBJECT_CLAUSE) {
			addIfNotNull(list, findTarget(sentence, CLAUSE_MARKER, "宾语从句引导词",
					List.of("that", "if", "whether", "when"), key));
			addIfNotNull(list, findTarget(sentence, WH_WORD, "疑问词",
					List.of("what", "where", "when", "how", "who"), key));
		}
		else if (focus == GrammarFocus.CONJUNCTION) {
			addIfNotNull(list, findAsSoonAsTarget(sentence, key));
			addIfNotNull(list, findTarget(sentence, CONJUNCTION, "连词",
					List.of("and", "but", "because", "although", "so", "or", "unless", "if"), key));
		}
		else if (focus == GrammarFocus.EXCLAMATORY) {
			addIfNotNull(list, findTarget(sentence, EXCLAMATORY, "感叹句引导词",
					List.of("what", "how"), key));
		}
		else if (focus == GrammarFocus.ORDINAL) {
			addIfNotNull(list, findTarget(sentence, ORDINAL, "序数词",
					List.of("first", "second", "third", "fourth", "fifth", "twelfth"), key));
			addIfNotNull(list, findNumericOrdinalTarget(sentence, key));
		}
		else if (focus == GrammarFocus.REFLEXIVE) {
			addIfNotNull(list, findTarget(sentence, REFLEXIVE, "反身代词",
					List.of("myself", "yourself", "himself", "herself", "themselves"), key));
		}
		else if (focus == GrammarFocus.INDEFINITE) {
			addIfNotNull(list, findTarget(sentence, INDEFINITE, "不定代词",
					List.of("someone", "anyone", "everyone", "nobody", "something", "anything",
							"somewhere", "anywhere", "everywhere", "nowhere"), key));
		}
		else if (focus == GrammarFocus.ALTERNATIVE) {
			addIfNotNull(list, findTarget(sentence, OR_WORD, "选择疑问句 or",
					List.of("or", "and", "but", "so"), key));
		}
		else if (focus == GrammarFocus.WH) {
			addIfNotNull(list, findTarget(sentence, WH_WORD, "疑问词",
					List.of("what", "where", "when", "who", "whose", "how", "why"), key));
		}
		return list;
	}

	private void addIfNotNull(List<Target> targets, Target target) {
		if (target != null) {
			targets.add(target);
		}
	}

	/** 依据标题判断语法点焦点；识别不到时返回 GENERIC，继续沿用虚词挖空。 */
	private GrammarFocus detectFocus(String title) {
		if (containsAny(title, "passive", "被动")) {
			return GrammarFocus.PASSIVE;
		}
		if (containsAny(title, "relative clause", "定语从句")) {
			return GrammarFocus.RELATIVE;
		}
		if (containsAny(title, "object clause", "宾语从句")) {
			return GrammarFocus.OBJECT_CLAUSE;
		}
		if (title.contains("past") && title.contains("perfect")) {
			return GrammarFocus.COMPARE_PAST_PERFECT;
		}
		if (containsAny(title, "present perfect", "现在完成")) {
			return GrammarFocus.TENSE_PERFECT;
		}
		if (containsAny(title, "continuous", "进行时", "现在进行", "过去进行")) {
			return GrammarFocus.TENSE_CONTINUOUS;
		}
		if (containsAny(title, "future", "将来", "be going to")) {
			return GrammarFocus.TENSE_FUTURE;
		}
		if (containsAny(title, "past tense", "simple past", "过去时", "过去式")) {
			return GrammarFocus.TENSE_PAST;
		}
		if (containsAny(title, "comparative", "superlative", "比较级", "最高级", "as ... as", "as...as")) {
			return GrammarFocus.COMPARATIVE;
		}
		if (containsAny(title, "exclamatory", "感叹")) {
			return GrammarFocus.EXCLAMATORY;
		}
		if (containsAny(title, "ordinal", "序数")) {
			return GrammarFocus.ORDINAL;
		}
		if (containsAny(title, "reflexive", "反身")) {
			return GrammarFocus.REFLEXIVE;
		}
		if (containsAny(title, "indefinite pronoun", "不定代词")) {
			return GrammarFocus.INDEFINITE;
		}
		if (containsAny(title, "subject-verb agreement", "主谓一致")) {
			return GrammarFocus.DO;
		}
		if (containsAny(title, "alternative question", "选择疑问")) {
			return GrammarFocus.ALTERNATIVE;
		}
		if (containsAny(title, "conjunction", "连词", "conditional", "条件句")) {
			return GrammarFocus.CONJUNCTION;
		}
		if (containsAny(title, "modal", "情态", "can / could", "can/could")) {
			return GrammarFocus.MODAL;
		}
		if (containsAny(title, "simple present tense (be)", "be verb", "there be", "be 动词",
				"it is / was", "it is/was", "greetings")) {
			return GrammarFocus.BE;
		}
		if (containsAny(title, "simple present tense (do)", "助动词")) {
			return GrammarFocus.DO;
		}
		if (containsAny(title, "article", "冠词")) {
			return GrammarFocus.ARTICLE;
		}
		if (containsAny(title, "preposition", "介词", "time expression", "时间表达")) {
			return GrammarFocus.PREPOSITION;
		}
		if (containsAny(title, "pronoun", "代词", "demonstrative", "指示")) {
			return GrammarFocus.PRONOUN;
		}
		if (containsAny(title, "imperative", "祈使")) {
			return GrammarFocus.IMPERATIVE;
		}
		if (containsAny(title, "wh- question", "wh question", "特殊疑问")) {
			return GrammarFocus.WH;
		}
		return GrammarFocus.GENERIC;
	}

	private boolean isFocusSpecific(String title) {
		return StringUtils.hasText(title) && detectFocus(title.toLowerCase(Locale.ROOT)) != GrammarFocus.GENERIC;
	}

	private boolean containsAny(String text, String... needles) {
		for (String needle : needles) {
			if (text.contains(needle)) {
				return true;
			}
		}
		return false;
	}

	/** 找过去式谓语动词：先查不规则表，再用品动词表的规则过去式反查。 */
	private Target findPastVerbTarget(String sentence, String key) {
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		while (matcher.find()) {
			String token = matcher.group();
			String lower = token.toLowerCase(Locale.ROOT);
			String base = PAST_TO_BASE.get(lower);
			if (base == null) {
				for (String candidate : VERBS) {
					if (past(candidate).equals(lower)) {
						base = candidate;
						break;
					}
				}
			}
			if (base == null) {
				continue;
			}
			List<String> options = new ArrayList<>();
			options.add(lower);
			options.add(base);
			options.add(thirdPerson(base));
			options.add("has " + pastParticiple(base));
			options.add(gerund(base));
			return new Target(token, "动词过去式", uniqueOptions(options));
		}
		return null;
	}

	/** 现在完成时中 have/has 后的过去分词。 */
	private Target findParticipleTarget(String sentence, String key) {
		Matcher matcher = Pattern.compile(
				"\\b(?:have|has)\\s+(?:(?:already|just|never|ever|recently|not)\\s+)*([A-Za-z]+)",
				Pattern.CASE_INSENSITIVE).matcher(sentence);
		while (matcher.find()) {
			String token = matcher.group(1);
			String lower = token.toLowerCase(Locale.ROOT);
			String base = PARTICIPLE_TOKENS.contains(lower) ? baseOfParticiple(lower) : null;
			if (base == null) {
				continue;
			}
			List<String> options = new ArrayList<>();
			options.add(lower);
			options.add(base);
			options.add(past(base));
			options.add(gerund(base));
			return new Target(token, "过去分词", uniqueOptions(options));
		}
		return null;
	}

	/**
	 * 现在完成时助动词：have/has/had 后（可跳过主语代词与副词）必须接过去分词，
	 * 排除 have to（必须）等情态短语，避免把实义动词 have 当助动词挖掉。
	 */
	private Target findPerfectAuxTarget(String sentence, String key) {
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		List<String> words = new ArrayList<>();
		while (matcher.find()) {
			words.add(matcher.group());
		}
		for (int i = 0; i < words.size(); i++) {
			String lower = words.get(i).toLowerCase(Locale.ROOT);
			if (!"have".equals(lower) && !"has".equals(lower) && !"had".equals(lower)) {
				continue;
			}
			int next = i + 1;
			while (next < words.size()) {
				String word = words.get(next).toLowerCase(Locale.ROOT);
				if (SUBJECT_PRONOUNS.contains(word) || isAdverb(words.get(next))) {
					next++;
					continue;
				}
				break;
			}
			if (next < words.size() && isParticipleish(words.get(next))) {
				List<String> options = uniqueOptions(
						List.of(words.get(i), "have", "has", "had", "having"));
				return new Target(words.get(i), "现在完成时助动词", options);
			}
		}
		return null;
	}

	/**
	 * 最高级前的定冠词：只挖紧挨 -est/most 的那个 the，
	 * 避免句首还有 the 时挖错位置；-est 后接非最高级词（interest/forest 等）跳过。
	 */
	private Target findSuperlativeTheTarget(String sentence) {
		Matcher matcher = SUPERLATIVE_THE.matcher(sentence);
		while (matcher.find()) {
			String word = matcher.group(2).toLowerCase(Locale.ROOT);
			if (!"most".equals(word) && NON_SUPERLATIVE_EST.contains(word)) {
				continue;
			}
			String blanked = sentence.substring(0, matcher.start(1)) + "_____"
					+ sentence.substring(matcher.end(1));
			return new Target(matcher.group(1), "最高级前的定冠词",
					List.of("the", "a", "an", "this"), blanked);
		}
		return null;
	}

	/** 数字序数词（如 2nd August），选项用 1st/2nd/3rd/4th 等。 */
	private Target findNumericOrdinalTarget(String sentence, String key) {
		Matcher matcher = NUMERIC_ORDINAL.matcher(sentence);
		if (!matcher.find()) {
			return null;
		}
		String token = matcher.group();
		List<String> options = uniqueOptions(List.of(token, "1st", "2nd", "3rd", "4th", "5th"));
		return new Target(token, "数字序数词", options);
	}

	private String baseOfParticiple(String token) {
		for (Map.Entry<String, String> entry : PAST_PARTICIPLE.entrySet()) {
			if (entry.getValue().equals(token)) {
				return entry.getKey();
			}
		}
		return null;
	}

	/** used to + 动词原形，考过去习惯用法的固定短语。 */
	private Target findUsedToTarget(String sentence, String key) {
		Matcher matcher = Pattern.compile("\\b(used)\\s+to\\s+[A-Za-z]+", Pattern.CASE_INSENSITIVE)
				.matcher(sentence);
		if (matcher.find()) {
			return new Target(matcher.group(1), "used to 结构",
					List.of("used", "use", "uses", "using"));
		}
		return null;
	}

	/** 被动语态：be 后接过去分词（跳过 also/just 等副词）。 */
	private Target findPassiveTarget(String sentence, String key) {
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		List<String> words = new ArrayList<>();
		while (matcher.find()) {
			words.add(matcher.group());
		}
		for (int i = 0; i < words.size() - 1; i++) {
			String lower = words.get(i).toLowerCase(Locale.ROOT);
			if (!"am".equals(lower) && !"is".equals(lower) && !"are".equals(lower)
					&& !"was".equals(lower) && !"were".equals(lower) && !"be".equals(lower)) {
				continue;
			}
			int next = i + 1;
			while (next < words.size() && isAdverb(words.get(next))) {
				next++;
			}
			if (next >= words.size() || !isParticipleish(words.get(next))) {
				continue;
			}
			return new Target(words.get(i), "被动语态 be 动词",
					List.of("is", "are", "was", "were", "be"));
		}
		return null;
	}

	private boolean isAdverb(String word) {
		String lower = word.toLowerCase(Locale.ROOT);
		return lower.endsWith("ly") || lower.equals("also") || lower.equals("just") || lower.equals("already")
				|| lower.equals("never") || lower.equals("ever") || lower.equals("not") || lower.equals("still")
				|| lower.equals("often") || lower.equals("always") || lower.equals("usually")
				|| lower.equals("sometimes") || lower.equals("recently");
	}

	private boolean isParticipleish(String word) {
		String lower = word.toLowerCase(Locale.ROOT);
		if (ED_ADJECTIVES.contains(lower)) {
			return false;
		}
		if (PARTICIPLE_TOKENS.contains(lower) || PAST_TO_BASE.containsKey(lower)) {
			return true;
		}
		return (lower.endsWith("ed") && lower.length() > 3) || (lower.endsWith("en") && lower.length() > 4);
	}

	/** as ... as 同级比较，挖第一个 as。 */
	private Target findAsAsTarget(String sentence, String key) {
		Matcher matcher = Pattern.compile("\\bas\\b", Pattern.CASE_INSENSITIVE).matcher(sentence);
		int count = 0;
		String token = null;
		while (matcher.find()) {
			count++;
			if (token == null) {
				token = matcher.group();
			}
		}
		if (count >= 2 && token != null) {
			return new Target(token, "as ... as 结构", List.of("as", "than", "so", "very"));
		}
		return null;
	}

	private Target findAsSoonAsTarget(String sentence, String key) {
		Matcher matcher = AS_SOON_AS.matcher(sentence);
		if (matcher.find()) {
			return new Target(matcher.group(), "连词短语",
					List.of("as soon as", "as long as", "as well as", "so that"));
		}
		return null;
	}

	private boolean containsIngWord(String sentence) {
		Matcher matcher = Pattern.compile("\\b[A-Za-z]{2,}ing\\b", Pattern.CASE_INSENSITIVE).matcher(sentence);
		while (matcher.find()) {
			String lower = matcher.group().toLowerCase(Locale.ROOT);
			if (!"thing".equals(lower) && !"things".equals(lower) && !"morning".equals(lower)
					&& !"evening".equals(lower) && !"during".equals(lower) && !"spring".equals(lower)
					&& !"bring".equals(lower) && !"brings".equals(lower) && !"sing".equals(lower)
					&& !"king".equals(lower) && !"ring".equals(lower) && !"wing".equals(lower)
					&& !"string".equals(lower) && !"building".equals(lower) && !"ceiling".equals(lower)
					&& !"something".equals(lower) && !"anything".equals(lower)
					&& !"everything".equals(lower) && !"nothing".equals(lower)) {
				return true;
			}
		}
		return false;
	}

	private List<String> uniqueOptions(List<String> values) {
		List<String> unique = new ArrayList<>();
		for (String value : values) {
			if (StringUtils.hasText(value) && !unique.contains(value)) {
				unique.add(value);
			}
		}
		return unique;
	}

	private String pastParticiple(String base) {
		String lower = base.toLowerCase(Locale.ROOT);
		String participle = PAST_PARTICIPLE.get(lower);
		return participle != null ? participle : past(lower);
	}

	/** 统一展开缩写，便于挖 be/have/will；不展开含义歧义的 ’s。 */
	private String normalizeGrammarText(String sentence) {
		if (!StringUtils.hasText(sentence)) {
			return sentence;
		}
		String text = sentence.trim()
				.replace("won’t", "will not").replace("won't", "will not")
				.replace("can’t", "can not").replace("can't", "can not")
				.replace("shan’t", "shall not").replace("shan't", "shall not");
		text = text.replaceAll("(?i)\\b([A-Za-z]+)n[’']t\\b", "$1 not");
		text = text.replace("’ve", " have").replace("'ve", " have")
				.replace("’re", " are").replace("'re", " are")
				.replace("’ll", " will").replace("'ll", " will")
				.replace("’m", " am").replace("'m", " am");
		return text.replaceAll("\\s+", " ").trim();
	}

	/**
	 * 语法例句切句：单词语义并列（that / which、if / whether）只保留第一个，
	 * 整句并列（Yes, I have. / No, I haven’t.）拆成两句；括号只去符号保留内容；
	 * 含「=」的释义行直接丢弃，避免派生出残缺题。
	 */
	private List<String> splitGrammarSentences(String en) {
		List<String> result = new ArrayList<>();
		if (!StringUtils.hasText(en) || en.contains("=") || en.contains("→")) {
			return result;
		}
		String text = en.trim().replaceAll(
				"(?<![A-Za-z])([A-Za-z][A-Za-z'’\\-]*)\\s+/\\s+([A-Za-z][A-Za-z'’\\-]*)(?![A-Za-z])", "$1");
		text = text.replace("(", " ").replace(")", " ");
		// 省略号占位（如「of ... to」）不是句末，替换为单字符避免被按句号切成残句
		text = text.replace("...", "…");
		for (String part : text.split("\\s+/\\s+")) {
			for (String sentence : part.split("(?<=[.!?])\\s+")) {
				String value = sentence.trim().replaceAll("\\s+", " ");
				if (!StringUtils.hasText(value) || value.split("\\s+").length < 3) {
					continue;
				}
				result.add(value);
			}
		}
		return result;
	}


	private void addTarget(List<Target> targets, Target target, boolean priority) {
		if (target == null) {
			return;
		}
		if (priority) {
			targets.add(0, target);
		}
		else if (!targets.contains(target)) {
			targets.add(target);
		}
	}

	private Target findVerbTarget(String sentence, String key) {
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		while (matcher.find()) {
			String token = matcher.group();
			String lower = token.toLowerCase(Locale.ROOT);
			if (!VERBS.contains(lower) && !VERBS.contains(baseForm(lower))) {
				continue;
			}
			String base = VERBS.contains(lower) ? lower : baseForm(lower);
			List<String> options = new ArrayList<>(List.of(base, thirdPerson(base), gerund(base), past(base)));
			Collections.shuffle(options, new Random(key.hashCode()));
			return new Target(token, "动词形式", options);
		}
		return null;
	}

	private Target findTarget(String sentence, Pattern pattern, String label, List<String> fallbackOptions,
			String key) {
		Matcher matcher = pattern.matcher(sentence);
		if (!matcher.find()) {
			return null;
		}
		String token = matcher.group(1);
		List<String> options = new ArrayList<>(fallbackOptions);
		if (!options.contains(token)) {
			options.add(token);
		}
		return new Target(token, label, options);
	}

	/**
	 * 例句既可能是纯字符串，也可能是 {en, zh} / {text} 对象，统一取英文文本，
	 * 与前端 EnglishGrammarLearnPage 的 exampleText 口径保持一致。
	 */
	private String exampleText(JsonNode item) {
		if (item == null || item.isNull()) {
			return null;
		}
		if (item.isTextual()) {
			return item.asText();
		}
		if (item.isObject()) {
			for (String field : new String[] { "en", "text", "example" }) {
				JsonNode value = item.get(field);
				if (value != null && value.isTextual() && StringUtils.hasText(value.asText())) {
					return value.asText();
				}
			}
		}
		return null;
	}

	private List<String> parseExamples(String json) {
		List<String> result = new ArrayList<>();
		if (!StringUtils.hasText(json)) {
			return result;
		}
		try {
			JsonNode node = objectMapper.readTree(json);
			if (node.isArray()) {
				for (JsonNode item : node) {
					String value = exampleText(item);
					if (StringUtils.hasText(value)) {
						result.add(value);
					}
				}
			}
		}
		catch (Exception e) {
			log.debug("english fusion: parse grammar examples failed", e);
		}
		return result;
	}

	// ============================ 通用工具 ============================

	private List<String> splitSentences(String en) {
		if (!StringUtils.hasText(en)) {
			return Collections.emptyList();
		}
		List<String> result = new ArrayList<>();
		for (String part : en.trim().split("\\s+/\\s+")) {
			for (String sentence : part.split("(?<=[.!?])\\s+")) {
				String value = sentence.trim();
				if (StringUtils.hasText(value)) {
					result.add(value);
				}
			}
		}
		return result;
	}

	/**
	 * 按中文标点切句，用于把整段中文提示和英文逐句对齐。英文 splitSentences 只认
	 * .!? + 空格，中文「。！？」之间没有空格，必须单独切分。
	 */
	private List<String> splitSentencesZh(String zh) {
		if (!StringUtils.hasText(zh)) {
			return Collections.emptyList();
		}
		List<String> result = new ArrayList<>();
		for (String part : zh.trim().split("\\s+/\\s+")) {
			for (String sentence : part.split("(?<=[。！？!?])")) {
				String value = sentence.trim();
				if (StringUtils.hasText(value)) {
					result.add(value);
				}
			}
		}
		return result;
	}

	private List<String> contentWords(String sentence) {
		List<String> result = new ArrayList<>();
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		while (matcher.find()) {
			String token = matcher.group();
			String lower = token.toLowerCase(Locale.ROOT).replace('’', '\'');
			if (lower.length() < 3 || STOPWORDS.contains(lower) || lower.endsWith("'s")) {
				continue;
			}
			if (result.stream().noneMatch(value -> value.equalsIgnoreCase(token))) {
				result.add(token);
			}
		}
		return result;
	}

	/** 情景选句的干扰项必须是完整句子，避免把「I go running」这类被斜杠/标点切碎的半句当选项。 */
	private boolean isCleanSceneOption(String sentence) {
		if (!StringUtils.hasText(sentence) || sentence.contains("/")) {
			return false;
		}
		String value = sentence.trim();
		if (value.isEmpty()) {
			return false;
		}
		char first = value.charAt(0);
		char last = value.charAt(value.length() - 1);
		return !Character.isLowerCase(first) && (last == '.' || last == '!' || last == '?');
	}

	/** 词干集合指纹：去掉停用词并做最简词尾归并，用于判断两个选项是否只是同义改写。 */
	private String sceneSignature(String sentence) {
		List<String> tokens = new ArrayList<>(sceneTokens(sentence));
		Collections.sort(tokens);
		return String.join("|", tokens);
	}

	private Set<String> sceneTokens(String sentence) {
		Set<String> tokens = new LinkedHashSet<>();
		Matcher matcher = WORD_TOKEN.matcher(sentence == null ? "" : sentence);
		while (matcher.find()) {
			String lower = matcher.group().toLowerCase(Locale.ROOT).replace('’', '\'');
			String base = lower.replaceAll("'s$", "");
			if (base.length() < 3 || STOPWORDS.contains(base) || STOPWORDS.contains(lower)) {
				continue;
			}
			tokens.add(stem(base));
		}
		return tokens;
	}

	private String stem(String word) {
		if (word.length() > 4 && word.endsWith("ies")) {
			return word.substring(0, word.length() - 3) + "y";
		}
		if (word.length() > 4 && word.endsWith("oes")) {
			return word.substring(0, word.length() - 2);
		}
		if (word.length() > 4 && word.endsWith("es")) {
			return word.substring(0, word.length() - 2);
		}
		if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
			return word.substring(0, word.length() - 1);
		}
		if (word.length() > 5 && word.endsWith("ing")) {
			return collapseDouble(word.substring(0, word.length() - 3));
		}
		if (word.length() > 4 && word.endsWith("ed")) {
			return collapseDouble(word.substring(0, word.length() - 2));
		}
		return word;
	}

	private String collapseDouble(String word) {
		int length = word.length();
		if (length >= 2 && word.charAt(length - 1) == word.charAt(length - 2)) {
			return word.substring(0, length - 1);
		}
		return word;
	}

	private boolean isSceneParaphrase(String correct, String candidate) {
		// 否定、疑问、主语不同都属于明确不同的说法，不能当作同义句排除。
		if (hasSceneNegation(correct) != hasSceneNegation(candidate)) {
			return false;
		}
		if (isQuestionSentence(correct) != isQuestionSentence(candidate)) {
			return false;
		}
		if (!scenePronoun(correct).equals(scenePronoun(candidate))) {
			return false;
		}
		Set<String> mine = sceneTokens(correct);
		Set<String> other = sceneTokens(candidate);
		if (mine.isEmpty() || other.isEmpty()) {
			return false;
		}
		return mine.containsAll(other) || other.containsAll(mine);
	}

	private boolean hasSceneNegation(String sentence) {
		String lower = sentence == null ? "" : sentence.toLowerCase(Locale.ROOT);
		return lower.contains("n't") || lower.matches(".*\\b(not|never|no)\\b.*");
	}

	private boolean isQuestionSentence(String sentence) {
		return sentence != null && sentence.trim().endsWith("?");
	}

	/** 句首主语代词；非代词返回空串，避免把「The red balloon」和「The balloons」当成不同主语。 */
	private String scenePronoun(String sentence) {
		if (!StringUtils.hasText(sentence)) {
			return "";
		}
		Matcher matcher = WORD_TOKEN.matcher(sentence);
		if (!matcher.find()) {
			return "";
		}
		String first = matcher.group().toLowerCase(Locale.ROOT).replaceAll("'s$|'re$|'m$", "");
		switch (first) {
			case "i":
			case "you":
			case "he":
			case "she":
			case "it":
			case "we":
			case "they":
				return first;
			default:
				return "";
		}
	}

	private boolean allStopwords(String phrase) {
		for (String token : phrase.split("\\s+")) {
			String lower = token.toLowerCase(Locale.ROOT);
			if (!STOPWORDS.contains(lower) && lower.length() >= 3) {
				return false;
			}
		}
		return true;
	}

	private String blankOut(String sentence, String target) {
		Pattern pattern = Pattern.compile("(?<![A-Za-z])" + Pattern.quote(target) + "(?![A-Za-z])",
				Pattern.CASE_INSENSITIVE);
		Matcher matcher = pattern.matcher(sentence);
		if (!matcher.find()) {
			return null;
		}
		return sentence.substring(0, matcher.start()) + "_____" + sentence.substring(matcher.end());
	}

	private String expandContractions(String sentence) {
		if (!StringUtils.hasText(sentence)) {
			return sentence;
		}
		return sentence
				.replace("I’m", "I am").replace("I'm", "I am")
				.replace("He’s", "He is").replace("He's", "He is")
				.replace("She’s", "She is").replace("She's", "She is")
				.replace("It’s", "It is").replace("It's", "It is")
				.replace("We’re", "We are").replace("We're", "We are")
				.replace("They’re", "They are").replace("They're", "They are")
				.replace("You’re", "You are").replace("You're", "You are")
				.replace("isn't", "is not").replace("isn’t", "is not")
				.replace("aren't", "are not").replace("aren’t", "are not")
				.replace("don't", "do not").replace("don’t", "do not")
				.replace("doesn't", "does not").replace("doesn’t", "does not")
				.replace("can't", "can not").replace("can’t", "can not");
	}

	private boolean isThirdPerson(String subject) {
		return "He".equalsIgnoreCase(subject) || "She".equalsIgnoreCase(subject)
				|| "It".equalsIgnoreCase(subject);
	}

	private boolean isUnitVerb(String token, Map<String, EnglishWord> unitWords) {
		EnglishWord word = unitWords.get(token);
		return word != null && word.getMeaning() != null && word.getMeaning().trim().startsWith("v.");
	}

	private String thirdPerson(String verb) {
		String lower = verb.toLowerCase(Locale.ROOT);
		String irregular = IRREGULAR_THIRD.get(lower);
		if (irregular != null) {
			return irregular;
		}
		if (lower.endsWith("s") || lower.endsWith("x") || lower.endsWith("z")
				|| lower.endsWith("ch") || lower.endsWith("sh") || lower.endsWith("o")) {
			return lower + "es";
		}
		if (lower.endsWith("y") && lower.length() > 1
				&& "aeiou".indexOf(lower.charAt(lower.length() - 2)) < 0) {
			return lower.substring(0, lower.length() - 1) + "ies";
		}
		return lower + "s";
	}

	private String baseForm(String verb) {
		String lower = verb.toLowerCase(Locale.ROOT);
		for (Map.Entry<String, String> entry : IRREGULAR_THIRD.entrySet()) {
			if (entry.getValue().equals(lower)) {
				return entry.getKey();
			}
		}
		if (lower.endsWith("ies") && lower.length() > 3) {
			return lower.substring(0, lower.length() - 3) + "y";
		}
		if (lower.endsWith("es") && lower.length() > 2) {
			String base = lower.substring(0, lower.length() - 2);
			if (base.endsWith("s") || base.endsWith("x") || base.endsWith("z")
					|| base.endsWith("ch") || base.endsWith("sh") || base.endsWith("o")) {
				return base;
			}
		}
		if (lower.endsWith("s") && lower.length() > 1) {
			return lower.substring(0, lower.length() - 1);
		}
		return lower;
	}

	private String gerund(String verb) {
		String lower = verb.toLowerCase(Locale.ROOT);
		if (lower.endsWith("ie")) {
			return lower.substring(0, lower.length() - 2) + "ying";
		}
		if (lower.endsWith("e") && !lower.endsWith("ee")) {
			return lower.substring(0, lower.length() - 1) + "ing";
		}
		return lower + "ing";
	}

	private String past(String verb) {
		String lower = verb.toLowerCase(Locale.ROOT);
		String irregular = IRREGULAR_PAST.get(lower);
		if (irregular != null) {
			return irregular;
		}
		if (lower.endsWith("e")) {
			return lower + "d";
		}
		if (lower.endsWith("y") && lower.length() > 1
				&& "aeiou".indexOf(lower.charAt(lower.length() - 2)) < 0) {
			return lower.substring(0, lower.length() - 1) + "ied";
		}
		return lower + "ed";
	}

	private String difficulty(String sentence, String grade, EnglishDifficultyUtil.Demand demand,
			List<String> options, String answer) {
		return EnglishDifficultyUtil.evaluate(sentence, answer, grade, demand,
				EnglishDifficultyUtil.countBlanks(sentence), options, null).getDLevel();
	}

	private String contentKey(String type, String version, String grade, String term, String unit,
			String sourceId, String extra) {
		return "fusion:" + type + ":" + version + ":" + grade + ":" + term + ":" + unit + ":"
				+ sourceId + ":" + Math.abs(String.valueOf(extra).hashCode());
	}

	/**
	 * 派生题（供组卷服务转换为内部题目对象）。
	 */
	public static class DerivedQuestion {

		private final String key;

		private final String module;

		private final String knowledgePoint;

		private final String questionType;

		private final String languageSkill;

		private final String cognitiveLevel;

		private final String difficulty;

		private final String title;

		private final SurveySchema.QuestionType type;

		private final String answer;

		private final List<String> answers;

		private final List<String> options;

		private final String analysis;

		public DerivedQuestion(String key, String module, String knowledgePoint, String questionType,
				String languageSkill, String cognitiveLevel, String difficulty, String title,
				SurveySchema.QuestionType type, String answer, List<String> answers, List<String> options,
				String analysis) {
			this.key = key;
			this.module = module;
			this.knowledgePoint = knowledgePoint;
			this.questionType = questionType;
			this.languageSkill = languageSkill;
			this.cognitiveLevel = cognitiveLevel;
			this.difficulty = difficulty;
			this.title = title;
			this.type = type;
			this.answer = answer;
			this.answers = answers;
			this.options = options;
			this.analysis = analysis;
		}

		public String key() {
			return key;
		}

		public String module() {
			return module;
		}

		public String knowledgePoint() {
			return knowledgePoint;
		}

		public String questionType() {
			return questionType;
		}

		public String languageSkill() {
			return languageSkill;
		}

		public String cognitiveLevel() {
			return cognitiveLevel;
		}

		public String difficulty() {
			return difficulty;
		}

		public String title() {
			return title;
		}

		public SurveySchema.QuestionType type() {
			return type;
		}

		public String answer() {
			return answer;
		}

		public List<String> answers() {
			return answers;
		}

		public List<String> options() {
			return options;
		}

		public String analysis() {
			return analysis;
		}
	}

	private enum GrammarFocus {

		GENERIC, BE, DO, MODAL, ARTICLE, PREPOSITION, PRONOUN, IMPERATIVE,
		TENSE_PAST, TENSE_PERFECT, TENSE_CONTINUOUS, TENSE_FUTURE, COMPARE_PAST_PERFECT,
		PASSIVE, COMPARATIVE, RELATIVE, OBJECT_CLAUSE, CONJUNCTION, ALTERNATIVE, EXCLAMATORY,
		ORDINAL, REFLEXIVE, INDEFINITE, WH

	}

	private static class Target {

		private final String token;

		private final String label;

		private final List<String> options;

		private final String blanked;

		Target(String token, String label, List<String> options) {
			this(token, label, options, null);
		}

		Target(String token, String label, List<String> options, String blanked) {
			this.token = token;
			this.label = label;
			this.options = options;
			this.blanked = blanked;
		}

		String token() {
			return token;
		}

		String label() {
			return label;
		}

		List<String> options() {
			return options;
		}

		String blanked() {
			return blanked;
		}
	}
}
