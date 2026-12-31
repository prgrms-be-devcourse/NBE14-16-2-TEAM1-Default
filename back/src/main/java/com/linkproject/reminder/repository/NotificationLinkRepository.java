package com.linkproject.reminder.repository;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.linkproject.reminder.entity.NotificationLink;

public interface NotificationLinkRepository extends JpaRepository<NotificationLink, NotificationLink.Id> {

	@Modifying
	@Query("delete from NotificationLink nl where nl.link.id in :linkIds")
	void deleteByLinkIds(@Param("linkIds") Collection<Long> linkIds);
}
