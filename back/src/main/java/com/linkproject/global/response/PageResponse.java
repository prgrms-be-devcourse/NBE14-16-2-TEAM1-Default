package com.linkproject.global.response;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * 목록 API의 공통 페이지 응답. 목록 필드 이름은 {@code items}다.
 * 요청 파라미터: page(0부터, 기본 0), size(기본 20, 최대 100).
 *
 * <pre>{@code
 * Page<Link> links = linkRepository.findByCollectionId(collectionId, pageable);
 * PageResponse<LinkSummary> body = PageResponse.from(links, LinkSummary::from);
 * return ResponseEntity.ok(ApiResponse.ok(body));
 * }</pre>
 */
public record PageResponse<T>(
		List<T> items,
		int page,
		int size,
		long totalElements,
		int totalPages,
		boolean hasNext
) {

	/** 이미 DTO로 바꾼 Page를 그대로 감싼다. */
	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(
				page.getContent(),
				page.getNumber(),
				page.getSize(),
				page.getTotalElements(),
				page.getTotalPages(),
				page.hasNext()
		);
	}

	/** 엔티티 Page를 받아 DTO로 바꾸면서 감싼다. */
	public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
		return from(page.map(mapper));
	}
}
