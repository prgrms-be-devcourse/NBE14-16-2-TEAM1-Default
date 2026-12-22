package com.linkproject.link.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.service.LinkService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Link", description = "링크 추가·조회·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/links")
public class LinkController {

	private final LinkService linkService;

	@Operation(summary = "링크 추가 (LINK-01)", description = "서랍을 고르지 않으면 미분류 서랍에 저장한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "추가 성공",
		useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "같은 서랍에 같은 URL이 있음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40930,\"message\":\"이미 서랍에 저장된 URL입니다.\",\"content\":null}")))
	@PostMapping
	public ResponseEntity<ApiResponse<LinkDetailResponse>> create(@LoginMember AuthMember member,
		@Valid @RequestBody LinkCreateRequest request) {
		LinkDetailResponse response = linkService.create(member.memberId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
	}

	@Operation(summary = "링크 상세 (LINK-03)", description = "없거나 남의 링크면 404.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@GetMapping("/{linkId}")
	public ResponseEntity<ApiResponse<LinkDetailResponse>> getLink(@LoginMember AuthMember member,
		@PathVariable Long linkId) {
		LinkDetailResponse response = linkService.getLink(member.memberId(), linkId);
		return ResponseEntity.ok(ApiResponse.ok(response));
	}

	@Operation(summary = "링크 수정 (LINK-04)",
		description = "보낸 값만 바꾼다. 제목을 빈 값으로 보내면 URL이 제목이 되고, 메모를 빈 값으로 보내면 메모를 지운다. "
			+ "URL이 바뀌면 보강을 다시 한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력값 오류·잘못된 URL",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 입력값 오류", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"url","reason":"URL을 입력해 주세요."}]}}"""),
			@ExampleObject(name = "40030 잘못된 URL",
				value = "{\"code\":40030,\"message\":\"올바른 URL이 아닙니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "같은 서랍에 같은 URL이 있음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40930,\"message\":\"이미 서랍에 저장된 URL입니다.\",\"content\":null}")))
	@PatchMapping("/{linkId}")
	public ResponseEntity<ApiResponse<LinkDetailResponse>> update(@LoginMember AuthMember member,
		@PathVariable Long linkId, @Valid @RequestBody LinkUpdateRequest request) {
		LinkDetailResponse response = linkService.update(member.memberId(), linkId, request);
		return ResponseEntity.ok(ApiResponse.ok(response));
	}

	@Operation(summary = "링크 삭제 (LINK-05)", description = "휴지통 없이 바로 지운다. 없거나 남의 링크면 404.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "삭제 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@DeleteMapping("/{linkId}")
	public ResponseEntity<ApiResponse<Void>> delete(@LoginMember AuthMember member, @PathVariable Long linkId) {
		linkService.delete(member.memberId(), linkId);
		return ResponseEntity.ok(ApiResponse.ok());
	}
}
