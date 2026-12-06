package cn.wisestar.research.paper.dto;

import java.util.List;

import javax.validation.constraints.NotEmpty;

public record PaperReorderRequest(@NotEmpty(message = "题目顺序不能为空") List<String> itemIds) {
}
