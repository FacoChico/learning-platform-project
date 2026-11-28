package com.facochico.edu.controller.homework.dto;

import lombok.NonNull;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import static tools.jackson.core.JsonToken.VALUE_NUMBER_FLOAT;

final class WholeScoreDeserializer extends ValueDeserializer<Integer> {

    @Override
    public Integer deserialize(@NonNull JsonParser parser, @NonNull DeserializationContext context) {
        if (!parser.hasToken(VALUE_NUMBER_FLOAT)) {
            return context.readValue(parser, Integer.class);
        }

        try {
            return parser.getDecimalValue().intValueExact();
        } catch (ArithmeticException exception) {
            return context.reportInputMismatch(Integer.class, "Score must be a whole number within the integer range");
        }
    }
}
