package com.linkproject.reminder.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** 읽음 상태 변경 요청 (LINK-08, PUT /api/links/{linkId}/read-status). */
public record ReadStatusRequest(
	@Schema(description = "true면 읽음, false면 안 읽음", example = "false")
	@NotNull(message = "읽음 여부를 입력해 주세요.")
	Boolean read
) {
}
