package com.linkproject.tag.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.tag.dto.TagCreateRequest;
import com.linkproject.tag.dto.TagListResponse;
import com.linkproject.tag.dto.TagResponse;
import com.linkproject.tag.service.TagService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 태그 API. 주소가 /api/tags로 시작한다. */
@Tag(name = "Tag", description = "태그 생성·목록·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/tags")
public class TagController {

	private final TagService tagService;

	@Operation(summary = "태그 만들기 (TAG-01)",
		description = "이름은 앞뒤 공백을 지운 뒤 1~20자. 대소문자만 다른 이름도 같은 이름으로 보고 409. "
			+ "색상을 보내지 않으면 GRAY. 50개까지 만들 수 있고, 모든 서랍에서 함께 쓴다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "생성 성공",
		useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "이름 규칙에 맞지 않음, 없는 색상",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "이름 오류", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"name","reason":"태그 이름을 입력해 주세요."}]}}"""),
			@ExampleObject(name = "없는 색상",
				value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "이름 중복, 태그 50개 초과",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "이름 중복",
				value = "{\"code\":40980,\"message\":\"이미 같은 이름의 태그가 있습니다.\",\"content\":null}"),
			@ExampleObject(name = "50개 초과",
				value = "{\"code\":40981,\"message\":\"태그는 50개까지 만들 수 있습니다.\",\"content\":null}")}))
	@PostMapping
	public ResponseEntity<ApiResponse<TagResponse>> create(@LoginMember AuthMember member,
		@Valid @RequestBody TagCreateRequest request) {
		TagResponse response = tagService.create(member.memberId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
	}

	@Operation(summary = "내 태그 목록 (TAG-04)", description = "대소문자를 구분하지 않는 이름순. 링크가 없는 태그도 나온다. 링크 수는 휴지통 제외. 페이징 없음.")
	@GetMapping
	public ResponseEntity<ApiResponse<TagListResponse>> getMyTags(@LoginMember AuthMember member) {
		return ResponseEntity.ok(ApiResponse.ok(tagService.getMyTags(member.memberId())));
	}
}
