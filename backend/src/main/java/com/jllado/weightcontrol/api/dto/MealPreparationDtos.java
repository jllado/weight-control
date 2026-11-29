package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.jllado.weightcontrol.api.dto.MealDtos.DishReference;
import com.jllado.weightcontrol.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class MealPreparationDtos {
    private MealPreparationDtos() { }

    public record Draft(@NotNull LocalDate date, @NotNull MealType mealType, @NotNull LocalTime mealTime,
        @NotNull MealSource source, @Positive @JsonDeserialize(using = MealDtos.WholeNumberDeserializer.class) Integer durationMinutes,
        String notes, List<@Valid @NotNull Food> foods, List<@Valid @NotNull Recipe> recipes,
        List<@NotBlank String> assumptions) {
        public Draft {
            foods = foods == null ? List.of() : foods;
            recipes = recipes == null ? List.of() : recipes;
            assumptions = assumptions == null ? List.of() : assumptions;
        }
    }

    // A reference on an existing food may contain only the missing fields. Validate the completed reference.
    public record Food(@Size(max = 255) String name, @Size(max = 255) String catalogName, DishUnit unit,
        @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity, DishReference reference,
        Boolean fruit, Boolean addToCatalog, String nutrientSource, Boolean nutrientsEstimated,
        String epaDhaSource, Boolean epaDhaEstimated, String alaSource, Boolean alaEstimated,
        String fiberSource, Boolean fiberEstimated, String saltSource, Boolean saltEstimated,
        String saturatedFatSource, Boolean saturatedFatEstimated) {
        public static Food catalog(String catalogName, BigDecimal quantity) {
            return new Food(null, catalogName, null, quantity, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null);
        }

        public static Food from(FoodPortion saved) {
            return new Food(saved.getName(), null, saved.getUnit(), saved.getQuantity(), DishReference.from(saved),
                saved.isFruit(), false, saved.getNutrientSource(), saved.getNutrientsEstimated(),
                saved.getEpaDhaSource(), saved.getEpaDhaEstimated(), saved.getAlaSource(), saved.getAlaEstimated(),
                saved.getFiberSource(), saved.getFiberEstimated(), saved.getSaltSource(), saved.getSaltEstimated(),
                saved.getSaturatedFatSource(), saved.getSaturatedFatEstimated());
        }
    }

    public record Recipe(@NotBlank @Size(max = 255) String name,
        @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal servings,
        List<@Valid @NotNull IngredientTotal> ingredientTotals) {
        public Recipe { ingredientTotals = ingredientTotals == null ? List.of() : ingredientTotals; }
    }

    public record IngredientTotal(@NotBlank @Size(max = 255) String ingredientName,
        @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity, @Valid Food nutrition) { }

    public record Preview(UUID previewId, LocalDate date, LocalTime mealTime, MealType mealType, int durationMinutes,
        List<PreviewFood> foods, int estimatedCalories, List<String> assumptions, List<String> catalogAdditions) { }
    public record PendingPreviewMatch(@NotNull LocalDate date, @NotNull MealType mealType, @NotNull LocalTime mealTime,
        @NotNull @PositiveOrZero @JsonDeserialize(using = MealDtos.WholeNumberDeserializer.class) Integer estimatedCalories) { }

    public record RecoveredPreview(UUID previewId, LocalDate date, MealType mealType, LocalTime mealTime, int durationMinutes,
        List<PreviewFood> foods, int estimatedCalories, List<String> catalogAdditions) { }

    public record PreviewFood(String name, BigDecimal quantity, DishUnit unit) { }
}
