package cn.wisestar.research.analysis.dto;

import java.math.BigDecimal;

/** 知识点考查统计：ratio 为分值占比（百分比 0-100，保留 1 位小数）。 */
public record KnowledgeStat(String knowledgeId, String knowledgeName, int count, BigDecimal totalScore, double ratio) {
}
