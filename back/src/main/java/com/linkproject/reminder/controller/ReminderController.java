package com.linkproject.reminder.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.reminder.dto.ReadStatusRequest;
import com.linkproject.reminder.dto.RemindDateRequest;
import com.linkproject.reminder.service.ReminderService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Link", description = "링크 추가·조회·검색·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/links")
public class ReminderController {

	private final ReminderService reminderService;

	@Operation(summary = "읽음 상태 변경 (LINK-08)",
		description = "이미 같은 상태면 아무것도 바꾸지 않고 성공한다. 안 읽음으로 되돌리면 미열람 알림을 오늘부터 다시 센다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "변경 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "읽음 여부가 없음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			name = "40000 읽음 여부가 없음", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"read","reason":"읽음 여부를 입력해 주세요."}]}}""")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@PutMapping("/{linkId}/read-status")
	public ResponseEntity<ApiResponse<LinkDetailResponse>> changeReadStatus(@LoginMember AuthMember member,
		@PathVariable Long linkId, @Valid @RequestBody ReadStatusRequest request) {
		LinkDetailResponse response = reminderService.changeReadStatus(member.memberId(), linkId, request.read());
		return ResponseEntity.ok(ApiResponse.ok(response));
	}

	@Operation(summary = "리마인드 날짜 지정·해제 (LINK-13)",
		description = "내일부터 지정할 수 있다. null을 보내면 해제하고, 이미 없어도 성공한다. 수정일은 바뀌지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "변경 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "날짜가 잘못됐거나 없음",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 오늘이나 지난 날짜", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"remindDate","reason":"내일 이후의 날짜를 입력해 주세요."}]}}"""),
			@ExampleObject(name = "40001 remindDate가 없거나 날짜가 아님", value = """
				{"code":40001,"message":"요청 값의 타입이 올바르지 않습니다.","content":null}""")
		}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@PutMapping("/{linkId}/remind-date")
	public ResponseEntity<ApiResponse<LinkDetailResponse>> changeRemindDate(@LoginMember AuthMember member,
		@PathVariable Long linkId, @Valid @RequestBody RemindDateRequest request) {
		LinkDetailResponse response = reminderService.changeRemindDate(member.memberId(), linkId, request.remindDate());
		return ResponseEntity.ok(ApiResponse.ok(response));
	}
}
