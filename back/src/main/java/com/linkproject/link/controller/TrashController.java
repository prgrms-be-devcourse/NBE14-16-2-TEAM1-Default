package com.linkproject.link.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.linkproject.global.response.ApiResponse;
import com.linkproject.global.response.PageResponse;
import com.linkproject.global.security.AuthMember;
import com.linkproject.global.security.LoginMember;
import com.linkproject.link.dto.LinkIdsRequest;
import com.linkproject.link.dto.TrashLinkResponse;
import com.linkproject.link.service.TrashService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Trash", description = "휴지통 조회·링크 복구·영구 삭제·비우기")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trash/links")
public class TrashController {

	private final TrashService trashService;

	@Operation(summary = "휴지통 조회 (TRASH-02)",
		description = "항상 최근 삭제순이고 sort는 쓰지 않는다. autoDeleteAt은 삭제한 시각에서 30일 뒤다.")
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<TrashLinkResponse>>> getTrashLinks(@LoginMember AuthMember member,
		@ParameterObject @PageableDefault(size = 20) Pageable pageable) {
		return ResponseEntity.ok(ApiResponse.ok(trashService.getTrashLinks(member.memberId(), pageable)));
	}

	@Operation(summary = "링크 복구 (TRASH-03)",
		description = "원래 서랍으로 되돌린다. 하나라도 실패하면 아무것도 복구하지 않는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "복구 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "링크를 고르지 않음·50개를 넘음",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 링크를 고르지 않음", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"linkIds","reason":"링크를 1개 이상 선택해 주세요."}]}}"""),
			@ExampleObject(name = "40031 50개를 넘음",
				value = "{\"code\":40031,\"message\":\"한 번에 처리할 수 있는 링크는 최대 50개입니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "내 휴지통에 없는 링크가 있음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "되돌릴 서랍이 가득 참",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40932,\"message\":\"서랍에 담을 수 있는 링크 수를 넘었습니다.\",\"content\":null}")))
	@PostMapping("/restore")
	public ResponseEntity<ApiResponse<Void>> restore(@LoginMember AuthMember member,
		@Valid @RequestBody LinkIdsRequest request) {
		trashService.restore(member.memberId(), request.linkIds());
		return ResponseEntity.ok(ApiResponse.ok());
	}

	@Operation(summary = "영구 삭제 (TRASH-04)",
		description = "되돌릴 수 없다. 하나라도 실패하면 아무것도 지우지 않는다. 링크에 붙은 태그는 남는다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "삭제 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "링크를 고르지 않음·50개를 넘음",
		content = @Content(mediaType = "application/json", examples = {
			@ExampleObject(name = "40000 링크를 고르지 않음", value = """
				{"code":40000,"message":"입력값이 올바르지 않습니다.",\
				"content":{"fieldErrors":[{"field":"linkIds","reason":"링크를 1개 이상 선택해 주세요."}]}}"""),
			@ExampleObject(name = "40031 50개를 넘음",
				value = "{\"code\":40031,\"message\":\"한 번에 처리할 수 있는 링크는 최대 50개입니다.\",\"content\":null}")}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "내 휴지통에 없는 링크가 있음",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":40430,\"message\":\"링크를 찾을 수 없습니다.\",\"content\":null}")))
	@PostMapping("/delete")
	public ResponseEntity<ApiResponse<Void>> delete(@LoginMember AuthMember member,
		@Valid @RequestBody LinkIdsRequest request) {
		trashService.delete(member.memberId(), request.linkIds());
		return ResponseEntity.ok(ApiResponse.ok());
	}

	@Operation(summary = "휴지통 비우기 (TRASH-05)",
		description = "되돌릴 수 없다. 내 휴지통의 링크를 개수 제한 없이 모두 지운다. 비어 있어도 성공한다.")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "비우기 성공",
		content = @Content(mediaType = "application/json", examples = @ExampleObject(
			value = "{\"code\":200,\"message\":null,\"content\":null}")))
	@DeleteMapping
	public ResponseEntity<ApiResponse<Void>> empty(@LoginMember AuthMember member) {
		trashService.empty(member.memberId());
		return ResponseEntity.ok(ApiResponse.ok());
	}
}
