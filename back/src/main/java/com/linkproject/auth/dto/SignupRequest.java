package com.linkproject.auth.dto;

import com.linkproject.member.entity.Member;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청 (AUTH-01, POST /api/auth/signup). 규칙은 기능 명세 5장·D-10을 따른다.
 *
 * <p>비밀번호·닉네임은 정규식이 빈 문자열도 거부하므로 {@code @NotBlank} 대신 {@code @NotNull}을 써서
 * 같은 필드의 오류가 fieldErrors에 두 번 나오지 않게 한다.
 *
 * <p>이메일은 앞뒤 공백을 지운 다음 검사한다 (API 명세 1-7).
 */
public record SignupRequest(
	@Schema(description = "이메일 (최대 100자)", example = "user@example.com")
	@NotBlank(message = "이메일을 입력해 주세요.")
	@Email(message = "이메일 형식이 올바르지 않습니다.")
	@Size(max = Member.EMAIL_MAX_LENGTH, message = "이메일은 최대 100자입니다.")
	String email,

	@Schema(description = "비밀번호 (8~20자, 영문·숫자·특수문자 각 1개 이상)", example = "Password1!")
	@NotNull(message = "비밀번호를 입력해 주세요.")
	@Pattern(regexp = PASSWORD_PATTERN,
		message = "비밀번호는 8~20자이며 영문·숫자·특수문자를 각각 1개 이상 포함해야 합니다.")
	String password,

	@Schema(description = "닉네임 (2~10자, 한글·영문·숫자)", example = "링크왕")
	@NotNull(message = "닉네임을 입력해 주세요.")
	@Pattern(regexp = NICKNAME_PATTERN, message = "닉네임은 2~10자의 한글·영문·숫자만 사용할 수 있습니다.")
	String nickname
) {

	/**
	 * 영문·숫자·특수문자 각 1개 이상, 8~20자. 특수문자는 공백을 뺀 ASCII 32자(!-/ :-@ [-` {-~)만 허용한다 (D-10).
	 */
	public static final String PASSWORD_PATTERN =
		"^(?=.*[A-Za-z])(?=.*\\d)(?=.*[!-/:-@\\[-`{-~])[A-Za-z\\d!-/:-@\\[-`{-~]{8,20}$";

	/** 2~10자, 한글(완성형)·영문·숫자만. 닉네임은 중복을 허용한다. */
	public static final String NICKNAME_PATTERN = "^[가-힣A-Za-z0-9]{2,10}$";

	public SignupRequest {
		email = email == null ? null : email.strip();
	}
}
