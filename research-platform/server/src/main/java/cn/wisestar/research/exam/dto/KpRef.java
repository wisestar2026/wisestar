package cn.wisestar.research.exam.dto;

/** 知识点引用：id 来自远端图谱节点或教研自研知识点，name 用于展示与离线分析。 */
public record KpRef(String id, String name) {
}
