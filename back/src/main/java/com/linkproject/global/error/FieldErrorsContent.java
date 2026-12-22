package com.linkproject.global.error;

import java.util.List;

public record FieldErrorsContent(List<FieldErrorItem> fieldErrors) {

	public record FieldErrorItem(String field, String reason) {
	}
}
