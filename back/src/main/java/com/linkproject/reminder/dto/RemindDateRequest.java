package com.linkproject.reminder.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.OptBoolean;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;

/**
 * 리마인드 날짜 지정과 해제 요청 (LINK-13, PUT /api/links/{linkId}/remind-date).
 *
 * <p>해제하려면 null을 직접 보낸다. 항목이 없거나 빈 문자열이면 40001로 거부해, 잘못 보낸 요청이 날짜를 지우지 않게 한다.
 */
public record RemindDateRequest(
	@Schema(description = "리마인드 날짜. 내일부터 정할 수 있고, null이면 해제한다", example = "2027-12-31", nullable = true)
	@JsonProperty(required = true)
	@JsonFormat(lenient = OptBoolean.FALSE)
	@Future(message = "내일 이후의 날짜를 입력해 주세요.")
	LocalDate remindDate
) {
}
