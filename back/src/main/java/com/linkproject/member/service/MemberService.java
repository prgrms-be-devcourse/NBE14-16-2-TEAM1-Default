package com.linkproject.member.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.policy.MemberStatusPolicy;
import com.linkproject.auth.service.RefreshTokenService;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.global.error.CommonErrorCode;
import com.linkproject.global.error.FieldErrorsContent;
import com.linkproject.member.dto.MemberResponse;
import com.linkproject.member.dto.MemberUpdateRequest;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.Role;
import com.linkproject.member.entity.SocialAccount;
import com.linkproject.member.entity.SocialProvider;
import com.linkproject.member.exception.MemberErrorCode;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.repository.SocialAccountRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

/**
 * 회원 서비스. 권한 검사는 여기서 하고, 회원 정보를 바꾸는 메서드는 요청한 회원 ID를 받는다 (기능 명세 1장 설계 원칙).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

	private final MemberRepository memberRepository;
	private final SocialAccountRepository socialAccountRepository;
	private final PasswordEncoder passwordEncoder;
	private final CollectionService collectionService;
	private final RefreshTokenService refreshTokenService;
	private final EntityManager entityManager;

	/**
	 * 회원가입 (AUTH-01). 회원을 저장하고 같은 트랜잭션에서 기본 서랍 "미분류"를 만든 뒤 회원 ID를 돌려준다.
	 *
	 * <ul>
	 *   <li>이메일은 앞뒤 공백을 지우고 소문자로 저장·비교한다. 대소문자만 다른 이메일로 계정이 둘 생기지 않게 한다</li>
	 *   <li>비밀번호는 BCrypt로 해시해서 저장한다</li>
	 *   <li>기본 서랍 생성까지 실패하면 회원 저장도 함께 롤백된다</li>
	 *   <li>탈퇴한 회원의 이메일은 30일 뒤 데이터가 삭제된 다음에 다시 가입할 수 있다 (#117)</li>
	 * </ul>
	 */
	@Transactional
	public Long signup(String email, String rawPassword, String nickname) {
		String normalizedEmail = getAvailableEmail(email);
		return register(Member.create(normalizedEmail, passwordEncoder.encode(rawPassword), nickname));
	}

	/** 관리자 계정을 만든다 (ADM-01). 이메일 정리, 비밀번호 해시, 기본 서랍은 회원가입과 같다. */
	@Transactional
	public Long createAdmin(String email, String rawPassword, String nickname) {
		String normalizedEmail = getAvailableEmail(email);
		return register(Member.createAdmin(normalizedEmail, passwordEncoder.encode(rawPassword), nickname));
	}

	public boolean existsAdmin() {
		return memberRepository.existsByRole(Role.ADMIN);
	}

	private String getAvailableEmail(String email) {
		String normalizedEmail = normalizeEmail(email);
		if (memberRepository.existsByEmail(normalizedEmail)) {
			throw new BusinessException(MemberErrorCode.DUPLICATE_EMAIL);
		}
		return normalizedEmail;
	}

	/**
	 * 소셜 회원 가입 (AUTH-05). 비밀번호가 없는 회원과 소셜 계정, 기본 서랍을 함께 만든다.
	 * 같은 이메일의 회원이 이미 있으면 계정을 합치지 않고 가입을 막는다.
	 */
	@Transactional
	public Member signupSocial(SocialProvider provider, String providerUserId, String email, String nickname) {
		Member member = Member.create(getAvailableEmail(email), null, nickname);
		register(member);
		socialAccountRepository.save(SocialAccount.create(member, provider, providerUserId));
		return member;
	}

	/** 소셜 서비스의 회원 번호로 회원을 찾는다. 소셜 이메일은 바뀔 수 있어 쓰지 않는다. */
	public Optional<Member> findSocialMember(SocialProvider provider, String providerUserId) {
		return socialAccountRepository.findMember(provider, providerUserId);
	}

	private Long register(Member member) {
		Member saved = saveMember(member);
		collectionService.createDefaultCollection(saved);
		return saved.getId();
	}

	/**
	 * 중복 확인과 저장 사이에 같은 이메일로 먼저 가입한 요청이 있으면 DB의 UNIQUE(email)에 걸린다.
	 * 바로 flush해서 그 경우도 DUPLICATE_EMAIL로 돌려준다 (회원 테이블에서 걸릴 수 있는 제약은 email 중복뿐이다).
	 */
	private Member saveMember(Member member) {
		try {
			return memberRepository.saveAndFlush(member);
		} catch (DataIntegrityViolationException exception) {
			throw new BusinessException(MemberErrorCode.DUPLICATE_EMAIL);
		}
	}

	/** 내 정보 조회 (USER-01). */
	public MemberResponse getMe(Long memberId) {
		return toResponse(getMember(memberId));
	}

	/** 내 정보 수정 (USER-02). 보낸 값만 바꾼다. 닉네임은 중복을 허용하고 비밀번호를 묻지 않는다. */
	@Transactional
	public MemberResponse updateMe(Long memberId, MemberUpdateRequest request) {
		Member member = getMember(memberId);
		if (request.nickname() != null) {
			member.changeNickname(request.nickname());
		}
		return toResponse(member);
	}

	/**
	 * 비밀번호 변경 (USER-03). 바꾸면 그 회원의 Refresh Token을 모두 지워 모든 기기에서 다시 로그인하게 한다.
	 * 이미 발급한 Access Token은 만료될 때까지(최대 30분) 쓸 수 있다.
	 */
	@Transactional
	public void changePassword(Long memberId, String currentPassword, String newPassword) {
		Member member = getMemberForUpdate(memberId);
		if (isSocial(member)) {
			throw new BusinessException(MemberErrorCode.SOCIAL_MEMBER_NOT_ALLOWED);
		}
		checkPassword(member, currentPassword);
		if (currentPassword.equals(newPassword)) {
			throw new BusinessException(MemberErrorCode.SAME_PASSWORD);
		}
		member.changePassword(passwordEncoder.encode(newPassword));
		refreshTokenService.deleteAll(memberId);
	}

	/**
	 * 회원 탈퇴 (USER-04). 바로 지우지 않고 탈퇴를 요청한 시각만 기록하며, Refresh Token을 모두 지운다.
	 * 상태(정상·정지)와 서랍·링크 같은 나머지 데이터는 유예 기간 동안 그대로 둔다.
	 *
	 * <p>필터를 통과한 뒤 다른 요청이 먼저 탈퇴시켰을 수 있으므로, 회원 행을 잠그고 상태를 다시 확인한다.
	 * 탈퇴 시각이 바뀌면 유예 기간이 늘어난다.
	 */
	@Transactional
	public void withdraw(Long memberId, String password) {
		Member member = getMemberForUpdate(memberId);
		MemberStatusPolicy.checkUsable(member);
		if (member.getRole() == Role.ADMIN) {
			throw new BusinessException(MemberErrorCode.WITHDRAWAL_NOT_ALLOWED);
		}
		if (!isSocial(member)) {
			checkPassword(member, password);
		}
		member.withdraw(LocalDateTime.now());
		refreshTokenService.deleteAll(memberId);
	}

	/**
	 * 탈퇴 복구 (USER-07). 탈퇴를 취소하고, 탈퇴와 동시에 로그인해 남은 Refresh Token이 있으면 지운다.
	 * 본인 확인은 부르는 쪽에서 먼저 한다.
	 *
	 * <p>조회한 뒤에 다른 요청이 먼저 복구했을 수 있으므로, 회원 행을 잠그고 값을 다시 읽어 확인한다.
	 *
	 * <p>부르는 쪽의 트랜잭션이 에러로 응답하면서도 커밋할 수 있게 BusinessException에는 롤백하지 않는다.
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public void restore(Member member) {
		entityManager.refresh(member, LockModeType.PESSIMISTIC_WRITE);
		if (!member.isWithdrawn() || member.isWithdrawalGraceOver(LocalDateTime.now())) {
			throw new BusinessException(MemberErrorCode.RESTORE_NOT_AVAILABLE);
		}
		member.restore();
		refreshTokenService.deleteAll(member.getId());
	}

	private void checkPassword(Member member, String password) {
		if (password == null || password.isBlank()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, new FieldErrorsContent(
				List.of(new FieldErrorsContent.FieldErrorItem("password", "비밀번호를 입력해 주세요."))));
		}
		if (!passwordEncoder.matches(password, member.getPassword())) {
			throw new BusinessException(MemberErrorCode.WRONG_PASSWORD);
		}
	}

	private MemberResponse toResponse(Member member) {
		return MemberResponse.from(member, isSocial(member));
	}

	/** 소셜 로그인 회원인지. 비밀번호가 없는지가 아니라 소셜 계정이 있는지로 확인한다. */
	private boolean isSocial(Member member) {
		return socialAccountRepository.existsByMemberId(member.getId());
	}

	private Member getMemberForUpdate(Long memberId) {
		return memberRepository.findByIdForUpdate(memberId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_TOKEN));
	}

	/** 인증을 통과한 직후 회원이 삭제됐으면 필터와 같은 INVALID_TOKEN으로 응답한다. */
	private Member getMember(Long memberId) {
		return memberRepository.findById(memberId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_TOKEN));
	}

	/** 토큰의 회원 ID로 회원을 찾는다. JWT 필터가 요청마다 상태를 확인할 때 쓴다. */
	public Optional<Member> findById(Long memberId) {
		return memberRepository.findById(memberId);
	}

	/** 로그인할 회원. 가입할 때와 같은 방식으로 이메일을 정리해서 찾는다. */
	public Optional<Member> findByEmail(String email) {
		return memberRepository.findByEmail(normalizeEmail(email));
	}

	static String normalizeEmail(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}
}
