package com.linkproject.global.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

/**
 * Controller 파라미터로 로그인한 회원({@link AuthMember})을 받는다. Swagger 문서에는 나오지 않는다.
 *
 * <pre>{@code
 * @PostMapping("/api/links")
 * public ResponseEntity<ApiResponse<LinkDetail>> create(@LoginMember AuthMember member,
 *         @Valid @RequestBody LinkCreateRequest request) {
 *     LinkDetail detail = linkService.create(member.memberId(), request);
 *     ...
 * }
 * }</pre>
 *
 * <p>로그인이 필요한 API는 토큰이 없으면 Controller에 오기 전에 401로 막히므로 null을 확인하지 않아도 된다.
 * 공개 API에서 쓰면 로그인하지 않은 요청일 때 null이 들어온다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@AuthenticationPrincipal
public @interface LoginMember {
}
