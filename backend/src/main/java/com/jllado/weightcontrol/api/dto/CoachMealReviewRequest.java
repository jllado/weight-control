package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import java.time.LocalDate;
import java.util.UUID;

public record CoachMealReviewRequest(
    LocalDate from, LocalDate to, UUID requestKey,
    @Valid MealPreparationDtos.Draft draft, UUID discardPreviewId,
    @Valid MealPreparationDtos.PendingPreviewMatch pendingPreview
) {
    @JsonIgnore
    @AssertTrue(message = "Choose one operation: read saved meals, prepare a meal, recover a pending preview, or discard it")
    public boolean isSingleOperation() {
        int previewOperations = (draft == null ? 0 : 1) + (discardPreviewId == null ? 0 : 1) + (pendingPreview == null ? 0 : 1);
        if (previewOperations == 0) return from != null && to != null;
        return previewOperations == 1 && from == null && to == null && requestKey == null;
    }

    public record DiscardResponse(boolean discarded) {}
}
