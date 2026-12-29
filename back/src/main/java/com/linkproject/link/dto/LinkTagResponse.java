package com.linkproject.link.dto;

import com.linkproject.global.entity.Color;
import com.linkproject.tag.entity.Tag;

/** 링크에 붙은 태그 (TAG-02). */
public record LinkTagResponse(Long tagId, String name, Color color) {

	public static LinkTagResponse from(Tag tag) {
		return new LinkTagResponse(tag.getId(), tag.getName(), tag.getColor());
	}
}
