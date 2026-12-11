package cn.wisestar.server.domain.dto.english;

import cn.wisestar.server.domain.dto.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 英语课文跟读后台查询 DTO。
 *
 * @author wisestar
 * @date 2026/12/08
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class EnglishReadAloudQuery extends PageQuery {

	/** 教材版本 */
	private String version;

	/** 年级 */
	private String grade;

	/** 学期/册别（上册/下册） */
	private String term;

	/** 单元 */
	private String unit;

	/** 标题关键字 */
	private String keyword;

}
