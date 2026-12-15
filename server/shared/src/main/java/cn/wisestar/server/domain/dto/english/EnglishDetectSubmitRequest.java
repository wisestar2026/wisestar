package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 英语知识点检测交卷请求。
 *
 * @author wisestar
 * @date 2026/12/15
 */
@Data
public class EnglishDetectSubmitRequest {

	/** 教材版本 */
	private String version;

	/** 年级 */
	private String grade;

	/** 学期/册别 */
	private String term;

	/** 检测单元 */
	private List<String> units = new ArrayList<>();

	/** 普通题作答 */
	private List<EnglishUnitPaperSubmitRequest.Item> items = new ArrayList<>();

	/** 完形所属单元 */
	private String clozeUnit;

	/** 完形篇号 */
	private Integer clozeArticleNo;

	/** 完形各空作答：空号（1 起）→ 选项下标（0 起） */
	private Map<String, Integer> clozeAnswers = new LinkedHashMap<>();

	/** 作答用时（毫秒） */
	private Long durationMs;

}
