package com.linkproject.reminder.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ReadStatusRequest(
	@Schema(description = "true면 읽음, false면 안 읽음", example = "false")
	@NotNull(message = "읽음 여부를 입력해 주세요.")
	Boolean read
) {
}
