package cn.wisestar.server.domain.dto;

import lombok.Data;

/**
 * 批量调整题目难度请求。
 *
 * <p>用于题目管理页勾选多道题目后统一设置难度，服务端逐个更新顶层
 * {@code difficulty} 与 {@code template.attribute.difficulty} 快照，
 * 保证列表筛选与入卷快照口径一致。</p>
 *
 * @author wisestar
 * @date 2026/12/12
 */
@Data
public class TemplateDifficultyBatchRequest {

	/** 待调整的题目 id 列表 */
	private java.util.List<String> ids;

	/** 目标难度：easy / medium / hard */
	private String difficulty;
}
