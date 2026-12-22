package com.linkproject.auth.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.auth.entity.RefreshToken;
import com.linkproject.auth.repository.RefreshTokenRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

@SpringBootTest
@Transactional
class RefreshTokenCleanupSchedulerTest {

	@Autowired
	private RefreshTokenCleanupScheduler scheduler;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private ScheduledTaskHolder scheduledTaskHolder;

	@Test
	void 만료된_토큰만_지운다() {
		Member member = memberRepository.save(Member.create("user@example.com", "{bcrypt}hash", "링크왕"));
		LocalDateTime now = LocalDateTime.now();
		refreshTokenRepository.save(RefreshToken.issue(member, "expired", now.minusDays(7).minusMinutes(1)));
		refreshTokenRepository.save(RefreshToken.issue(member, "almost-expired", now.minusDays(7).plusMinutes(1)));

		scheduler.deleteExpired();

		assertThat(refreshTokenRepository.findAll()).extracting(RefreshToken::getTokenHash)
			.containsExactly("almost-expired");
	}

	@Test
	void 매일_4시에_실행하도록_등록된다() {
		assertThat(scheduledTaskHolder.getScheduledTasks())
			.filteredOn(task -> task.toString().contains("RefreshTokenCleanupScheduler"))
			.singleElement()
			.satisfies(task -> assertThat(((CronTask)task.getTask()).getExpression()).isEqualTo("0 0 4 * * *"));
	}
}
