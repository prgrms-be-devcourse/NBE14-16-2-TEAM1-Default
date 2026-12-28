package com.linkproject.link.dto;

import com.linkproject.global.entity.Color;

/** 링크에 붙은 태그. #108에서 실제 태그로 채운다. */
public record LinkTagResponse(Long tagId, String name, Color color) {
}
