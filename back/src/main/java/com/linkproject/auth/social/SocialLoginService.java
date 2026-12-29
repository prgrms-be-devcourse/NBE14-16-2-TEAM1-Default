package com.linkproject.auth.social;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.linkproject.auth.exception.AuthErrorCode;
import com.linkproject.auth.policy.MemberStatusPolicy;
import com.linkproject.auth.service.RefreshTokenService;
import com.linkproject.global.error.BusinessException;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.SocialProvider;
import com.linkproject.member.exception.MemberErrorCode;
import com.linkproject.member.service.MemberService;

import lombok.RequiredArgsConstructor;

/** 소셜 로그인 (AUTH-05). */
@Service
@RequiredArgsConstructor
public class SocialLoginService {

	private final SocialLoginClient socialLoginClient;
	private final MemberService memberService;
	private final RefreshTokenService refreshTokenService;
	private final TransactionTemplate transactionTemplate;

	/**
	 * 소셜 서비스에서 받은 인가 코드로 로그인하고 Refresh Token을 돌려준다. 처음이면 먼저 가입시킨다.
	 *
	 * <p>소셜 서비스의 응답을 기다리는 동안 DB 연결을 잡고 있지 않게, 사용자 정보를 받은 뒤에 트랜잭션을 시작한다.
	 */
	public String login(SocialProvider provider, String code) {
		SocialUser user = socialLoginClient.getUser(provider, code);
		try {
			return transactionTemplate.execute(status -> loginOrSignup(user));
		} catch (BusinessException exception) {
			// 처음 가입하는 요청이 동시에 두 번 오면 하나는 이메일 중복에 걸린다. 방금 만들어진 같은 소셜 계정이면 로그인시킨다
			if (exception.getErrorCode() == MemberErrorCode.DUPLICATE_EMAIL
				&& memberService.findSocialMember(provider, user.id()).isPresent()) {
				return transactionTemplate.execute(status -> loginOrSignup(user));
			}
			throw exception;
		}
	}

	private String loginOrSignup(SocialUser user) {
		Member member = memberService.findSocialMember(user.provider(), user.id()).orElseGet(() -> signup(user));
		LocalDateTime now = LocalDateTime.now();
		if (member.isWithdrawalGraceOver(now)) {
			throw new BusinessException(MemberErrorCode.RESTORE_NOT_AVAILABLE);
		}
		MemberStatusPolicy.checkUsable(member);

		member.recordLogin(now);
		return refreshTokenService.issue(member);
	}

	private Member signup(SocialUser user) {
		// 저장할 수 없을 만큼 긴 이메일도 받지 못한 것으로 본다
		if (user.email() == null || user.email().strip().length() > Member.EMAIL_MAX_LENGTH) {
			throw new BusinessException(AuthErrorCode.SOCIAL_EMAIL_REQUIRED);
		}
		return memberService.signupSocial(user.provider(), user.id(), user.email(),
			SocialNickname.from(user.nickname()));
	}
}
