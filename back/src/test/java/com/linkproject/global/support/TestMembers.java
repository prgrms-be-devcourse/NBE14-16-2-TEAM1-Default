package com.linkproject.global.support;

import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.jwt.JwtTokenProvider;
import com.linkproject.collection.service.CollectionService;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.SocialAccount;
import com.linkproject.member.entity.SocialProvider;
import com.linkproject.member.repository.MemberRepository;
import com.linkproject.member.repository.SocialAccountRepository;

@Component
public class TestMembers {

	private static final String DEFAULT_NICKNAME = "테스트회원";
	private static final String DUMMY_PASSWORD = "{bcrypt}hash";
	private static final AtomicLong SEQUENCE = new AtomicLong();

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private SocialAccountRepository socialAccountRepository;

	@Autowired
	private CollectionService collectionService;

	@Autowired
	private JwtTokenProvider jwtTokenProvider;

	@Transactional
	public Member create() {
		return create(DEFAULT_NICKNAME);
	}

	@Transactional
	public Member create(String nickname) {
		return save(Member.create(nextEmail(), DUMMY_PASSWORD, nickname));
	}

	@Transactional
	public Member createAdmin() {
		return save(Member.createAdmin(nextEmail(), DUMMY_PASSWORD, "관리자"));
	}

	/** 소셜 로그인 회원. 비밀번호가 없다. */
	@Transactional
	public Member createSocial(SocialProvider provider, String providerUserId) {
		Member member = save(Member.create(nextEmail(), null, DEFAULT_NICKNAME));
		socialAccountRepository.save(SocialAccount.create(member, provider, providerUserId));
		return member;
	}

	private Member save(Member member) {
		Member saved = memberRepository.save(member);
		collectionService.createDefaultCollection(saved);
		return saved;
	}

	private static String nextEmail() {
		return "test-member-" + SEQUENCE.incrementAndGet() + "@test.com";
	}

	public RequestPostProcessor loginAs(Member member) {
		String token = jwtTokenProvider.createAccessToken(member.getId(), member.getRole());
		return request -> {
			request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
			return request;
		};
	}
}
