package com.linkproject.link.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.response.PageResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.service.LinkService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** 서랍 안의 링크 API. 주소가 /api/collections/{collectionId}/links로 시작한다. */
@Tag(name = "Link", description = "링크 추가·조회·검색·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/collections/{collectionId}/links")
public class CollectionLinkController {

	private final LinkService linkService;

	@Operation(summary = "서랍의 링크 목록 (LINK-02)",
		description = "sort는 createdAt,desc(기본)·createdAt,asc·title,asc만 허용한다. 남의 서랍이면 404.")
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<LinkSummary>>> getCollectionLinks(
		@LoginMember AuthMember member,
		@PathVariable Long collectionId,
		@Parameter(description = "true: 읽은 것만, false: 안 읽은 것만, 비우면 전체")
		@RequestParam(required = false) Boolean read,
		@ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
		Pageable pageable) {
		PageResponse<LinkSummary> response = linkService.getCollectionLinks(member.memberId(), collectionId, read,
			pageable);
		return ResponseEntity.ok(ApiResponse.ok(response));
	}
}
