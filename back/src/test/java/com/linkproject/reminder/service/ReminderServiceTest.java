package com.linkproject.reminder.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.linkproject.global.error.BusinessException;
import com.linkproject.global.support.TestMembers;
import com.linkproject.link.dto.LinkCreateRequest;
import com.linkproject.link.entity.Link;
import com.linkproject.link.exception.LinkErrorCode;
import com.linkproject.link.service.LinkService;
import com.linkproject.member.entity.Member;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
class ReminderServiceTest {

	private static final LocalDateTime LONG_AGO = LocalDateTime.of(2026, 1, 1, 9, 0);

	@Autowired
	private ReminderService reminderService;

	@Autowired
	private LinkService linkService;

	@Autowired
	private TestMembers testMembers;

	@Autowired
	private EntityManager entityManager;

	private Member me;
	private Long linkId;

	@BeforeEach
	void setUp() {
		me = testMembers.create();
		linkId = linkService.create(me.getId(),
			new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();
	}

	@Test
	void 상세를_조회해도_안_읽음이_유지된다() {
		linkService.getLink(me.getId(), linkId);

		assertThat(reload().isRead()).isFalse();
	}

	@Test
	void 읽음으로_바꾸면_읽은_시각을_남기고_수정일은_그대로_둔다() {
		givenNotifiedLink(null);

		reminderService.changeReadStatus(me.getId(), linkId, true);

		Link link = reload();
		assertThat(link.getReadAt()).isAfter(LONG_AGO);
		assertThat(link.getUpdatedAt()).isEqualTo(LONG_AGO);
	}

	@Test
	void 안_읽음으로_되돌리면_미열람_알림을_처음부터_다시_센다() {
		givenNotifiedLink(LONG_AGO);

		reminderService.changeReadStatus(me.getId(), linkId, false);

		Link link = reload();
		assertThat(link.isRead()).isFalse();
		assertThat(link.getUnreadSince()).isEqualTo(LocalDate.now());
		assertThat(link.getUnreadNotifyCount()).isZero();
		assertThat(link.getLastUnreadNotifiedDate()).isNull();
		assertThat(link.getUpdatedAt()).isEqualTo(LONG_AGO);
	}

	@Test
	void 이미_읽은_링크를_읽음으로_바꾸면_읽은_시각이_그대로다() {
		givenNotifiedLink(LONG_AGO);

		reminderService.changeReadStatus(me.getId(), linkId, true);

		assertThat(reload().getReadAt()).isEqualTo(LONG_AGO);
	}

	@Test
	void 이미_안_읽은_링크를_안_읽음으로_바꾸면_미열람_알림_기록이_그대로다() {
		givenNotifiedLink(null);

		reminderService.changeReadStatus(me.getId(), linkId, false);

		Link link = reload();
		assertThat(link.getUnreadSince()).isEqualTo(LONG_AGO.toLocalDate());
		assertThat(link.getUnreadNotifyCount()).isEqualTo(3);
		assertThat(link.getLastUnreadNotifiedDate()).isEqualTo(LONG_AGO.toLocalDate());
	}

	@Test
	void 남의_링크는_404이고_바뀌지_않는다() {
		Member other = testMembers.create();

		assertNotFound(() -> reminderService.changeReadStatus(other.getId(), linkId, true));

		assertThat(reload().isRead()).isFalse();
	}

	@Test
	void 휴지통에_있는_링크는_404다() {
		linkService.delete(me.getId(), linkId);

		assertNotFound(() -> reminderService.changeReadStatus(me.getId(), linkId, true));
	}

	@Test
	void 리마인드_날짜를_지정하고_바꾸고_해제해도_수정일은_그대로다() {
		LocalDate tomorrow = LocalDate.now().plusDays(1);
		givenNotifiedLink(null);

		reminderService.changeRemindDate(me.getId(), linkId, tomorrow);
		assertThat(reload().getRemindDate()).isEqualTo(tomorrow);

		reminderService.changeRemindDate(me.getId(), linkId, tomorrow.plusDays(1));
		assertThat(reload().getRemindDate()).isEqualTo(tomorrow.plusDays(1));

		reminderService.changeRemindDate(me.getId(), linkId, null);
		Link link = reload();
		assertThat(link.getRemindDate()).isNull();
		assertThat(link.getUpdatedAt()).isEqualTo(LONG_AGO);
	}

	@Test
	void 리마인드_날짜가_없는_링크를_해제해도_성공한다() {
		reminderService.changeRemindDate(me.getId(), linkId, null);

		assertThat(reload().getRemindDate()).isNull();
	}

	@Test
	void 남의_링크에_리마인드_날짜를_지정하면_404이고_바뀌지_않는다() {
		Member other = testMembers.create();

		assertNotFound(() -> reminderService.changeRemindDate(other.getId(), linkId, LocalDate.now().plusDays(1)));

		assertThat(reload().getRemindDate()).isNull();
	}

	@Test
	void 휴지통에_있는_링크에_리마인드_날짜를_지정하면_404다() {
		linkService.delete(me.getId(), linkId);

		assertNotFound(() -> reminderService.changeRemindDate(me.getId(), linkId, LocalDate.now().plusDays(1)));
	}

	private void givenNotifiedLink(LocalDateTime readAt) {
		entityManager.flush();
		entityManager.createQuery("""
				update Link l set l.readAt = :readAt, l.unreadSince = :date, l.unreadNotifyCount = 3,
				l.lastUnreadNotifiedDate = :date, l.updatedAt = :updatedAt where l.id = :id
				""")
			.setParameter("readAt", readAt)
			.setParameter("date", LONG_AGO.toLocalDate())
			.setParameter("updatedAt", LONG_AGO)
			.setParameter("id", linkId)
			.executeUpdate();
		entityManager.clear();
	}

	private Link reload() {
		entityManager.flush();
		entityManager.clear();
		return entityManager.find(Link.class, linkId);
	}

	private void assertNotFound(Runnable action) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(LinkErrorCode.LINK_NOT_FOUND));
	}
}
