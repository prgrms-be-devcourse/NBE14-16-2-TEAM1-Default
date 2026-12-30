package com.linkproject.link.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.collection.entity.Collection;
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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원이 저장한 링크 (ERD link 테이블).
 *
 * <p>회원·서랍은 다른 엔티티(Collection)와 같은 방식으로 {@code @ManyToOne}(지연 로딩)으로 연결하고 FK를 건다.
 * ID만 필요할 때는 {@link #getMemberId()}, {@link #getCollectionId()}를 쓴다 (회원·서랍을 조회하지 않는다).
 *
 * <p>enum 컬럼은 Member와 같이 DB enum 타입이 아닌 VARCHAR로 저장해, 값을 추가해도 테이블을 바꾸지 않게 한다.
 *
 * <p>수정할 때는 바뀐 컬럼만 UPDATE한다 ({@code @DynamicUpdate}). 제목 수정·읽음·미리보기처럼 같은 링크를 동시에 고쳐도
 * 다른 요청이 바꾼 컬럼을 이전 값으로 덮어쓰지 않는다.
 */
@Entity
@DynamicUpdate
@Table(
	name = "link",
	indexes = {
		// 서랍별 최근 등록순 목록, 서랍별 링크 수
		@Index(name = "idx_link_collection_created", columnList = "collection_id, deleted_at, created_at"),
		// 미열람 알림 대상
		@Index(name = "idx_link_member_unread", columnList = "member_id, read_at, unread_since"),
		// 즐겨찾기 모아 보기
		@Index(name = "idx_link_member_favorite", columnList = "member_id, is_favorite"),
		// 리마인드 알림 대상
		@Index(name = "idx_link_remind_date", columnList = "remind_date"),
		// 휴지통 자동 삭제 대상
		@Index(name = "idx_link_deleted_at", columnList = "deleted_at")
	}
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Link {

	public static final int URL_MAX_LENGTH = 2048;
	public static final int TITLE_MAX_LENGTH = 100;
	public static final int MEMO_MAX_LENGTH = 500;
	public static final int DESCRIPTION_MAX_LENGTH = 300;
	/** 휴지통에 보관하는 날수. 지나면 자동으로 영구 삭제한다 (TRASH-02). */
	public static final int TRASH_RETENTION_DAYS = 30;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_link_member"))
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "collection_id", nullable = false, foreignKey = @ForeignKey(name = "fk_link_collection"))
	private Collection collection;

	/** 회원이 입력한 원본 URL */
	@Column(name = "url", nullable = false, length = URL_MAX_LENGTH)
	private String url;

	@Column(name = "title", nullable = false, length = TITLE_MAX_LENGTH)
	private String title;

	/** 제목을 비워 둬서 자동으로 채웠으면 true, 직접 입력했으면 false */
	@Column(name = "auto_title", nullable = false)
	private boolean autoTitle;

	@Column(name = "memo", length = MEMO_MAX_LENGTH)
	private String memo;

	/** 읽은 시각. null이면 안 읽음 (API의 read는 이 값이 있는지로 계산) */
	@Column(name = "read_at")
	private LocalDateTime readAt;

	/** 미열람 알림 기준 날짜. 저장한 날이고, 안 읽음으로 되돌리면 되돌린 날 */
	@Column(name = "unread_since", nullable = false)
	private LocalDate unreadSince;

	/** 미열람 알림을 보낸 횟수 (최대 3번) */
	@Column(name = "unread_notify_count", nullable = false)
	private int unreadNotifyCount;

	/** 마지막으로 미열람 알림을 보낸 날짜 */
	@Column(name = "last_unread_notified_date")
	private LocalDate lastUnreadNotifiedDate;

	/** 마지막으로 원문을 연 시각 */
	@Column(name = "visited_at")
	private LocalDateTime visitedAt;

	/** 휴지통으로 옮긴 시각. null이 아니면 휴지통에 있는 링크다 */
	@Column(name = "deleted_at")
	private LocalDateTime deletedAt;

	/** 원문의 설명 */
	@Column(name = "description", length = DESCRIPTION_MAX_LENGTH)
	private String description;

	/** 원문의 og:image 주소 */
	@Column(name = "thumbnail_url", length = URL_MAX_LENGTH)
	private String thumbnailUrl;

	/** 페이지에서 제목·설명·썸네일을 가져오는 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "preview_status", nullable = false, length = 10)
	private PreviewStatus previewStatus;

	@Column(name = "is_favorite", nullable = false)
	private boolean favorite;

	@Column(name = "remind_date")
	private LocalDate remindDate;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** 수정일. 제목·URL·메모를 바꿀 때만 기록한다 (LINK-04). 자동 갱신(@LastModifiedDate)을 쓰지 않는다 */
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	private Link(Member member, Collection collection, String url, String title, boolean autoTitle, String memo) {
		this.member = member;
		this.collection = collection;
		this.url = url;
		this.title = title;
		this.autoTitle = autoTitle;
		this.memo = memo;
		this.previewStatus = PreviewStatus.PENDING;
		this.favorite = false;
		this.unreadSince = LocalDate.now();
		this.unreadNotifyCount = 0;
		this.createdAt = LocalDateTime.now();
		this.updatedAt = this.createdAt;
	}

	/**
	 * 새 링크를 만든다. 미리보기 상태는 PENDING, 안 읽음, 즐겨찾기 아님으로 시작한다.
	 *
	 * @param member     링크를 저장하는 회원
	 * @param collection 링크를 담을 서랍 (CollectionService.getMyCollection·getDefaultCollection으로 받은 내 서랍)
	 * @param url        앞뒤 공백을 지우고 저장한다
	 * @param title      비어 있으면 URL 앞 100자로 채운다
	 * @throws IllegalArgumentException 서랍 주인이 member가 아닌 경우 (남의 서랍에 링크가 들어가지 않게 막는다)
	 */
	public static Link create(Member member, Collection collection, String url, String title, String memo) {
		if (!Objects.equals(collection.getMemberId(), member.getId())) {
			throw new IllegalArgumentException("다른 회원의 서랍에는 링크를 저장할 수 없습니다.");
		}
		String trimmedUrl = url.strip();
		return new Link(member, collection, trimmedUrl, titleOrUrl(title, trimmedUrl), isBlank(title), memo);
	}

	/** 회원 ID. member는 지연 로딩이지만 ID만 꺼낼 때는 회원을 조회하지 않는다. */
	public Long getMemberId() {
		return member.getId();
	}

	/** 서랍 ID. collection은 지연 로딩이지만 ID만 꺼낼 때는 서랍을 조회하지 않는다. */
	public Long getCollectionId() {
		return collection.getId();
	}

	/** 다른 서랍으로 옮긴다 (LINK-06). 수정일은 바꾸지 않는다. */
	public void moveTo(Collection newCollection) {
		this.collection = newCollection;
	}

	/** 휴지통으로 옮긴다 (LINK-05). 읽음·즐겨찾기·메모·리마인드 날짜·서랍은 그대로 둔다. */
	public void moveToTrash(LocalDateTime now) {
		this.deletedAt = now;
	}

	/** 휴지통에서 원래 서랍으로 되돌린다 (TRASH-03). */
	public void restore() {
		this.deletedAt = null;
	}

	/** API 응답의 read 값. 별도 컬럼 없이 readAt이 있는지로 계산한다. */
	public boolean isRead() {
		return readAt != null;
	}

	public void markRead(LocalDateTime now) {
		if (!isRead()) {
			this.readAt = now;
		}
	}

	public void markUnread(LocalDate today) {
		if (isRead()) {
			this.readAt = null;
			this.unreadSince = today;
			this.unreadNotifyCount = 0;
			this.lastUnreadNotifiedDate = null;
		}
	}

	/** 제목을 바꾼다. 빈 값이면 URL 앞 100자로 채우고 자동 제목으로 표시한다 (LINK-04). */
	public void changeTitle(String newTitle) {
		String value = titleOrUrl(newTitle, url);
		if (!isBlank(newTitle) && value.equals(title)) {
			return;
		}
		this.autoTitle = isBlank(newTitle);
		if (!value.equals(title)) {
			this.title = value;
			touch();
		}
	}

	/** 메모를 바꾼다. 빈 값이면 메모를 지운다 (LINK-04). */
	public void changeMemo(String newMemo) {
		String value = isBlank(newMemo) ? null : newMemo;
		if (!Objects.equals(value, memo)) {
			this.memo = value;
			touch();
		}
	}

	/** URL을 바꾼다. 설명·썸네일은 비우고 다시 가져오며, 자동 제목이면 제목도 새 URL로 바꾼다 (LINK-04). */
	public void changeUrl(String newUrl) {
		this.url = newUrl.strip();
		if (autoTitle) {
			this.title = titleOrUrl(null, this.url);
		}
		clearPreview();
		this.previewStatus = PreviewStatus.PENDING;
		touch();
	}

	/** 수정일을 지금으로 기록한다. */
	private void touch() {
		this.updatedAt = LocalDateTime.now();
	}

	/**
	 * 원문의 제목·설명·썸네일을 저장하고 상태를 DONE으로 바꾼다 (LINK-14). 수정일은 바꾸지 않는다.
	 * 원문에 없는 값은 null로 받는다.
	 *
	 * @param newTitle        자동 제목일 때만 앞 100자를 저장한다. 직접 입력한 제목은 덮어쓰지 않는다
	 * @param newDescription  앞 300자를 저장한다
	 * @param newThumbnailUrl 2,048자를 넘으면 저장하지 않는다. 잘린 주소로는 그림을 열 수 없다
	 */
	public void completePreview(String newTitle, String newDescription, String newThumbnailUrl) {
		if (autoTitle && !isBlank(newTitle)) {
			this.title = cut(newTitle.strip(), TITLE_MAX_LENGTH);
		}
		this.description = isBlank(newDescription) ? null : cut(newDescription.strip(), DESCRIPTION_MAX_LENGTH);
		this.thumbnailUrl = isBlank(newThumbnailUrl) || newThumbnailUrl.length() > URL_MAX_LENGTH
			? null
			: newThumbnailUrl;
		this.previewStatus = PreviewStatus.DONE;
	}

	/** 원문을 가져오지 못했다. 링크는 그대로 두고, 이전 URL의 설명·썸네일이 남지 않게 비운다. */
	public void failPreview() {
		clearPreview();
		this.previewStatus = PreviewStatus.FAILED;
	}

	private void clearPreview() {
		this.description = null;
		this.thumbnailUrl = null;
	}

	private static boolean isBlank(String text) {
		return text == null || text.isBlank();
	}

	/** 앞 maxLength자만 남긴다. 이모지처럼 두 칸을 쓰는 글자의 가운데에서 잘리면 그 글자는 뺀다. */
	private static String cut(String value, int maxLength) {
		if (value.length() <= maxLength) {
			return value;
		}
		int end = Character.isHighSurrogate(value.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
		return value.substring(0, end);
	}

	private static String titleOrUrl(String title, String url) {
		if (title != null && !title.isBlank()) {
			return title.strip();
		}
		return cut(url, TITLE_MAX_LENGTH);
	}
}
