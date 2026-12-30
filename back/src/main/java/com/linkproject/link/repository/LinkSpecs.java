package com.linkproject.link.repository;

import java.time.LocalDate;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.linkproject.link.entity.Link;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LinkSpecs {

	private static final char ESCAPE = '\\';

	public static Specification<Link> ownedBy(Long memberId) {
		return (link, query, builder) -> builder.equal(link.get("member").get("id"), memberId);
	}

	public static Specification<Link> notInTrash() {
		return (link, query, builder) -> builder.isNull(link.get("deletedAt"));
	}

	public static Specification<Link> inCollection(Long collectionId) {
		return (link, query, builder) -> builder.equal(link.get("collection").get("id"), collectionId);
	}

	public static Specification<Link> read(boolean read) {
		return (link, query, builder) -> read
			? builder.isNotNull(link.get("readAt"))
			: builder.isNull(link.get("readAt"));
	}

	public static Specification<Link> savedFrom(LocalDate date) {
		return (link, query, builder) -> builder.greaterThanOrEqualTo(link.get("createdAt"), date.atStartOfDay());
	}

	public static Specification<Link> word(String word) {
		return (link, query, builder) -> builder.or(
			contains(builder, link.get("title"), word),
			contains(builder, link.get("url"), word),
			contains(builder, link.get("memo"), word));
	}

	private static Predicate contains(CriteriaBuilder builder, Expression<String> column, String word) {
		Expression<String> withoutSpaces = builder.replace(builder.lower(column), " ", "");
		return builder.like(withoutSpaces, "%" + escape(word.toLowerCase(Locale.ROOT)) + "%", ESCAPE);
	}

	private static String escape(String word) {
		return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
