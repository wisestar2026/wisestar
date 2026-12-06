package cn.wisestar.research.analysis.dto;

import java.util.List;

/** 真题与课次的匹配建议：matchedKps 为命中的知识点名称，matchCount 为命中个数。 */
public record LessonMatch(String lessonId, int seq, String title, List<String> matchedKps, int matchCount) {
}
