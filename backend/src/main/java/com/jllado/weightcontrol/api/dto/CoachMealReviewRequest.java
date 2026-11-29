package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import java.time.LocalDate;
import java.util.UUID;

public record CoachMealReviewRequest(
    LocalDate from, LocalDate to, UUID requestKey,
    @Valid MealPreparationDtos.Draft draft, UUID discardPreviewId
) {
    @JsonIgnore
    @AssertTrue(message = "Choose a date range, one meal to prepare, or one preview to discard")
    public boolean isSingleOperation() {
        if (draft == null && discardPreviewId == null) return from != null && to != null;
        return (draft == null || discardPreviewId == null) && from == null && to == null && requestKey == null;
    }

    public record DiscardResponse(boolean discarded) {}
}
