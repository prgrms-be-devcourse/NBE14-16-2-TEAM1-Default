package com.linkproject.reminder.entity;

import java.time.LocalDate;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.global.entity.BaseTimeEntity;
import com.linkproject.member.entity.Member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
	name = "notification",
	uniqueConstraints = @UniqueConstraint(
		name = "uk_notification_member_type_date",
		columnNames = {"member_id", "type", "notification_date"}
	)
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_notification_member"))
	private Member member;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "type", nullable = false, length = 20)
	private NotificationType type;

	@Column(name = "notification_date", nullable = false)
	private LocalDate notificationDate;

	@Column(name = "checked", nullable = false)
	private boolean checked;

	private Notification(Member member, NotificationType type, LocalDate notificationDate) {
		this.member = member;
		this.type = type;
		this.notificationDate = notificationDate;
	}

	public static Notification create(Member member, NotificationType type, LocalDate notificationDate) {
		return new Notification(member, type, notificationDate);
	}
}
