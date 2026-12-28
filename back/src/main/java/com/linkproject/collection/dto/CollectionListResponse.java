package com.linkproject.collection.dto;

import java.util.List;

/**
 * 내 서랍 목록 (COL-02). 페이지는 없다.
 *
 * @param items 미분류 서랍이 맨 위, 나머지는 최근 생성순
 */
public record CollectionListResponse(List<CollectionResponse> items) {
}
