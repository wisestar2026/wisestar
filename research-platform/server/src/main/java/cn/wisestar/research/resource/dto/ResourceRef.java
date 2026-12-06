package cn.wisestar.research.resource.dto;

import cn.wisestar.research.resource.ResearchResource;

public record ResourceRef(String id, String name, String url) {

	public static ResourceRef of(ResearchResource resource) {
		return new ResourceRef(resource.getId(), resource.getName(), resource.getUrl());
	}

}
