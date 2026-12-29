package com.linkproject.collection.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.collection.dto.CollectionCreateRequest;
import com.linkproject.collection.dto.CollectionDetailResponse;
import com.linkproject.collection.dto.CollectionListResponse;
import com.linkproject.collection.dto.CollectionUpdateRequest;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 서랍 API. 주소가 /api/collections로 시작한다. */
@Tag(name = "Collection", description = "서랍 생성·조회·이름·색상 변경·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/collections")
public class CollectionController {

	private final CollectionService collectionService;

	@Operation(summary = "서랍 만들기 (COL-01)",
			description = "이름은 앞뒤 공백을 지운 뒤 1~20자, 대소문자를 구분한다. 내 서랍 중 같은 이름이 있으면 409. "
					+ "색상을 보내지 않으면 GRAY. 미분류를 포함해 100개까지 만들 수 있다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "이름이 비었거나 20자 초과, 없는 색상",
			content = @Content(mediaType = "application/json", examples = {
				@ExampleObject(name = "이름 오류", value = """
					{"code":40000,"message":"입력값이 올바르지 않습니다.",\
					"content":{"fieldErrors":[{"field":"name","reason":"서랍 이름을 입력해 주세요."}]}}"""),
				@ExampleObject(name = "없는 색상",
					value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이름 중복, 서랍 100개 초과",
			content = @Content(mediaType = "application/json", examples = {
				@ExampleObject(name = "이름 중복",
					value = "{\"code\":40920,\"message\":\"이미 같은 이름의 서랍이 있습니다.\",\"content\":null}"),
				@ExampleObject(name = "100개 초과",
					value = "{\"code\":40921,\"message\":\"서랍은 100개까지 만들 수 있습니다.\",\"content\":null}")}))
	@PostMapping
	public ResponseEntity<ApiResponse<CollectionDetailResponse>> create(@LoginMember AuthMember member,
			@Valid @RequestBody CollectionCreateRequest request) {
		CollectionDetailResponse response = collectionService.create(member.memberId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
	}

	@Operation(summary = "내 서랍 목록 (COL-02)", description = "미분류 서랍이 맨 위, 나머지는 최근 생성순. 페이징 없음.")
	@GetMapping
	public ResponseEntity<ApiResponse<CollectionListResponse>> getMyCollections(@LoginMember AuthMember member) {
		return ResponseEntity.ok(ApiResponse.ok(collectionService.getMyCollections(member.memberId())));
	}

	@Operation(summary = "서랍 상세 (COL-03)", description = "링크 수에서 휴지통의 링크는 뺀다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
			useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 서랍",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(
				value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}")))
	@GetMapping("/{collectionId}")
	public ResponseEntity<ApiResponse<CollectionDetailResponse>> getDetail(@LoginMember AuthMember member,
			@PathVariable Long collectionId) {
		return ResponseEntity.ok(ApiResponse.ok(collectionService.getDetail(member.memberId(), collectionId)));
	}

	@Operation(summary = "서랍 이름·색상 변경 (COL-04, COL-07)",
			description = "보낸 값만 바꾼다. 이름 규칙은 서랍 만들기와 같고, 지금과 같은 이름을 보내도 된다. 미분류 서랍도 바꿀 수 있다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정 성공",
			useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "이름이 비었거나 20자 초과, 없는 색상",
			content = @Content(mediaType = "application/json", examples = {
				@ExampleObject(name = "이름 오류", value = """
					{"code":40000,"message":"입력값이 올바르지 않습니다.",\
					"content":{"fieldErrors":[{"field":"name","reason":"서랍 이름을 입력해 주세요."}]}}"""),
				@ExampleObject(name = "없는 색상",
					value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 서랍",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(
				value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이름 중복",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(
				value = "{\"code\":40920,\"message\":\"이미 같은 이름의 서랍이 있습니다.\",\"content\":null}")))
	@PatchMapping("/{collectionId}")
	public ResponseEntity<ApiResponse<CollectionDetailResponse>> update(@LoginMember AuthMember member,
			@PathVariable Long collectionId, @Valid @RequestBody CollectionUpdateRequest request) {
		return ResponseEntity.ok(ApiResponse.ok(collectionService.update(member.memberId(), collectionId, request)));
	}
}
