package com.linkproject.reminder.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.reminder.entity.Notification;
import com.linkproject.reminder.entity.NotificationType;

import jakarta.persistence.LockModeType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
		select n from Notification n
		where exists (select 1 from NotificationLink nl where nl.notification = n and nl.link.id in :linkIds)
		order by n.id
		""")
	List<Notification> findAllByLinkIdsForUpdate(@Param("linkIds") Collection<Long> linkIds);

	@Modifying
	@Query("""
		delete from Notification n
		where n.id in :ids
			and n.type in :types
			and not exists (select 1 from NotificationLink nl where nl.notification.id = n.id)
		""")
	void deleteEmpty(@Param("ids") Collection<Long> ids, @Param("types") Collection<NotificationType> types);
}
