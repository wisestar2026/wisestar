package cn.wisestar.server.domain.dto.english;

import lombok.Data;

/**
 * 英语单词视图 DTO。
 *
 * @author wisestar
 * @date 2026/8/30
 */
@Data
public class EnglishWordView {

	private String id;

	/** 单词拼写 */
	private String spell;

	/** 音标 */
	private String phonetic;

	/** 释义 */
	private String meaning;

	/** 图片 URL */
	private String imageUrl;

	/** 音频 URL */
	private String audioUrl;

	/** 服务端语音包（默认语速）是否已生成；管理端列表展示用 */
	private Boolean audioCached;

	/** 服务端语音包（练习语速 125）是否已生成；管理端列表展示用 */
	private Boolean audioPracticeCached;

	/** 例句 */
	private String exampleSentence;

	/** 教材版本 */
	private String version;

	/** 年级 */
	private String grade;

	/** 学期/册别（上册/下册） */
	private String term;

	/** 单元 */
	private String unit;

	/** 小节 */
	private String section;

	/** 掌握层级（四会/三会） */
	private String level;

	/** 熟练度（用户单词本） */
	private Integer familiarity;

	/** 累计答对（认识）次数 */
	private Integer correctCount;

	/** 累计答错（不认识）次数 */
	private Integer wrongCount;

	/** 是否需加强（多次不认识） */
	private Boolean weak;

	/** 练习首答总次数（仅练习/巩固的首答） */
	private Integer quizTotal;

	/** 练习首答答对次数 */
	private Integer quizFirstCorrect;

	/** 练习首答正确率（0~100） */
	private Integer firstCorrectRate;

	/** 掌握度等级：0 未掌握 / 1 待巩固 / 2 熟悉 / 3 掌握 */
	private Integer masteryLevel;

	/** 掌握度标签：未掌握 / 待巩固 / 熟悉 / 掌握 */
	private String masteryLabel;

	/** 下次复习时间（为空表示尚未进入复习队列） */
	private java.util.Date nextReviewTime;

	/** 掌握三态：familiar / ordinary / unfamiliar（与单词本 familiarity 并存，语义不同） */
	private String masteryState;

	/** 掌握三态中文标签：熟练 / 一般 / 陌生 */
	private String masteryStateLabel;

	/** 已使用的考察角度（推荐下一个角度时排除） */
	private java.util.List<String> angleUsed;

	/** 已答对过的考察角度（掌握判定按答对统计） */
	private java.util.List<String> angleCorrect;

	/** 完全掌握必做角度（固定集合） */
	private java.util.List<String> requiredAngles;

	/** 加权熟悉度（0~100，难题型权重更高） */
	private Integer coverageRate;

	/** 是否完全掌握：必做角度全部答对过 */
	private Boolean fullyMastered;

}
