package com.linkproject.link.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.service.LinkService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "링크", description = "링크 추가·조회·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/links")
public class LinkController {

	private final LinkService linkService;

	@Operation(summary = "링크 추가 (LINK-01)", description = "서랍을 고르지 않으면 미분류 서랍에 저장한다.")
	@PostMapping
	public ResponseEntity<ApiResponse<LinkDetailResponse>> create(@LoginMember AuthMember member,
		@Valid @RequestBody LinkCreateRequest request) {
		LinkDetailResponse response = linkService.create(member.memberId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
	}
}
