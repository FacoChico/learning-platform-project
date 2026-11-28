package com.facochico.edu.controller.homework.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import tools.jackson.databind.annotation.JsonDeserialize;

public record GradeRequest(
    @JsonDeserialize(using = WholeScoreDeserializer.class) @NotNull @PositiveOrZero Integer score,
    String feedback
) {
}
