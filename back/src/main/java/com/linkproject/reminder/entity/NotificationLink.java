package com.linkproject.reminder.entity;

import java.io.Serializable;

import org.springframework.data.domain.Persistable;

import com.linkproject.global.entity.BaseCreatedTimeEntity;
import com.linkproject.link.entity.Link;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "notification_link", indexes = @Index(name = "idx_notification_link_link", columnList = "link_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationLink extends BaseCreatedTimeEntity implements Persistable<NotificationLink.Id> {

	@EmbeddedId
	private Id id;

	@MapsId("notificationId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "notification_id", nullable = false,
		foreignKey = @ForeignKey(name = "fk_notification_link_notification"))
	private Notification notification;

	@MapsId("linkId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "link_id", nullable = false, foreignKey = @ForeignKey(name = "fk_notification_link_link"))
	private Link link;

	private NotificationLink(Notification notification, Link link) {
		this.id = new Id(notification.getId(), link.getId());
		this.notification = notification;
		this.link = link;
	}

	public static NotificationLink create(Notification notification, Link link) {
		return new NotificationLink(notification, link);
	}

	@Override
	public boolean isNew() {
		return getCreatedAt() == null;
	}

	@Embeddable
	public record Id(
		@Column(name = "notification_id") Long notificationId,
		@Column(name = "link_id") Long linkId
	) implements Serializable {
	}
}
