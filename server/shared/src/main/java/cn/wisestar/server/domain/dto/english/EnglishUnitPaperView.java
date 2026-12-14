package cn.wisestar.server.domain.dto.english;

import cn.wisestar.server.domain.dto.student.StudentQuestionView;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语单元测评整卷视图（按大题组织）。
 *
 * <p>初中单元测评按五类题型各 2 道大题呈现，一个大题的全部小题放在同一区块内；
 * 词库、短文等材料挂在大题上，只下发一次。</p>
 *
 * @author wisestar
 * @date 2026/12/13
 */
@Data
public class EnglishUnitPaperView {

	/** 试卷标题 */
	private String title;

	/** 实际题目数（按小题/空位计数） */
	private Integer total = 0;

	/** 大题列表 */
	private List<Section> sections = new ArrayList<>();

	/**
	 * 一个大题区块。
	 */
	@Data
	public static class Section {

		/** 单元内唯一，格式 kind-序号 */
		private String sectionKey;

		/** pronunciation / wordform / rewrite / translation / wordbank */
		private String kind;

		/** 大题顺序 1—10 */
		private Integer order;

		/** 大题标题 */
		private String title;

		/** 指导语 */
		private String instruction;

		/** 本大题小题数（选词填空按空位数） */
		private Integer questionCount;

		/** 选词填空词库 */
		private List<String> wordBank = new ArrayList<>();

		/** 选词填空短文型正文 */
		private String passage;

		/** 选词填空短文型标题 */
		private String passageTitle;

		/** 本大题小题 */
		private List<StudentQuestionView> questions = new ArrayList<>();

	}

}
