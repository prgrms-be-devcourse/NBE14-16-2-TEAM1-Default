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
import com.linkproject.member.repository.MemberRepository;

@Component
public class TestMembers {

	private static final String DEFAULT_NICKNAME = "테스트회원";
	private static final String DUMMY_PASSWORD = "{bcrypt}hash";
	private static final AtomicLong SEQUENCE = new AtomicLong();

	@Autowired
	private MemberRepository memberRepository;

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
		String email = "test-member-" + SEQUENCE.incrementAndGet() + "@test.com";
		Member member = memberRepository.save(Member.create(email, DUMMY_PASSWORD, nickname));
		collectionService.createDefaultCollection(member);
		return member;
	}

	public RequestPostProcessor loginAs(Member member) {
		String token = jwtTokenProvider.createAccessToken(member.getId(), member.getRole());
		return request -> {
			request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
			return request;
		};
	}
}
