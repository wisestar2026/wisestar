package cn.wisestar.server.domain.dto;

import lombok.Data;

/**
 * 批量调整题目难度结果。
 *
 * @author wisestar
 * @date 2026/12/12
 */
@Data
public class TemplateDifficultyBatchView {

	/** 成功更新难度的数量 */
	private int updated;

	/** 题目不存在或更新失败的数量 */
	private int failed;
}
