package com.linkproject.member.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.linkproject.global.support.RepositoryTest;
import com.linkproject.member.entity.Member;
import com.linkproject.member.entity.MemberStatus;
import com.linkproject.member.entity.Role;

@RepositoryTest
class MemberRepositoryTest {

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void 가입하면_USER_ACTIVE로_저장되고_생성일이_채워진다() {
		Member saved = memberRepository.saveAndFlush(Member.create("user@test.com", "{bcrypt}hash", "링크왕"));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getRole()).isEqualTo(Role.USER);
		assertThat(saved.getStatus()).isEqualTo(MemberStatus.ACTIVE);
		assertThat(saved.isEmailNotificationEnabled()).isTrue();
		assertThat(saved.getProfileImage()).isNull();
		assertThat(saved.getLastAccessAt()).isNull();
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getUpdatedAt()).isNotNull();
	}

	@Test
	void 이메일로_조회하고_중복을_확인한다() {
		memberRepository.save(Member.create("user@test.com", "{bcrypt}hash", "링크왕"));

		assertThat(memberRepository.findByEmail("user@test.com")).isPresent();
		assertThat(memberRepository.existsByEmail("user@test.com")).isTrue();
		assertThat(memberRepository.existsByEmail("other@test.com")).isFalse();
	}

	@Test
	void 같은_이메일은_저장할_수_없다() {
		memberRepository.saveAndFlush(Member.create("user@test.com", "{bcrypt}hash", "링크왕"));

		assertThatThrownBy(() -> memberRepository.saveAndFlush(Member.create("user@test.com", "{bcrypt}hash", "다른이")))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 소셜_회원은_비밀번호_없이_저장할_수_있다() {
		Member saved = memberRepository.saveAndFlush(Member.create("social@test.com", null, "링크왕"));

		assertThat(saved.getPassword()).isNull();
	}

	@Test
	void 역할과_상태는_ERD대로_VARCHAR_컬럼에_저장한다() {
		String sql = "select data_type from information_schema.columns where table_name = 'MEMBER' and column_name = ?";

		assertThat(jdbcTemplate.queryForObject(sql, String.class, "ROLE")).isEqualTo("CHARACTER VARYING");
		assertThat(jdbcTemplate.queryForObject(sql, String.class, "STATUS")).isEqualTo("CHARACTER VARYING");
	}
}
