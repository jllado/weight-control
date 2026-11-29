package com.jllado.weightcontrol.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.jllado.weightcontrol.domain.Meal;
import com.jllado.weightcontrol.domain.CatalogFood;
import com.jllado.weightcontrol.domain.DishUnit;
import com.jllado.weightcontrol.domain.MealSource;
import com.jllado.weightcontrol.domain.MealType;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class MealDtos {

    private MealDtos() {
    }

    private static boolean hasNewNutrientEvidence(BigDecimal value, String source, Boolean estimated) {
        return value == null ? source == null && estimated == null : source != null && !source.isBlank() && estimated != null;
    }

    public static final class WholeNumberDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedNumberIntToken()) {
                return (Integer) context.handleUnexpectedToken(Integer.class, parser);
            }
            return parser.getIntValue();
        }
    }

    public static final class RequiredWholeNumberDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedNumberIntToken()) {
                return (Integer) context.handleUnexpectedToken(Integer.class, parser);
            }
            return parser.getIntValue();
        }

        @Override
        public Integer getAbsentValue(DeserializationContext context) {
            return null;
        }

        @Override
        public Integer getNullValue(DeserializationContext context) throws JsonMappingException {
            throw JsonMappingException.from(context.getParser(), "rating must be an integer from 1 to 10 when provided");
        }
    }

    private static boolean validMealEstimate(List<?> dishes, BigDecimal fatGrams, BigDecimal estimate, String source) {
        return estimate == null ? source == null
            : dishes != null && dishes.isEmpty() && fatGrams != null && estimate.compareTo(fatGrams) <= 0
                && source != null && !source.isBlank();
    }

    public record MealRequest(
        @NotNull LocalDate date,
        @NotNull MealType mealType,
        @NotNull @DecimalMin("0") Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        LocalTime mealTime,
        String notes,
        List<@Valid MealDishRequest> dishes,
        @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer durationMinutes,
        @Min(2) @Max(4) Integer nutrientSchemaVersion,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal estimatedSaturatedFatGrams,
        @Size(max = 500) String saturatedFatEstimateSource
    ) {
        public MealRequest withDishes(List<MealDishRequest> foods) {
            return new MealRequest(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes,
                foods, durationMinutes, nutrientSchemaVersion, estimatedSaturatedFatGrams, saturatedFatEstimateSource);
        }

        public MealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams,
            BigDecimal fatGrams, LocalTime mealTime, String notes, List<MealDishRequest> dishes, Integer durationMinutes, Integer nutrientSchemaVersion) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, dishes, durationMinutes, nutrientSchemaVersion, null, null);
        }

        @JsonIgnore
        @AssertTrue(message = "A meal-level saturated fat estimate requires schema version 4, unitemized food, known total fat, and an estimate source")
        public boolean isUnitemizedEstimateValid() {
            return (estimatedSaturatedFatGrams == null || Integer.valueOf(4).equals(nutrientSchemaVersion))
                && validMealEstimate(dishes, fatGrams, estimatedSaturatedFatGrams, saturatedFatEstimateSource);
        }

        @JsonIgnore
        @AssertTrue(message = "Duration is required when a meal has a start time")
        public boolean isDurationValid() {
            return mealTime == null || durationMinutes != null;
        }

        public MealRequest {
            dishes = dishes == null ? List.of() : dishes;
        }
        public MealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, Integer durationMinutes) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, List.of(), durationMinutes, null);
        }
        public MealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, List<MealDishRequest> dishes, Integer durationMinutes) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, dishes, durationMinutes, null);
        }
    }

    public record CopyDayRequest(@NotNull LocalDate date, @NotEmpty List<@NotNull @Valid MealSnapshotRequest> meals) {
    }

    public record MealSnapshotRequest(
        @NotNull MealType mealType,
        @NotNull @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer mealSequence,
        @NotNull @DecimalMin("0") @JsonDeserialize(using = WholeNumberDeserializer.class) Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        LocalTime mealTime,
        @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer durationMinutes,
        String notes,
        @NotNull List<@NotNull @Valid DishSnapshotRequest> dishes,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal estimatedSaturatedFatGrams,
        @Size(max = 500) String saturatedFatEstimateSource
    ) {
        public MealSnapshotRequest(MealType mealType, Integer mealSequence, Integer calories, BigDecimal proteinGrams,
            BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, Integer durationMinutes, String notes,
            List<DishSnapshotRequest> dishes) {
            this(mealType, mealSequence, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, durationMinutes, notes, dishes, null, null);
        }

        @JsonIgnore
        @AssertTrue(message = "A meal-level saturated fat estimate requires unitemized food, known total fat, and an estimate source")
        public boolean isUnitemizedEstimateValid() {
            return validMealEstimate(dishes, fatGrams, estimatedSaturatedFatGrams, saturatedFatEstimateSource);
        }

        @JsonIgnore
        @AssertTrue(message = "Duration is required when a meal has a start time")
        public boolean isDurationValid() {
            return mealTime == null || durationMinutes != null;
        }

        @JsonIgnore
        @AssertTrue(message = "Fixed meal types must have sequence 1")
        public boolean isSequenceValid() {
            return mealType == MealType.SNACK || mealSequence == null || mealSequence == 1;
        }
    }

    public record DishSnapshotRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @DecimalMin("0") @JsonDeserialize(using = WholeNumberDeserializer.class) Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity,
        @NotNull DishUnit unit,
        @NotNull @Valid DishReferenceSnapshot reference,
        boolean fruit,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal vitaminDMicrograms,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal omega3Milligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal magnesiumMilligrams,
        @Size(max = 500) String nutrientSource,
        Boolean nutrientsEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal epaDhaMilligrams,
        @Size(max = 500) String epaDhaSource,
        Boolean epaDhaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal alaMilligrams,
        @Size(max = 500) String alaSource,
        Boolean alaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fiberGrams,
        @Size(max = 500) String fiberSource,
        Boolean fiberEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saltGrams,
        @Size(max = 500) String saltSource,
        Boolean saltEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saturatedFatGrams,
        @Size(max = 500) String saturatedFatSource,
        Boolean saturatedFatEstimated
    ) {
        @JsonIgnore
        @AssertTrue(message = "Recorded saturated fat needs its own source and estimate flag")
        public boolean isSaturatedFatEvidenceComplete() {
            return hasNewNutrientEvidence(saturatedFatGrams != null ? saturatedFatGrams : reference == null ? null : reference.saturatedFatGrams(),
                saturatedFatSource, saturatedFatEstimated);
        }
    }

    public record DishReferenceSnapshot(
        @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity,
        @NotNull @DecimalMin("0") @JsonDeserialize(using = WholeNumberDeserializer.class) Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal vitaminDMicrograms,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal omega3Milligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal magnesiumMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal epaDhaMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal alaMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fiberGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saltGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saturatedFatGrams
    ) {
    }

    public record MealRatingRequest(@NotNull @Min(1) @Max(10) @JsonDeserialize(using = WholeNumberDeserializer.class) Integer rating) {
    }

    public record CoachMealRatingRequest(@NotNull @Min(1) @Max(10) @JsonDeserialize(using = WholeNumberDeserializer.class) Integer rating, @AssertTrue boolean confirmed) {
    }

    public record CatalogFoodResponse(Long id, String name, Integer calories, BigDecimal proteinGrams,
        BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit,
        DishUnit unit, DishReference reference,
        BigDecimal vitaminDMicrograms,
        BigDecimal omega3Milligrams,
        BigDecimal magnesiumMilligrams,
        String nutrientSource,
        Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated,
        BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated,
        BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated,
        BigDecimal saltGrams, String saltSource, Boolean saltEstimated,
        BigDecimal saturatedFatGrams, String saturatedFatSource, Boolean saturatedFatEstimated) {
        public CatalogFoodResponse(Long id, String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, DishUnit unit, DishReference reference, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated, BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated) {
            this(id, name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated, null, null, null, null, null, null);
        }

        public CatalogFoodResponse(Long id, String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, DishUnit unit, DishReference reference) {
            this(id, name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }

        public CatalogFoodResponse(Long id, String name, Integer calories, BigDecimal proteinGrams,
            BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference) {
            this(id, name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, false, unit, reference);
        }
        public static CatalogFoodResponse from(CatalogFood food) {
            return new CatalogFoodResponse(food.getId(), food.getName(), food.getCalories(), food.getProteinGrams(),
                food.getCarbohydrateGrams(), food.getFatGrams(), food.getQuantity(), food.isFruit(), food.getUnit(), DishReference.from(food), food.getVitaminDMicrograms(), food.getOmega3Milligrams(), food.getMagnesiumMilligrams(), food.getNutrientSource(), food.getNutrientsEstimated(), food.getEpaDhaMilligrams(), food.getEpaDhaSource(), food.getEpaDhaEstimated(), food.getAlaMilligrams(), food.getAlaSource(), food.getAlaEstimated(), food.getFiberGrams(), food.getFiberSource(), food.getFiberEstimated(), food.getSaltGrams(), food.getSaltSource(), food.getSaltEstimated(), food.getSaturatedFatGrams(), food.getSaturatedFatSource(), food.getSaturatedFatEstimated());
        }
    }

    public record MealDishRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @DecimalMin("0") Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity,
        DishUnit unit,
        @Valid DishReference reference,
        boolean fruit,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal vitaminDMicrograms,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal omega3Milligrams,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal magnesiumMilligrams,
        @NotBlank @Size(max = 500) String nutrientSource,
        @NotNull Boolean nutrientsEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal epaDhaMilligrams,
        @Size(max = 500) String epaDhaSource, Boolean epaDhaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal alaMilligrams,
        @Size(max = 500) String alaSource, Boolean alaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fiberGrams,
        @Size(max = 500) String fiberSource, Boolean fiberEstimated,
        @Min(2) @Max(4) Integer nutrientSchemaVersion,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saltGrams,
        @Size(max = 500) String saltSource, Boolean saltEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saturatedFatGrams,
        @Size(max = 500) String saturatedFatSource, Boolean saturatedFatEstimated) {
        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean fruit, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated, BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated, Integer nutrientSchemaVersion) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, fruit, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated, nutrientSchemaVersion, null, null, null, null, null, null);
        }

        public MealDishRequest withSaturatedFat(BigDecimal consumed, BigDecimal referenceGrams, String source, boolean estimated) {
            var basis = new DishReference(reference.quantity(), reference.calories(), reference.proteinGrams(),
                reference.carbohydrateGrams(), reference.fatGrams(), reference.vitaminDMicrograms(), reference.omega3Milligrams(),
                reference.magnesiumMilligrams(), reference.epaDhaMilligrams(), reference.alaMilligrams(), reference.fiberGrams(),
                reference.saltGrams(), referenceGrams);
            return new MealDishRequest(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, basis, fruit,
                vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams,
                epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated,
                nutrientSchemaVersion, saltGrams, saltSource, saltEstimated, consumed, source, estimated);
        }

        @JsonIgnore
        @AssertTrue(message = "Recorded EPA+DHA, ALA, fiber, salt, and saturated fat need their own source and estimate flag")
        public boolean isNewNutrientEvidenceComplete() {
            return hasNewNutrientEvidence(epaDhaMilligrams, epaDhaSource, epaDhaEstimated)
                && hasNewNutrientEvidence(alaMilligrams, alaSource, alaEstimated)
                && hasNewNutrientEvidence(fiberGrams, fiberSource, fiberEstimated)
                && hasNewNutrientEvidence(saltGrams != null ? saltGrams : reference == null ? null : reference.saltGrams(),
                    saltSource, saltEstimated)
                && hasNewNutrientEvidence(saturatedFatGrams != null ? saturatedFatGrams : reference == null ? null : reference.saturatedFatGrams(),
                    saturatedFatSource, saturatedFatEstimated);
        }
        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean fruit,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated,
            BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, Integer nutrientSchemaVersion) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, fruit,
                vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated,
                epaDhaMilligrams, epaDhaSource, epaDhaEstimated, null, null, null, null, null, null, nutrientSchemaVersion);
        }
        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean fruit,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, fruit, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, null, null, null, null, null, null, null, null, null, null);
        }
        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean fruit) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, fruit, null, null, null, null, null);
        }

        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, null, null, null, false);
        }
        public MealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, false);
        }
    }

    public record DishReference(
        @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity,
        @NotNull @DecimalMin("0") Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal vitaminDMicrograms,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal omega3Milligrams,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal magnesiumMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal epaDhaMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal alaMilligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fiberGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saltGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saturatedFatGrams) {
        public DishReference(BigDecimal quantity, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, BigDecimal epaDhaMilligrams, BigDecimal alaMilligrams, BigDecimal fiberGrams) {
            this(quantity, calories, proteinGrams, carbohydrateGrams, fatGrams, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, epaDhaMilligrams, alaMilligrams, fiberGrams, null, null);
        }

        public DishReference(BigDecimal quantity, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, BigDecimal epaDhaMilligrams) {
            this(quantity, calories, proteinGrams, carbohydrateGrams, fatGrams, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, epaDhaMilligrams, null, null);
        }
        public DishReference(BigDecimal quantity, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams) {
            this(quantity, calories, proteinGrams, carbohydrateGrams, fatGrams, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, null);
        }
        public DishReference(BigDecimal quantity, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams) {
            this(quantity, calories, proteinGrams, carbohydrateGrams, fatGrams, null, null, null);
        }

        public static DishReference from(com.jllado.weightcontrol.domain.FoodPortion dish) {
            return new DishReference(dish.getReferenceQuantity(), dish.getReferenceCalories(), dish.getReferenceProteinGrams(), dish.getReferenceCarbohydrateGrams(), dish.getReferenceFatGrams(), dish.getReferenceVitaminDMicrograms(), dish.getReferenceOmega3Milligrams(), dish.getReferenceMagnesiumMilligrams(), dish.getReferenceEpaDhaMilligrams(), dish.getReferenceAlaMilligrams(), dish.getReferenceFiberGrams(), dish.getReferenceSaltGrams(), dish.getReferenceSaturatedFatGrams());
        }
    }

    public record CoachMealRequest(
        @NotNull LocalDate date,
        @NotNull MealType mealType,
        @NotNull @DecimalMin("0") Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @NotNull LocalTime mealTime,
        String notes,
        @NotNull MealSource source,
        @AssertTrue boolean confirmed,
        @NotEmpty List<@Valid CoachMealDishRequest> dishes,
        @Positive @JsonDeserialize(using = WholeNumberDeserializer.class) Integer durationMinutes,
        @Min(1) @Max(10) @JsonDeserialize(using = RequiredWholeNumberDeserializer.class) Integer rating,
        @NotNull @Min(2) @Max(4) Integer nutrientSchemaVersion,
        UUID requestKey
    ) {
        public CoachMealRequest {
            dishes = dishes == null ? List.of() : dishes;
            durationMinutes = durationMinutes == null ? 30 : durationMinutes;
        }
        public CoachMealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, MealSource source, boolean confirmed, List<CoachMealDishRequest> dishes, Integer durationMinutes, Integer rating, Integer nutrientSchemaVersion) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, source, confirmed, dishes, durationMinutes, rating, nutrientSchemaVersion, null);
        }
        public CoachMealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, MealSource source, boolean confirmed, Integer durationMinutes) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, source, confirmed, List.of(), durationMinutes, null, null);
        }
        public CoachMealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, MealSource source, boolean confirmed, List<CoachMealDishRequest> dishes, Integer durationMinutes) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, source, confirmed, dishes, durationMinutes, null, null);
        }
        public CoachMealRequest(LocalDate date, MealType mealType, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, LocalTime mealTime, String notes, MealSource source, boolean confirmed, List<CoachMealDishRequest> dishes, Integer durationMinutes, Integer rating) {
            this(date, mealType, calories, proteinGrams, carbohydrateGrams, fatGrams, mealTime, notes, source, confirmed, dishes, durationMinutes, rating, null);
        }
        public MealRequest meal() {
            return new MealRequest(
                date,
                mealType,
                calories,
                proteinGrams,
                carbohydrateGrams,
                fatGrams,
                mealTime,
                notes,
                dishes.stream().map(CoachMealDishRequest::meal).toList(),
                durationMinutes,
                nutrientSchemaVersion
            );
        }
    }

    public record CoachMealDishRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @DecimalMin("0") Integer calories,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal proteinGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal carbohydrateGrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fatGrams,
        @Positive @Digits(integer = 8, fraction = 3) BigDecimal quantity,
        DishUnit unit,
        @Valid DishReference reference,
        boolean addToCatalog,
        Boolean fruit,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal vitaminDMicrograms,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal omega3Milligrams,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal magnesiumMilligrams,
        @Size(max = 500) String nutrientSource,
        Boolean nutrientsEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal epaDhaMilligrams,
        @Size(max = 500) String epaDhaSource, Boolean epaDhaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal alaMilligrams,
        @Size(max = 500) String alaSource, Boolean alaEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal fiberGrams,
        @Size(max = 500) String fiberSource, Boolean fiberEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saltGrams,
        @Size(max = 500) String saltSource, Boolean saltEstimated,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal saturatedFatGrams,
        @Size(max = 500) String saturatedFatSource, Boolean saturatedFatEstimated) {
        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean addToCatalog, Boolean fruit, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated, BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, addToCatalog, fruit, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated, null, null, null, null, null, null);
        }

        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean addToCatalog, Boolean fruit,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated,
            BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, addToCatalog, fruit,
                vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated,
                epaDhaMilligrams, epaDhaSource, epaDhaEstimated, null, null, null, null, null, null);
        }
        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean addToCatalog, Boolean fruit,
            BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, addToCatalog, fruit, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, null, null, null);
        }
        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean addToCatalog, Boolean fruit) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, addToCatalog, fruit, null, null, null, null, null);
        }

        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, null, null, null, false, null);
        }
        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, false, null);
        }
        public CoachMealDishRequest(String name, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, DishUnit unit, DishReference reference, boolean addToCatalog) {
            this(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, addToCatalog, null);
        }
        public MealDishRequest meal() {
            return new MealDishRequest(name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, unit, reference, Boolean.TRUE.equals(fruit),
                vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated,
                epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated,
                fiberGrams, fiberSource, fiberEstimated, null, saltGrams, saltSource, saltEstimated, saturatedFatGrams, saturatedFatSource, saturatedFatEstimated);
        }
    }

    public record MealResponse(
        Long id,
        String dateFormat,
        LocalDate date,
        MealType mealType,
        Integer mealSequence,
        LocalTime mealTime,
        Integer calories,
        BigDecimal proteinGrams,
        BigDecimal carbohydrateGrams,
        BigDecimal fatGrams,
        String notes,
        Integer rating,
        MealSource source,
        List<MealDishResponse> dishes,
        Integer durationMinutes,
        NutritionDtos.NutrientSummary nutrients,
        String ratingExplanation,
        BigDecimal estimatedSaturatedFatGrams,
        String saturatedFatEstimateSource) {
        public MealResponse(Long id, String dateFormat, LocalDate date, MealType mealType, Integer mealSequence, LocalTime mealTime, Integer calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, String notes, Integer rating, MealSource source, List<MealDishResponse> dishes, Integer durationMinutes) {
            this(id, dateFormat, date, mealType, mealSequence, mealTime, calories, proteinGrams, carbohydrateGrams, fatGrams, notes, rating, source, dishes, durationMinutes, null, null, null, null);
        }

        public static MealResponse from(Meal meal) {
            return new MealResponse(
                meal.getId(),
                DateTimes.formatDate(meal.getMealDate()),
                meal.getMealDate(),
                meal.getMealType(),
                meal.getMealSequence(),
                meal.getMealTime(),
                meal.getCalories(),
                meal.getProteinGrams(),
                meal.getCarbohydrateGrams(),
                meal.getFatGrams(),
                meal.getNotes(),
                meal.getRating(),
                meal.getSource(),
                meal.getDishes().stream().map(MealDishResponse::from).toList(),
                meal.getDurationMinutes(),
                com.jllado.weightcontrol.service.NutrientSummaryService.summarize(List.of(meal)),
                meal.getRatingExplanation(),
                meal.getEstimatedSaturatedFatGrams(),
                meal.getSaturatedFatEstimateSource()
            );
        }
    }

    public record MealDishResponse(Long id, int position, String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, DishUnit unit, DishReference reference,
        BigDecimal vitaminDMicrograms,
        BigDecimal omega3Milligrams,
        BigDecimal magnesiumMilligrams,
        String nutrientSource,
        Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated,
        BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated,
        BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated,
        BigDecimal saltGrams, String saltSource, Boolean saltEstimated,
        BigDecimal saturatedFatGrams, String saturatedFatSource, Boolean saturatedFatEstimated) {
        public MealDishResponse(Long id, int position, String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, DishUnit unit, DishReference reference, BigDecimal vitaminDMicrograms, BigDecimal omega3Milligrams, BigDecimal magnesiumMilligrams, String nutrientSource, Boolean nutrientsEstimated, BigDecimal epaDhaMilligrams, String epaDhaSource, Boolean epaDhaEstimated, BigDecimal alaMilligrams, String alaSource, Boolean alaEstimated, BigDecimal fiberGrams, String fiberSource, Boolean fiberEstimated) {
            this(id, position, name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, vitaminDMicrograms, omega3Milligrams, magnesiumMilligrams, nutrientSource, nutrientsEstimated, epaDhaMilligrams, epaDhaSource, epaDhaEstimated, alaMilligrams, alaSource, alaEstimated, fiberGrams, fiberSource, fiberEstimated, null, null, null, null, null, null);
        }

        public MealDishResponse(Long id, int position, String name, int calories, BigDecimal proteinGrams, BigDecimal carbohydrateGrams, BigDecimal fatGrams, BigDecimal quantity, boolean fruit, DishUnit unit, DishReference reference) {
            this(id, position, name, calories, proteinGrams, carbohydrateGrams, fatGrams, quantity, fruit, unit, reference, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        }

        public static MealDishResponse from(com.jllado.weightcontrol.domain.MealDish dish) {
            return new MealDishResponse(dish.getId(), dish.getPosition(), dish.getName(), dish.getCalories(), dish.getProteinGrams(), dish.getCarbohydrateGrams(), dish.getFatGrams(), dish.getQuantity(), dish.isFruit(), dish.getUnit(), DishReference.from(dish), dish.getVitaminDMicrograms(), dish.getOmega3Milligrams(), dish.getMagnesiumMilligrams(), dish.getNutrientSource(), dish.getNutrientsEstimated(), dish.getEpaDhaMilligrams(), dish.getEpaDhaSource(), dish.getEpaDhaEstimated(), dish.getAlaMilligrams(), dish.getAlaSource(), dish.getAlaEstimated(), dish.getFiberGrams(), dish.getFiberSource(), dish.getFiberEstimated(), dish.getSaltGrams(), dish.getSaltSource(), dish.getSaltEstimated(), dish.getSaturatedFatGrams(), dish.getSaturatedFatSource(), dish.getSaturatedFatEstimated());
        }
    }
}
