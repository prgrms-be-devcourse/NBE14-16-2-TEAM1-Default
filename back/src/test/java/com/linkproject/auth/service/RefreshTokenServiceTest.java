package com.linkproject.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

/** 롤백과 동시 요청까지 확인하려고 테스트에 @Transactional을 붙이지 않는다. */
@SpringBootTest
class RefreshTokenServiceTest {

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private MemberRepository memberRepository;

	private Member member;

	@BeforeEach
	void setUp() {
		member = memberRepository.save(Member.create("user@example.com", "{bcrypt}hash", "링크왕"));
	}

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAllInBatch();
		memberRepository.deleteAllInBatch();
	}

	private RefreshToken find(String token) {
		return refreshTokenRepository.findByTokenHash(RefreshTokenService.hash(token)).orElseThrow();
	}

	@Test
	void 발급하면_원문이_아닌_해시와_7일_뒤_만료_시각을_저장한다() {
		LocalDateTime before = LocalDateTime.now().minusSeconds(1);

		String token = refreshTokenService.issue(member);

		RefreshToken saved = find(token);
		assertThat(saved.getTokenHash()).hasSize(64).isNotEqualTo(token);
		assertThat(saved.getMember().getId()).isEqualTo(member.getId());
		assertThat(saved.getExpiresAt()).isBetween(before.plusDays(7), LocalDateTime.now().plusDays(7).plusSeconds(1));
		assertThat(saved.getRevokedAt()).isNull();
		assertThat(saved.getCreatedAt()).isNotNull();
	}

	@Test
	void 발급할_때마다_토큰이_다르고_이전_토큰은_그대로_남는다() {
		String phone = refreshTokenService.issue(member);
		String laptop = refreshTokenService.issue(member);

		assertThat(phone).isNotEqualTo(laptop);
		assertThat(find(phone).getRevokedAt()).isNull();
		assertThat(find(laptop).getRevokedAt()).isNull();
	}
}
