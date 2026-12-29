package com.linkproject.member.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.support.TestMembers;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.SocialAccount;
import com.linkproject.member.entity.SocialProvider;

@SpringBootTest
@Transactional
class SocialAccountRepositoryTest {

	@Autowired
	private SocialAccountRepository socialAccountRepository;

	@Autowired
	private TestMembers testMembers;

	@Test
	void 소셜_서비스와_회원_번호가_모두_같아야_같은_회원이다() {
		Member member = testMembers.createSocial(SocialProvider.KAKAO, "1234");

		assertThat(socialAccountRepository.findMember(SocialProvider.KAKAO, "1234")).contains(member);
		assertThat(socialAccountRepository.findMember(SocialProvider.GOOGLE, "1234")).isEmpty();
		assertThat(socialAccountRepository.findMember(SocialProvider.KAKAO, "9999")).isEmpty();
		assertThat(socialAccountRepository.existsByMemberId(member.getId())).isTrue();
	}

	@Test
	void 같은_소셜_계정은_한_번만_저장된다() {
		testMembers.createSocial(SocialProvider.KAKAO, "1234");
		Member other = testMembers.create();

		assertThatThrownBy(() -> socialAccountRepository.saveAndFlush(
			SocialAccount.create(other, SocialProvider.KAKAO, "1234")))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 한_회원의_소셜_계정은_하나다() {
		Member member = testMembers.createSocial(SocialProvider.KAKAO, "1234");

		assertThatThrownBy(() -> socialAccountRepository.saveAndFlush(
			SocialAccount.create(member, SocialProvider.GOOGLE, "5678")))
			.isInstanceOf(DataIntegrityViolationException.class);
	}
}
