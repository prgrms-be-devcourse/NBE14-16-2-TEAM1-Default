package com.linkproject.global.entity;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * 요청 본문의 색상을 이름("BLUE")으로만 받는다. 없는 이름이나 숫자면 400 INVALID_TYPE(40001)이 된다.
 * Jackson 기본 동작은 숫자 1을 "두 번째 색상"으로 해석해 RED로 바꾸므로, Color에만 따로 둔다.
 */
class ColorDeserializer extends ValueDeserializer<Color> {

	@Override
	public Color deserialize(JsonParser parser, DeserializationContext context) {
		if (!parser.hasToken(JsonToken.VALUE_STRING)) {
			return (Color)context.handleUnexpectedToken(Color.class, parser);
		}
		String name = parser.getString();
		for (Color color : Color.values()) {
			if (color.name().equals(name)) {
				return color;
			}
		}
		return (Color)context.handleWeirdStringValue(Color.class, name, "없는 색상입니다.");
	}
}
