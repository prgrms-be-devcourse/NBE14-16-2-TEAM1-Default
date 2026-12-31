package com.linkproject.link.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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
import com.linkproject.global.response.PageResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkBulkMoveRequest;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.dto.LinkDetailResponse;
import com.linkproject.link.dto.LinkIdsRequest;
import com.linkproject.link.dto.LinkSearchRequest;
import com.linkproject.link.dto.LinkSummary;
import com.linkproject.link.dto.LinkUpdateRequest;
import com.linkproject.link.service.LinkSearchService;
import com.linkproject.link.service.LinkService;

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
public class LinkController {

	private final LinkService linkService;
	private final LinkSearchService linkSearchService;

	@Operation(summary = "링크 추가 (LINK-01)",
		description = "서랍을 고르지 않으면 미분류 서랍에 저장한다. tagIds로 태그를 최대 10개 붙인다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "추가 성공",
		useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 서랍·태그",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40420 서랍 없음",
				value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}"),
			@ExampleObject(name = "40480 태그 없음",
				value = "{\"code\":40480,\"message\":\"태그를 찾을 수 없습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "서랍이 가득 참",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40932,\"message\":\"서랍에 담을 수 있는 링크 수를 넘었습니다.\",\"content\":null}")))
	@PostMapping
	public ResponseEntity<ApiResponse<LinkSummary>> create(@LoginMember AuthMember member,
		@Valid @RequestBody LinkCreateRequest request) {
		LinkSummary response = linkService.create(member.memberId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
	}

	@Operation(summary = "링크 검색 (LINK-07)",
		description = "보낸 조건을 모두 만족하는 내 링크를 찾는다. 조건을 하나도 보내지 않으면 빈 목록을 돌려준다. "
			+ "휴지통의 링크는 나오지 않는다. "
			+ "sort는 createdAt,desc(기본), createdAt,asc, title,asc만 허용한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "허용하지 않은 정렬, 잘못된 형식",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 허용하지 않은 정렬", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"sort",\
				"reason":"정렬은 createdAt,desc·createdAt,asc·title,asc 중 하나만 사용할 수 있습니다."}]}}"""),
			@ExampleObject(name = "40001 잘못된 형식",
				value = "{\"code\":40001,\"message\":\"요청 값의 타입이 올바르지 않습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 서랍",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}")))
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<LinkSummary>>> search(@LoginMember AuthMember member,
		@ParameterObject LinkSearchRequest request,
		@ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
		Pageable pageable) {
		PageResponse<LinkSummary> response = linkSearchService.search(member.memberId(), request, pageable);
		return ResponseEntity.ok(ApiResponse.ok(response));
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

	@Operation(summary = "링크 수정 (LINK-04, LINK-06, LINK-09)",
		description = "보낸 값만 바꾼다. 제목을 빈 값으로 보내면 URL이 제목이 되고, 메모를 빈 값으로 보내면 메모를 지운다. "
			+ "URL이 바뀌면 보강을 다시 한다. collectionId를 보내면 그 서랍으로 옮긴다. "
			+ "태그는 보낸 목록으로 교체하고 []이면 모두 뗀다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정 성공")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력값 오류·잘못된 URL",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 입력값 오류", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"url","reason":"URL을 입력해 주세요."}]}}"""),
			@ExampleObject(name = "40030 잘못된 URL",
				value = "{\"code\":40030,\"message\":\"올바른 URL이 아닙니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크·서랍·태그",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40430 링크 없음",
				value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}"),
			@ExampleObject(name = "40420 서랍 없음",
				value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}"),
			@ExampleObject(name = "40480 태그 없음",
				value = "{\"code\":40480,\"message\":\"태그를 찾을 수 없습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "옮길 서랍이 가득 참",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40932,\"message\":\"서랍에 담을 수 있는 링크 수를 넘었습니다.\",\"content\":null}")))
	@PatchMapping("/{linkId}")
	public ResponseEntity<ApiResponse<LinkDetailResponse>> update(@LoginMember AuthMember member,
		@PathVariable Long linkId, @Valid @RequestBody LinkUpdateRequest request) {
		LinkDetailResponse response = linkService.update(member.memberId(), linkId, request);
		return ResponseEntity.ok(ApiResponse.ok(response));
	}

	@Operation(summary = "링크 삭제 (LINK-05)", description = "휴지통으로 옮긴다. 없거나 남의 링크, 이미 휴지통에 있는 링크면 404.")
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

	@Operation(summary = "일괄 이동 (LINK-11)",
		description = "여러 링크를 한 서랍으로 옮긴다. 하나라도 실패하면 아무것도 옮기지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "이동 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력값 오류·50개를 넘음",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 링크를 고르지 않음", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"linkIds","reason":"링크를 1개 이상 선택해 주세요."}]}}"""),
			@ExampleObject(name = "40031 50개를 넘음",
				value = "{\"code\":40031,\"message\":\"한 번에 처리할 수 있는 링크는 최대 50개입니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크·서랍",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40430 링크 없음",
				value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}"),
			@ExampleObject(name = "40420 서랍 없음",
				value = "{\"code\":40420,\"message\":\"서랍을 찾을 수 없습니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "옮길 서랍이 가득 참",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40932,\"message\":\"서랍에 담을 수 있는 링크 수를 넘었습니다.\",\"content\":null}")))
	@PostMapping("/bulk-move")
	public ResponseEntity<ApiResponse<Void>> bulkMove(@LoginMember AuthMember member,
		@Valid @RequestBody LinkBulkMoveRequest request) {
		linkService.bulkMove(member.memberId(), request.linkIds(), request.collectionId());
		return ResponseEntity.ok(ApiResponse.ok());
	}

	@Operation(summary = "일괄 삭제 (LINK-12)",
		description = "여러 링크를 휴지통으로 옮긴다. 하나라도 실패하면 아무것도 지우지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "삭제 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "입력값 오류·50개를 넘음",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 링크를 고르지 않음", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"linkIds","reason":"링크를 1개 이상 선택해 주세요."}]}}"""),
			@ExampleObject(name = "40031 50개를 넘음",
				value = "{\"code\":40031,\"message\":\"한 번에 처리할 수 있는 링크는 최대 50개입니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "없거나 남의 링크",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@PostMapping("/bulk-delete")
	public ResponseEntity<ApiResponse<Void>> bulkDelete(@LoginMember AuthMember member,
		@Valid @RequestBody LinkIdsRequest request) {
		linkService.bulkDelete(member.memberId(), request.linkIds());
		return ResponseEntity.ok(ApiResponse.ok());
	}
}
