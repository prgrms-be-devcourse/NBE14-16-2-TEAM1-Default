package com.linkproject.link.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.linkproject.collection.entity.Collection;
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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
 * <p>수정할 때는 바뀐 컬럼만 UPDATE한다 ({@code @DynamicUpdate}). 제목 수정·읽음·보강처럼 같은 링크를 동시에 고쳐도
 * 다른 요청이 바꾼 컬럼을 이전 값으로 덮어쓰지 않는다.
 */
@Entity
@DynamicUpdate
@Table(
	name = "link",
	uniqueConstraints = {
		// 같은 서랍 안에서 정규화한 URL이 같으면 저장할 수 없다
		@UniqueConstraint(name = Link.UK_COLLECTION_URL_HASH, columnNames = {"collection_id", "url_hash"})
	},
	indexes = {
		// 서랍별 최근 등록순 목록
		@Index(name = "idx_link_collection_created", columnList = "collection_id, created_at"),
		// 미열람 알림 대상 (저장 7일 경과·안 읽음·알림 전)
		@Index(name = "idx_link_member_unread", columnList = "member_id, read_at, reminded_at, created_at"),
		// 즐겨찾기 모아 보기
		@Index(name = "idx_link_member_favorite", columnList = "member_id, is_favorite"),
		// 마감일 조회
		@Index(name = "idx_link_member_due_date", columnList = "member_id, due_date")
	}
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Link extends BaseTimeEntity {

	public static final int URL_MAX_LENGTH = 2048;
	public static final int TITLE_MAX_LENGTH = 100;
	public static final int MEMO_MAX_LENGTH = 500;
	/** 서랍·URL 유니크 제약 이름. 저장 중 이 제약에 걸렸는지 구분할 때 쓴다. */
	public static final String UK_COLLECTION_URL_HASH = "uk_link_collection_url_hash";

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

	/** 정규화한 URL의 SHA-256 (16진수 64자). 중복 판단에 쓴다 */
	@Column(name = "url_hash", nullable = false, length = 64)
	private String urlHash;

	@Column(name = "title", nullable = false, length = TITLE_MAX_LENGTH)
	private String title;

	@Column(name = "memo", length = MEMO_MAX_LENGTH)
	private String memo;

	/** 읽은 시각. null이면 안 읽음 (API의 read는 이 값이 있는지로 계산) */
	@Column(name = "read_at")
	private LocalDateTime readAt;

	/** 미열람 알림을 보낸 시각. 값이 있으면 다시 알리지 않고, 안 읽음으로 되돌리면 null로 초기화해 다시 알림 대상이 된다 (D-19) */
	@Column(name = "reminded_at")
	private LocalDateTime remindedAt;

	/** 페이지에서 제목을 가져오는 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "enrich_status", nullable = false, length = 10)
	private EnrichStatus enrichStatus;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "source", nullable = false, length = 10)
	private LinkSource source;

	@Column(name = "is_favorite", nullable = false)
	private boolean favorite;

	@Column(name = "due_date")
	private LocalDate dueDate;

	private Link(Member member, Collection collection, String url, String urlHash, String title, String memo,
		LinkSource source) {
		this.member = member;
		this.collection = collection;
		this.url = url;
		this.urlHash = urlHash;
		this.title = title;
		this.memo = memo;
		this.source = source;
		this.enrichStatus = EnrichStatus.PENDING;
		this.favorite = false;
	}

	/**
	 * 새 링크를 만든다. 보강 상태는 PENDING, 안 읽음, 즐겨찾기 아님으로 시작한다.
	 *
	 * @param member     링크를 저장하는 회원
	 * @param collection 링크를 담을 서랍 (CollectionService.getMyCollection·getDefaultCollection으로 받은 내 서랍)
	 * @param url        앞뒤 공백을 지우고 저장한다
	 * @param urlHash    {@link com.linkproject.link.util.UrlNormalizer#hash(String)}로 만든 값
	 * @param title      비어 있으면 URL 앞 100자로 채운다
	 * @throws IllegalArgumentException 서랍 주인이 member가 아닌 경우 (남의 서랍에 링크가 들어가지 않게 막는다)
	 */
	public static Link create(Member member, Collection collection, String url, String urlHash, String title,
		String memo, LinkSource source) {
		if (!Objects.equals(collection.getMemberId(), member.getId())) {
			throw new IllegalArgumentException("다른 회원의 서랍에는 링크를 저장할 수 없습니다.");
		}
		String trimmedUrl = url.strip();
		return new Link(member, collection, trimmedUrl, urlHash, titleOrUrl(title, trimmedUrl), memo, source);
	}

	/** 회원 ID. member는 지연 로딩이지만 ID만 꺼낼 때는 회원을 조회하지 않는다. */
	public Long getMemberId() {
		return member.getId();
	}

	/** 서랍 ID. collection은 지연 로딩이지만 ID만 꺼낼 때는 서랍을 조회하지 않는다. */
	public Long getCollectionId() {
		return collection.getId();
	}

	/** API 응답의 read 값. 별도 컬럼 없이 readAt이 있는지로 계산한다. */
	public boolean isRead() {
		return readAt != null;
	}

	/** 제목을 바꾼다. 빈 값이면 URL 앞 100자로 채운다 (LINK-04). */
	public void changeTitle(String title) {
		this.title = titleOrUrl(title, url);
	}

	/** 메모를 바꾼다. 빈 값이면 메모를 지운다 (LINK-04). */
	public void changeMemo(String memo) {
		this.memo = memo == null || memo.isBlank() ? null : memo;
	}

	/**
	 * URL을 바꾸고 보강을 처음부터 다시 하도록 되돌린다 (LINK-04). 실제 보강 실행은 #38에서 한다.
	 * 제목이 비어 있어 URL로 채워 둔 링크라면 제목도 새 URL로 바꾼다.
	 *
	 * @param urlHash {@link com.linkproject.link.util.UrlNormalizer#hash(String)}로 만든 새 URL의 값
	 */
	public void changeUrl(String url, String urlHash) {
		boolean titleIsUrl = title.equals(titleOrUrl(null, this.url));
		this.url = url.strip();
		this.urlHash = urlHash;
		if (titleIsUrl) {
			this.title = titleOrUrl(null, this.url);
		}
		resetEnrichment();
	}

	/** 보강 상태를 PENDING으로 되돌린다. URL을 바꿀 때 쓴다. */
	public void resetEnrichment() {
		this.enrichStatus = EnrichStatus.PENDING;
	}

	/**
	 * 자동 보강 성공. 상태를 DONE으로 바꾼다.
	 * 제목은 사용자가 비워 둬서 URL이 제목인 경우에만 바꾼다. 사용자가 넣은 제목은 덮어쓰지 않는다.
	 *
	 * @param newTitle 페이지 제목. 없으면 null이나 빈 문자열
	 */
	public void completeEnrichment(String newTitle) {
		if (newTitle != null && !newTitle.isBlank() && hasDefaultTitle()) {
			this.title = cut(newTitle.strip(), TITLE_MAX_LENGTH);
		}
		this.enrichStatus = EnrichStatus.DONE;
	}

	/** 자동 보강 실패. 링크는 그대로 두고 상태만 남긴다. */
	public void failEnrichment() {
		this.enrichStatus = EnrichStatus.FAILED;
	}

	/** 사용자가 제목을 비워 저장해서 URL이 제목으로 들어가 있는지. */
	private boolean hasDefaultTitle() {
		return title.equals(titleOrUrl(null, url));
	}

	private static String cut(String value, int maxLength) {
		return value.length() > maxLength ? value.substring(0, maxLength) : value;
	}

	private static String titleOrUrl(String title, String url) {
		if (title != null && !title.isBlank()) {
			return title.strip();
		}
		return url.length() > TITLE_MAX_LENGTH ? url.substring(0, TITLE_MAX_LENGTH) : url;
	}
}
