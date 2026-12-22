package com.linkproject.global.config;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAccessor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

@Configuration
public class JacksonConfig {

	static final ZoneId KST = ZoneId.of("Asia/Seoul");
	private static final DateTimeFormatter OUTPUT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

	@Bean
	public JacksonModule kstDateTimeModule() {
		SimpleModule module = new SimpleModule("KstDateTimeModule");
		module.addSerializer(LocalDateTime.class, new KstLocalDateTimeSerializer());
		module.addDeserializer(LocalDateTime.class, new KstLocalDateTimeDeserializer());
		return module;
	}

	static class KstLocalDateTimeSerializer extends ValueSerializer<LocalDateTime> {

		@Override
		public void serialize(LocalDateTime value, JsonGenerator generator, SerializationContext context) {
			generator.writeString(value.atZone(KST).format(OUTPUT_FORMAT));
		}
	}

	static class KstLocalDateTimeDeserializer extends ValueDeserializer<LocalDateTime> {

		@Override
		public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) {
			if (parser.currentToken() != JsonToken.VALUE_STRING) {
				return (LocalDateTime)context.handleUnexpectedToken(LocalDateTime.class, parser);
			}
			String text = parser.getValueAsString().strip();
			try {
				TemporalAccessor parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(text, OffsetDateTime::from,
					LocalDateTime::from);
				if (parsed instanceof OffsetDateTime offsetDateTime) {
					return offsetDateTime.atZoneSameInstant(KST).toLocalDateTime();
				}
				return (LocalDateTime)parsed;
			} catch (DateTimeParseException exception) {
				return (LocalDateTime)context.handleWeirdStringValue(LocalDateTime.class, text,
					"ISO-8601 형식이 아닙니다 (예: 2026-12-17T09:00:00+09:00)");
			}
		}
	}
}
