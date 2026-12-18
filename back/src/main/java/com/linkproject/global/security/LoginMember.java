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
 * <p>인증되지 않은 요청이면 null이 들어온다. JWT 필터(#12)가 들어오면 🔐 API는 필터에서 먼저 401로 막힌다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@AuthenticationPrincipal
public @interface LoginMember {
}
