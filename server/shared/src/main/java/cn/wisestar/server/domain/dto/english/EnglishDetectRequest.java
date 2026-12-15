package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语知识点检测组卷请求。
 *
 * <p>在所选单元范围内按题量与难度组卷，只包含单词、句式、语法；
 * 阅读属专项练习不进入检测，完形填空如有缓存则以一整篇大题附加。</p>
 *
 * @author wisestar
 * @date 2026/12/15
 */
@Data
public class EnglishDetectRequest {

	/** 教材版本 */
	private String version;

	/** 年级 */
	private String grade;

	/** 学期/册别 */
	private String term;

	/** 检测单元（为空时取当前册别全部单元） */
	private List<String> units = new ArrayList<>();

	/** 题量，默认 10，范围 1~40 */
	private Integer questionCount;

	/** 难度筛选：D1~D5；兼容 easy / medium / hard；为空表示不限 */
	private String difficulty;

	/** 是否附加一篇完形填空（仅有缓存时附加） */
	private Boolean includeCloze;

}
