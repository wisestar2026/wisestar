package cn.wisestar.server.domain.dto.english;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语组卷可选项（按学员的未消灭错题汇总题型与单元）。
 *
 * @author wisestar
 * @date 2026/12/15
 */
@Data
public class EnglishPaperOptionsView {

	/** 可选题型（按出现题数从多到少） */
	private List<ModuleOption> modules = new ArrayList<>();

	/** 可选单元（按错题数从多到少，即薄弱优先） */
	private List<UnitOption> units = new ArrayList<>();

	/** 未消灭错题总数 */
	private Integer wrongCount;

	/** 单个题型选项 */
	@Data
	public static class ModuleOption {

		/** reading / cloze / unit */
		private String value;

		/** 展示名，如「阅读理解」 */
		private String label;

		/** 该题型错题数 */
		private Integer count;

	}

	/** 单个单元选项 */
	@Data
	public static class UnitOption {

		private String value;

		/** 该单元错题数（越多越薄弱） */
		private Integer count;

	}

}
