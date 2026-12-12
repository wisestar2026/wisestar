package cn.wisestar.server.domain.dto.english;

import lombok.Data;

/**
 * 英语句子视图 DTO。
 *
 * @author wisestar
 * @date 2026/9/15
 */
@Data
public class EnglishSentenceView {

	private String id;

	/** 英文句子 */
	private String en;

	/** 中文释义 */
	private String zh;

	/** 音频 URL */
	private String audioUrl;

	/** 服务端语音包是否已生成（默认语速缓存存在；管理端列表展示用） */
	private Boolean audioCached;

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

	/** 单元内排序 */
	private Integer sort;

	/** 熟练度（用户句子本，未学习为 0） */
	private Integer familiarity;

	/** 累计答对次数 */
	private Integer correctCount;

	/** 累计答错次数 */
	private Integer wrongCount;

	/** 已使用的考察角度（句式通关各题型的覆盖口径，推荐下一个角度时排除） */
	private java.util.List<String> angleUsed;

	/** 已答对过的考察角度（进度条按答对统计，答错的题型不计入） */
	private java.util.List<String> angleCorrect;

	/** 掌握三态：familiar / ordinary / unfamiliar */
	private String masteryState;

	/** 掌握三态中文标签：熟练 / 一般 / 陌生 */
	private String masteryStateLabel;

	/** 掌握等级：0 未掌握 / 1 待巩固 / 2 熟悉 / 3 掌握（与单词同一「双证据」口径） */
	private Integer masteryLevel;

	/** 掌握等级中文标签：未掌握 / 待巩固 / 熟悉 / 掌握 */
	private String masteryLabel;

	/** 完全掌握必做角度（固定集合） */
	private java.util.List<String> requiredAngles;

	/** 加权熟悉度（0~100，难题型权重更高） */
	private Integer coverageRate;

	/** 是否完全掌握：必做角度全部答对过 */
	private Boolean fullyMastered;

}
