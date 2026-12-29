package com.linkproject.link.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** 일괄 이동 요청 (LINK-11). 링크 ID 규칙은 {@link LinkIdsRequest}와 같다. */
public record LinkBulkMoveRequest(
	@Schema(description = "링크 ID 1~50개. 중복은 제거하고 센다", example = "[10, 11]")
	@NotEmpty(message = "링크를 1개 이상 선택해 주세요.")
	List<@NotNull(message = "링크 ID를 입력해 주세요.") Long> linkIds,

	@Schema(description = "옮길 서랍 ID", example = "2")
	@NotNull(message = "옮길 서랍을 선택해 주세요.")
	Long collectionId
) {

	/** 검증하기 전에 중복을 뺀다. null이 많이 담겨 와도 하나만 검사한다. */
	public LinkBulkMoveRequest {
		linkIds = linkIds == null ? null : linkIds.stream().distinct().toList();
	}
}
