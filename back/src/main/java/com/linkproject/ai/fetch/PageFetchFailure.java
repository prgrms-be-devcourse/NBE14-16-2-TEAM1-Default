package com.linkproject.ai.fetch;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 페이지 가져오기 실패 사유. 링크 자동 보강(#38)이 link.enrich_error에 description을 저장한다.
 */
@Getter
@RequiredArgsConstructor
public enum PageFetchFailure {

	INVALID_URL("올바른 http·https 주소가 아닙니다."),
	BLOCKED_ADDRESS("내부망 주소라 가져올 수 없습니다."),
	UNKNOWN_HOST("주소를 찾을 수 없습니다."),
	TIMEOUT("응답 시간이 초과되었습니다."),
	TOO_MANY_REDIRECTS("리다이렉트가 너무 많습니다."),
	HTTP_ERROR("페이지가 오류를 응답했습니다."),
	UNSUPPORTED_CONTENT("HTML 페이지가 아닙니다."),
	NETWORK_ERROR("페이지를 가져오지 못했습니다.");

	private final String description;
}
