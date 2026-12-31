package com.linkproject.link.preview;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.collection.entity.Collection;
import com.linkproject.collection.repository.CollectionRepository;
import com.linkproject.link.entity.Link;
import com.linkproject.link.entity.PreviewStatus;
import com.linkproject.link.repository.LinkRepository;
import com.linkproject.member.entity.Member;
import com.linkproject.member.repository.MemberRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class LinkPreviewTimeoutSchedulerTest {

	@Autowired
	private LinkPreviewTimeoutScheduler scheduler;

	@Autowired
	private LinkRepository linkRepository;

	@Autowired
	private CollectionRepository collectionRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private ScheduledTaskHolder scheduledTaskHolder;

	private Member me;
	private Collection collection;

	@BeforeEach
	void setUp() {
		me = memberRepository.save(Member.create("me@test.com", "{bcrypt}hash", "채운"));
		collection = collectionRepository.save(Collection.createDefault(me));
	}

	@Test
	void 십_분_넘게_PENDING인_링크만_FAILED로_바꾸고_수정일은_그대로_둔다() {
		LocalDateTime old = LocalDateTime.now().minusMinutes(11).withNano(0);
		Long stale = save(PreviewStatus.PENDING, old);
		Long recent = save(PreviewStatus.PENDING, LocalDateTime.now().minusMinutes(9));
		Long done = save(PreviewStatus.DONE, old);

		scheduler.failStalePreviews();
		entityManager.clear();

		assertThat(find(stale).getPreviewStatus()).isEqualTo(PreviewStatus.FAILED);
		assertThat(find(stale).getUpdatedAt()).isEqualTo(old);
		assertThat(find(recent).getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
		assertThat(find(done).getPreviewStatus()).isEqualTo(PreviewStatus.DONE);
	}

	@Test
	void 오래된_링크라도_방금_URL을_바꿨으면_그대로_둔다() {
		Long linkId = save(PreviewStatus.DONE, LocalDateTime.now().minusDays(1));
		find(linkId).changeUrl("https://kotlinlang.org");

		scheduler.failStalePreviews();
		entityManager.clear();

		assertThat(find(linkId).getPreviewStatus()).isEqualTo(PreviewStatus.PENDING);
	}

	@Test
	void 십_분마다_실행하도록_등록된다() {
		assertThat(scheduledTaskHolder.getScheduledTasks())
			.filteredOn(task -> task.toString().contains("LinkPreviewTimeoutScheduler"))
			.singleElement()
			.satisfies(task -> assertThat(((CronTask)task.getTask()).getExpression()).isEqualTo("0 */10 * * * *"));
	}

	private Long save(PreviewStatus status, LocalDateTime updatedAt) {
		Long linkId = linkRepository.saveAndFlush(Link.create(me, collection, "https://spring.io", null, null)).getId();
		entityManager.createQuery("update Link l set l.previewStatus = :status, l.updatedAt = :time where l.id = :id")
			.setParameter("status", status)
			.setParameter("time", updatedAt)
			.setParameter("id", linkId)
			.executeUpdate();
		entityManager.clear();
		return linkId;
	}

	private Link find(Long linkId) {
		return linkRepository.findById(linkId).orElseThrow();
	}
}
