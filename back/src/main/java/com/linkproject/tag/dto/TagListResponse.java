package com.linkproject.tag.dto;

import java.util.List;

/**
 * 내 태그 목록 (TAG-04). 페이지는 없다.
 *
 * @param items 이름순. 링크가 없는 태그도 들어 있다
 */
public record TagListResponse(List<TagResponse> items) {
}
