package com.linkproject.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import java.time.LocalDateTime;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.token.SignedTokenProvider;
import com.linkproject.global.token.SignedTokenPurpose;
import com.linkproject.member.dto.MemberUpdateRequest;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.entity.Role;
import com.linkproject.member.exception.MemberErrorCode;
import com.linkproject.member.repository.MemberRepository;

/**
 * 이슈 #11 완료 조건: 비밀번호는 해시로 저장되고 기본 서랍이 하나 생김, 중복 이메일 거부,
 * 기본 서랍 생성이 실패하면 회원도 저장되지 않음. 롤백을 실제 커밋으로 확인하려고 테스트마다 테이블을 비운다.
 */
@SpringBootTest
class MemberServiceTest {

	private static final String PASSWORD = "Password1!";

	@Autowired
	private MemberService memberService;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private SignedTokenProvider signedTokenProvider;

	@MockitoSpyBean
	private MemberRepository memberRepository;

	@MockitoSpyBean
	private CollectionService collectionService;

	@AfterEach
	void tearDown() {
		collectionRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	@Test
	void 가입하면_해시한_비밀번호로_USER_ACTIVE_회원이_저장된다() {
		Long memberId = memberService.signup("user@example.com", PASSWORD, "링크왕");

		Member member = memberRepository.findById(memberId).orElseThrow();
		assertThat(member.getEmail()).isEqualTo("user@example.com");
		assertThat(member.getNickname()).isEqualTo("링크왕");
		assertThat(member.getRole()).isEqualTo(Role.USER);
		assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
		assertThat(member.getPassword()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, member.getPassword())).isTrue();
	}

	@Test
	void 가입하면_기본_서랍_미분류가_하나_생긴다() {
		Long memberId = memberService.signup("user@example.com", PASSWORD, "링크왕");

		Collection defaultCollection = collectionService.getDefaultCollection(memberId);
		assertThat(defaultCollection.getName()).isEqualTo(Collection.DEFAULT_NAME);
		assertThat(defaultCollection.isDefault()).isTrue();
		assertThat(collectionRepository.count()).isEqualTo(1);
	}

	@Test
	void 이메일은_소문자로_저장한다() {
		Long memberId = memberService.signup("User@Example.COM", PASSWORD, "링크왕");

		assertThat(memberRepository.findById(memberId).orElseThrow().getEmail()).isEqualTo("user@example.com");
	}

	@Test
	void 이미_가입된_이메일이면_DUPLICATE_EMAIL이다() {
		memberService.signup("user@example.com", PASSWORD, "링크왕");

		assertDuplicateEmail(() -> memberService.signup("user@example.com", PASSWORD, "다른이"));
		assertThat(memberRepository.count()).isEqualTo(1);
	}

	@Test
	void 탈퇴_유예_중인_회원의_이메일로는_가입할_수_없다() {
		Long memberId = memberService.signup("user@example.com", PASSWORD, "링크왕");
		Member member = memberRepository.findById(memberId).orElseThrow();
		ReflectionTestUtils.setField(member, "withdrawnAt", LocalDateTime.now());
		memberRepository.save(member);

		assertDuplicateEmail(() -> memberService.signup("user@example.com", PASSWORD, "다른이"));
	}

	@Test
	void 대소문자만_다른_이메일도_중복이다() {
		memberService.signup("user@example.com", PASSWORD, "링크왕");

		assertDuplicateEmail(() -> memberService.signup("USER@example.com", PASSWORD, "다른이"));
	}

	@Test
	void 중복_확인을_통과해도_DB_중복_제약에_걸리면_DUPLICATE_EMAIL이다() {
		memberService.signup("user@example.com", PASSWORD, "링크왕");
		// 동시에 들어온 두 요청이 모두 중복 확인을 통과한 상황
		doReturn(false).when(memberRepository).existsByEmail(anyString());

		assertDuplicateEmail(() -> memberService.signup("user@example.com", PASSWORD, "다른이"));
		assertThat(memberRepository.count()).isEqualTo(1);
		assertThat(collectionRepository.count()).isEqualTo(1);
	}

	@Test
	void 기본_서랍_생성이_실패하면_회원도_저장되지_않는다() {
		doThrow(new IllegalStateException("서랍 생성 실패")).when(collectionService).createDefaultCollection(any());

		assertThatThrownBy(() -> memberService.signup("user@example.com", PASSWORD, "링크왕"))
			.isInstanceOf(IllegalStateException.class);
		assertThat(memberRepository.existsByEmail("user@example.com")).isFalse();
		assertThat(collectionRepository.count()).isZero();
	}

	@Test
	void 내_정보에서_끈_이메일_알림이_저장된다() {
		Long memberId = memberService.signup("user@example.com", PASSWORD, "링크왕");

		memberService.updateMe(memberId, new MemberUpdateRequest(null, false));

		assertThat(memberRepository.findById(memberId).orElseThrow().isEmailNotificationEnabled()).isFalse();
	}

	@Test
	void 수신_거부로_끈_이메일_알림이_저장된다() {
		Long memberId = memberService.signup("user@example.com", PASSWORD, "링크왕");

		memberService.unsubscribeEmail(signedTokenProvider.create(SignedTokenPurpose.UNSUBSCRIBE, memberId));

		assertThat(memberRepository.findById(memberId).orElseThrow().isEmailNotificationEnabled()).isFalse();
	}

	private void assertDuplicateEmail(ThrowingCallable signup) {
		assertThatThrownBy(signup)
			.isInstanceOf(BusinessException.class)
			.extracting(exception -> ((BusinessException)exception).getErrorCode())
			.isEqualTo(MemberErrorCode.DUPLICATE_EMAIL);
	}
}
