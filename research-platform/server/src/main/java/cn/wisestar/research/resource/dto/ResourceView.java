package cn.wisestar.research.resource.dto;

import java.time.LocalDateTime;
import java.util.List;

import cn.wisestar.research.exam.dto.KpRef;
import cn.wisestar.research.resource.ResearchResource;

public record ResourceView(String id, String name, String url, String subject, String grade, String category,
		String intro, List<KpRef> kpRefs, String ownerName, String createBy, LocalDateTime createAt,
		LocalDateTime updateAt) {

	public static ResourceView of(ResearchResource resource, List<KpRef> kpRefs) {
		return new ResourceView(resource.getId(), resource.getName(), resource.getUrl(), resource.getSubject(),
				resource.getGrade(), resource.getCategory(), resource.getIntro(), kpRefs, resource.getOwnerName(),
				resource.getCreateBy(), resource.getCreateAt(), resource.getUpdateAt());
	}

}
