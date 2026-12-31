package com.linkproject.member.entity;

import java.time.Duration;
import java.time.LocalDateTime;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원. 컬럼과 제약은 ERD member를 따른다.
 *
 * <p>객체는 {@link #create}와 {@link #createAdmin}으로만 만든다. 역할과 상태(ACTIVE) 기본값을 한곳에서 정한다.
 *
 * <p>수정할 때는 바뀐 컬럼만 UPDATE한다 ({@code @DynamicUpdate}). 토큰을 재발급하며 마지막 접속 시각을 저장할 때,
 * 동시에 바뀐 상태(정지)·비밀번호·닉네임을 이전 값으로 덮어쓰지 않는다.
 */
@Entity
@DynamicUpdate
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseTimeEntity {

	public static final int EMAIL_MAX_LENGTH = 100;
	public static final int NICKNAME_MAX_LENGTH = 10;
	/** 탈퇴한 뒤 계정을 되살릴 수 있는 기간. */
	public static final Duration WITHDRAWAL_GRACE_PERIOD = Duration.ofDays(30);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = EMAIL_MAX_LENGTH)
	private String email;

	/** BCrypt 해시. 원문 비밀번호는 저장하지 않는다. 소셜 로그인 회원은 비밀번호가 없어 null이다. */
	@Column
	private String password;

	@Column(nullable = false, length = NICKNAME_MAX_LENGTH)
	private String nickname;

	/** 프로필 이미지. null이면 기본 이미지를 보여 준다. */
	@Column(name = "profile_image")
	private String profileImage;

	// Hibernate 7은 enum을 DB enum 타입으로 만든다. ERD대로 VARCHAR로 저장해 값을 추가해도 테이블을 바꾸지 않게 한다
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 10)
	private Role role;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(nullable = false, length = 10)
	private MemberStatus status;

	/** 이메일 알림 수신 여부. 가입하면 켜져 있다. */
	@Column(name = "email_notification_enabled", nullable = false)
	private boolean emailNotificationEnabled;

	@Column(name = "last_login_at")
	private LocalDateTime lastLoginAt;

	/** 마지막 접속 시각. 로그인뿐 아니라 토큰 재발급으로 이어서 쓴 것도 접속으로 본다. */
	@Column(name = "last_access_at")
	private LocalDateTime lastAccessAt;

	/** 탈퇴를 요청한 시각. null이면 탈퇴하지 않은 회원이다. 탈퇴해도 status는 바꾸지 않는다. */
	@Column(name = "withdrawn_at")
	private LocalDateTime withdrawnAt;

	private Member(String email, String encodedPassword, String nickname, Role role) {
		this.email = email;
		this.password = encodedPassword;
		this.nickname = nickname;
		this.role = role;
		this.status = MemberStatus.ACTIVE;
		this.emailNotificationEnabled = true;
	}

	/** 일반 회원 가입. 비밀번호는 반드시 PasswordEncoder로 해시한 값을 넘긴다. */
	public static Member create(String email, String encodedPassword, String nickname) {
		return new Member(email, encodedPassword, nickname, Role.USER);
	}

	/** 관리자 계정. 서버를 켤 때 한 번만 만든다. 비밀번호는 {@link #create}와 같이 해시한 값을 넘긴다. */
	public static Member createAdmin(String email, String encodedPassword, String nickname) {
		return new Member(email, encodedPassword, nickname, Role.ADMIN);
	}

	public void changeNickname(String nickname) {
		this.nickname = nickname;
	}

	public void changeEmailNotificationEnabled(boolean enabled) {
		this.emailNotificationEnabled = enabled;
	}

	/** 비밀번호는 {@link #create}와 같이 해시한 값을 넘긴다. */
	public void changePassword(String encodedPassword) {
		this.password = encodedPassword;
	}

	/** 탈퇴를 요청한 시각을 기록한다. 이때부터 {@link #WITHDRAWAL_GRACE_PERIOD} 동안 되살릴 수 있다. */
	public void withdraw(LocalDateTime now) {
		this.withdrawnAt = now;
	}

	/** 로그인하면 호출한다. 로그인도 접속이므로 마지막 접속 시각도 함께 바꾼다. */
	public void recordLogin(LocalDateTime now) {
		this.lastLoginAt = now;
		this.lastAccessAt = now;
	}

	/** 토큰을 재발급하면 호출한다. 마지막 로그인 시각은 바꾸지 않는다. */
	public void recordAccess(LocalDateTime now) {
		this.lastAccessAt = now;
	}

	/** 소셜 로그인 회원인지. social_account 테이블이 생기면(#103) 그 행이 있는지로 바꾼다. */
	public boolean isSocial() {
		return password == null;
	}

	/** 정지됐는지. 탈퇴 여부는 {@link #isWithdrawn()}으로 따로 확인한다. */
	public boolean isSuspended() {
		return status == MemberStatus.SUSPENDED;
	}

	/** 탈퇴를 요청했는지. 유예 기간이 지났지만 아직 삭제되지 않은 회원도 포함한다. */
	public boolean isWithdrawn() {
		return withdrawnAt != null;
	}

	/** 탈퇴한 지 30일이 지나 되살릴 수 없는지. */
	public boolean isWithdrawalGraceOver(LocalDateTime now) {
		return withdrawnAt != null && !now.isBefore(withdrawnAt.plus(WITHDRAWAL_GRACE_PERIOD));
	}
}
