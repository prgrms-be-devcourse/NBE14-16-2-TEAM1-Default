package com.linkproject.admin.service;

import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.linkproject.auth.dto.SignupRequest;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.service.MemberService;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;

/**
 * 서버를 켤 때 관리자 계정이 없으면 하나 만든다 (ADM-01). 로그인은 일반 로그인을 쓴다.
 *
 * <p>이메일과 비밀번호는 환경변수 {@code ADMIN_EMAIL}, {@code ADMIN_PASSWORD}로 받고 저장소에 올리지 않는다.
 *
 * <ul>
 *   <li>둘 다 없으면 만들지 않고 넘어간다. 로컬에서는 설정하지 않아도 된다</li>
 *   <li>하나만 있거나 가입 규칙에 맞지 않으면 서버를 종료한다</li>
 *   <li>그 이메일로 가입한 일반 회원이 있어도 서버를 종료한다. 관리자로 바꾸면 먼저 가입한 다른 사람이 권한을 얻을 수 있다</li>
 * </ul>
 */
@Slf4j
@Component
public class AdminAccountInitializer implements ApplicationRunner {

	private static final String NICKNAME = "관리자";

	private final MemberService memberService;
	private final Validator validator;
	private final String email;
	private final String password;

	public AdminAccountInitializer(MemberService memberService, Validator validator,
		@Value("${admin.email:}") String email, @Value("${admin.password:}") String password) {
		this.memberService = memberService;
		this.validator = validator;
		this.email = email.strip();
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (memberService.existsAdmin()) {
			return;
		}
		if (email.isBlank() && password.isBlank()) {
			log.info("ADMIN_EMAIL과 ADMIN_PASSWORD가 없어 관리자 계정을 만들지 않았습니다.");
			return;
		}

		validate();
		log.info("관리자 계정을 만들었습니다. (memberId={})", createAdmin());
	}

	private Long createAdmin() {
		try {
			return memberService.createAdmin(email, password, NICKNAME);
		} catch (BusinessException exception) {
			throw new IllegalStateException(
				"관리자 계정을 만들지 못했습니다. ADMIN_EMAIL을 확인해 주세요. " + exception.getMessage(), exception);
		}
	}

	/** 예외 메시지에는 규칙만 적고 입력한 값은 남기지 않는다. */
	private void validate() {
		String reasons = validator.validate(new AdminAccount(email, password)).stream()
			.map(ConstraintViolation::getMessage)
			.sorted()
			.collect(Collectors.joining(" "));
		if (!reasons.isEmpty()) {
			throw new IllegalStateException("관리자 계정 설정이 올바르지 않습니다. " + reasons);
		}
	}

	/** 규칙은 회원가입({@link SignupRequest})과 같다. */
	private record AdminAccount(
		@NotBlank(message = "ADMIN_EMAIL을 넣어 주세요.")
		@Email(message = "ADMIN_EMAIL의 이메일 형식이 올바르지 않습니다.")
		@Size(max = Member.EMAIL_MAX_LENGTH, message = "ADMIN_EMAIL은 최대 100자입니다.")
		String email,

		@Pattern(regexp = SignupRequest.PASSWORD_PATTERN,
			message = "ADMIN_PASSWORD는 8~20자이며 영문·숫자·특수문자를 각각 1개 이상 포함해야 합니다.")
		String password
	) {
	}
}
