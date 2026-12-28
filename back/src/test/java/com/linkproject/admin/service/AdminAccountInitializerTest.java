package com.linkproject.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.service.AuthService;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.service.MemberService;

import jakarta.validation.Validator;

@SpringBootTest(properties = {"admin.email=", "admin.password="})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AdminAccountInitializerTest {

	private static final String EMAIL = "admin@example.com";
	private static final String PASSWORD = "AdminPass1!";

	@Autowired
	private MemberService memberService;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private AuthService authService;

	@Autowired
	private Validator validator;

	private void start(String email, String password) {
		new AdminAccountInitializer(memberService, validator, email, password).run(null);
	}

	@Test
	void 관리자와_기본_서랍을_만들고_일반_로그인을_할_수_있다(CapturedOutput output) {
		start(" Admin@Example.com ", PASSWORD);

		Member admin = memberRepository.findByEmail(EMAIL).orElseThrow();
		assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
		assertThat(admin.getNickname()).isEqualTo("관리자");
		assertThat(admin.getPassword()).isNotEqualTo(PASSWORD);
		assertThat(collectionService.getDefaultCollection(admin.getId())).isNotNull();
		assertThat(authService.login(EMAIL, PASSWORD).accessToken()).isNotBlank();
		assertThat(output).doesNotContain(PASSWORD);
	}

	@Test
	void 관리자가_이미_있으면_설정이_달라져도_아무것도_하지_않는다() {
		start(EMAIL, PASSWORD);

		start(EMAIL, PASSWORD);
		start("other@example.com", PASSWORD);
		start("other@example.com", "short");

		assertThat(memberRepository.findAll()).extracting(Member::getEmail).containsExactly(EMAIL);
	}

	@Test
	void 환경변수가_둘_다_없으면_만들지_않고_넘어간다() {
		start("", "");

		assertThat(memberRepository.count()).isZero();
	}

	@ParameterizedTest
	@CsvSource({
		"admin@example.com, ''",
		"'', AdminPass1!",
		"not-an-email, AdminPass1!",
		"admin@example.com, weak-secret"
	})
	void 하나만_있거나_규칙에_맞지_않으면_서버를_띄우지_않고_값을_남기지_않는다(String email, String password) {
		assertThatThrownBy(() -> start(email, password))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("ADMIN_")
			.hasMessageNotContaining("weak-secret")
			.hasMessageNotContaining("AdminPass1!");
		assertThat(memberRepository.count()).isZero();
	}

	@Test
	void 그_이메일로_가입한_회원이_있으면_관리자로_바꾸지_않고_서버를_종료한다() {
		Long memberId = memberService.signup(EMAIL, "UserPass1!", "링크왕");

		assertThatThrownBy(() -> start(EMAIL, PASSWORD))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("ADMIN_EMAIL을 확인해 주세요");
		assertThat(memberRepository.findById(memberId).orElseThrow().getRole()).isEqualTo(Role.USER);
		assertThat(memberService.existsAdmin()).isFalse();
	}
}
