package cn.wisestar.research.paper.dto;

import java.util.List;

public record PaperDetailView(PaperView paper, List<PaperItemView> items) {
}
