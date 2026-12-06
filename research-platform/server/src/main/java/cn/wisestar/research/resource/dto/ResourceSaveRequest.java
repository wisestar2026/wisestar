package cn.wisestar.research.resource.dto;

import java.util.List;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

import cn.wisestar.research.exam.dto.KpRef;

public record ResourceSaveRequest(@NotBlank(message = "资源名称不能为空") @Size(max = 200, message = "名称不超过 200 字") String name,
		@NotBlank(message = "资源链接不能为空") @Size(max = 500, message = "链接不超过 500 字") String url,
		String subject, String grade,
		@Size(max = 32, message = "分类不超过 32 字") String category,
		@Size(max = 1000, message = "简介不超过 1000 字") String intro, List<KpRef> kpRefs) {
}
