package com.linkproject.link.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** 여러 링크를 한 번에 처리하는 요청. 중복을 제거하고 50개까지 받으며, 개수는 서비스에서 확인한다 (40031). */
public record LinkIdsRequest(
	@Schema(description = "링크 ID 1~50개. 중복은 제거하고 센다", example = "[10, 11]")
	@NotEmpty(message = "링크를 1개 이상 선택해 주세요.")
	List<@NotNull(message = "링크 ID를 입력해 주세요.") Long> linkIds
) {

	/** 검증하기 전에 중복을 뺀다. null이 많이 담겨 와도 하나만 검사한다. */
	public LinkIdsRequest {
		linkIds = linkIds == null ? null : linkIds.stream().distinct().toList();
	}
}
