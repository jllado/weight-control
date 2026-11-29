package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.dto.MealDtos.*;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.CatalogFoodRepository;
import com.jllado.weightcontrol.repository.DishRecipeRepository;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CoachMealPreparation {
    private record Nutrients(String source, String estimated, List<String> fields) {
        Nutrients(String source, String estimated, String... fields) { this(source, estimated, List.of(fields)); }
    }
    private static final List<Nutrients> GROUPS = List.of(
        new Nutrients("nutrientSource", "nutrientsEstimated", "calories", "proteinGrams", "carbohydrateGrams",
            "fatGrams", "vitaminDMicrograms", "magnesiumMilligrams", "omega3Milligrams"),
        new Nutrients("epaDhaSource", "epaDhaEstimated", "epaDhaMilligrams"),
        new Nutrients("alaSource", "alaEstimated", "alaMilligrams"),
        new Nutrients("fiberSource", "fiberEstimated", "fiberGrams"),
        new Nutrients("saltSource", "saltEstimated", "saltGrams"),
        new Nutrients("saturatedFatSource", "saturatedFatEstimated", "saturatedFatGrams"));

    private final DishRecipeRepository recipes;
    private final CatalogFoodRepository catalog;
    private final Validator validator;
    private final ObjectMapper mapper;

    public CoachMealPreparation(DishRecipeRepository recipes, CatalogFoodRepository catalog, Validator validator, ObjectMapper mapper) {
        this.recipes = recipes;
        this.catalog = catalog;
        this.validator = validator;
        this.mapper = mapper;
    }

    public CoachMealRequest prepare(User user, Draft draft, UUID requestKey) {
        valid(draft, "Meal");
        if (draft.date().isAfter(LocalDate.now(DateTimes.USER_ZONE))) throw new BadRequestException("Meal date cannot be in the future");
        var ingredients = new ArrayList<CoachMealDishRequest>();
        for (var requested : draft.recipes()) expand(user, requested, ingredients);
        var recipeNames = new HashSet<String>();
        ingredients.forEach(food -> recipeNames.add(normalized(food.name())));
        var dishes = new ArrayList<CoachMealDishRequest>();
        for (var food : draft.foods()) {
            var name = food.catalogName() != null ? food.catalogName() : food.name();
            if (name == null || name.isBlank()) throw new BadRequestException("Supply a food name or catalogName");
            if (recipeNames.contains(normalized(name))) {
                throw problem(name, "already belongs to the selected recipe; use ingredientTotals for the total across all servings");
            }
            if (food.quantity() == null) throw problem(name, "quantity is required");
            var saved = lookup(user, name).orElse(null);
            if (food.catalogName() != null && saved == null) throw problem(name, "catalog food is no longer available");
            if (saved != null && (Boolean.TRUE.equals(food.addToCatalog())
                || (food.name() != null && !normalized(food.name()).equals(normalized(saved.getName()))))) {
                throw problem(name, "use the existing catalog food with no catalog addition");
            }
            dishes.add(portion(saved == null ? name.trim() : saved.getName(), food.quantity(), saved, food, null));
        }
        dishes.addAll(ingredients);
        if (dishes.isEmpty()) throw new BadRequestException("Select at least one food or saved recipe");
        long calories = dishes.stream().mapToLong(CoachMealDishRequest::calories).sum();
        if (calories > Integer.MAX_VALUE) throw new BadRequestException("Meal calories exceed the supported range");
        var result = new CoachMealRequest(draft.date(), draft.mealType(), (int) calories,
            dishes.stream().map(CoachMealDishRequest::proteinGrams).reduce(BigDecimal.ZERO, BigDecimal::add),
            dishes.stream().map(CoachMealDishRequest::carbohydrateGrams).reduce(BigDecimal.ZERO, BigDecimal::add),
            dishes.stream().map(CoachMealDishRequest::fatGrams).reduce(BigDecimal.ZERO, BigDecimal::add),
            draft.mealTime(), draft.notes(), draft.source(), true, List.copyOf(dishes), draft.durationMinutes(), null, 4, requestKey);
        valid(result, "Meal");
        CoachFoodNutrition.requireComplete(result.meal().dishes());
        return result;
    }

    private void expand(User user, Recipe selection, List<CoachMealDishRequest> output) {
        var recipe = recipes.findByUserAndNormalizedName(user, normalized(selection.name()))
            .orElseThrow(() -> problem(selection.name(), "saved recipe is no longer available"));
        var totals = new LinkedHashMap<String, IngredientTotal>();
        for (var override : selection.ingredientTotals()) {
            String name = normalized(override.ingredientName());
            if (override.quantity() == null && override.nutrition() == null) throw problem(name, "supply an ingredient total or missing nutrition");
            if (totals.putIfAbsent(name, override) != null) throw problem(name, "specify just one total across all servings");
            long matches = recipe.getIngredients().stream().filter(i -> normalized(i.getName()).equals(name)).count();
            if (matches != 1) throw problem(override.ingredientName(), "ingredientTotal must match one existing ingredient in " + selection.name());
        }
        for (var ingredient : recipe.getIngredients()) {
            var override = totals.get(normalized(ingredient.getName()));
            var quantity = override != null && override.quantity() != null ? override.quantity()
                : ingredient.getQuantity().multiply(selection.servings()).divide(recipe.getServings(), 3, RoundingMode.HALF_UP);
            var patch = override == null ? null : override.nutrition();
            if (patch != null && (patch.quantity() != null || patch.unit() != null || patch.name() != null
                || patch.catalogName() != null || patch.fruit() != null || patch.addToCatalog() != null)) {
                throw problem(ingredient.getName(), "ingredient nutrition accepts reference values and their sources and flags only");
            }
            var saved = data(Food.from(ingredient));
            var fallback = needsEvidence(saved) ? lookup(user, ingredient.getName())
                .filter(f -> f.getUnit() == ingredient.getUnit()).map(Food::from).map(this::data)
                .filter(f -> aligned(saved.path("reference"), f.path("reference"))).orElse(null) : null;
            output.add(portion(ingredient.getName(), quantity, ingredient, patch, fallback));
        }
    }

    private Optional<CatalogFood> lookup(User user, String name) {
        return catalog.findByUserAndNormalizedName(user, normalized(name)).filter(f -> !f.isDeleted());
    }

    private ObjectNode data(Food food) {
        return food == null ? mapper.createObjectNode() : mapper.valueToTree(food);
    }

    private static boolean needsEvidence(ObjectNode saved) {
        return GROUPS.stream().anyMatch(g -> !saved.path(g.source()).isTextual() || saved.path(g.source()).asText().isBlank()
            || !saved.hasNonNull(g.estimated()) || g.fields().stream().anyMatch(k -> !saved.path("reference").hasNonNull(k)));
    }

    // A name match alone cannot establish composition. Compare every overlapping value at the recipe reference amount.
    private static boolean aligned(JsonNode saved, JsonNode candidate) {
        for (var group : GROUPS) {
            for (var field : group.fields()) {
                if (saved.hasNonNull(field) && candidate.hasNonNull(field)
                    && saved.get(field).decimalValue().compareTo(scaled(candidate, field, saved.get("quantity").decimalValue())) != 0) return false;
            }
        }
        return true;
    }

    private CoachMealDishRequest portion(String name, BigDecimal quantity, FoodPortion saved, Food supplied, ObjectNode catalogData) {
        var old = data(saved == null ? null : Food.from(saved));
        var patch = data(supplied);
        var catalogEvidence = catalogData == null ? mapper.createObjectNode() : catalogData;
        var unit = saved == null ? supplied.unit() : saved.getUnit();
        if (unit == null || (supplied != null && supplied.unit() != null && unit != supplied.unit())) {
            throw problem(name, "supply the matching reference unit");
        }
        Boolean fruit = supplied != null && supplied.fruit() != null ? supplied.fruit() : saved == null ? null : Boolean.valueOf(saved.isFruit());
        if (fruit == null) throw problem(name, "fruit classification is required");
        var dish = mapper.createObjectNode();
        dish.put("name", name).put("quantity", quantity).put("unit", unit.name()).put("fruit", fruit)
            .put("addToCatalog", supplied != null && Boolean.TRUE.equals(supplied.addToCatalog()));
        var reference = dish.putObject("reference");
        var refQuantity = authoritative(name, "quantity", old.path("reference"), patch.path("reference"));
        if (refQuantity == null || refQuantity.signum() <= 0) throw problem(name, "positive reference quantity is required");
        reference.put("quantity", refQuantity);
        for (var group : GROUPS) completeGroup(name, group, old, patch, catalogEvidence, reference, dish);
        valid(mapper.convertValue(reference, DishReference.class), name + " reference");
        for (var group : GROUPS) {
            for (var field : group.fields()) {
                var amount = scaled(reference, field, quantity);
                putAmount(name, dish, field, amount);
            }
        }
        for (var amounts : List.of(reference, dish)) {
            var fat = amounts.path("fatGrams").decimalValue();
            if (amounts.path("saturatedFatGrams").decimalValue().compareTo(fat) > 0) throw problem(name, "saturated fat exceeds total fat");
            if (unit == DishUnit.GRAM && amounts.path("proteinGrams").decimalValue().compareTo(amounts.path("quantity").decimalValue()) > 0)
                throw problem(name, "protein exceeds the edible portion weight");
        }
        var result = mapper.convertValue(dish, CoachMealDishRequest.class);
        valid(result, name);
        return result;
    }

    private void completeGroup(String name, Nutrients group, ObjectNode old, ObjectNode patch, ObjectNode catalog,
        ObjectNode reference, ObjectNode dish) {
        var knownRef = old.path("reference");
        var suppliedRef = patch.path("reference");
        boolean usedPatch = false, usedCatalog = false;
        for (var field : group.fields()) {
            var value = authoritative(name, field, knownRef, suppliedRef);
            if (!knownRef.hasNonNull(field)) {
                if (value != null) usedPatch = true;
                else if (catalog.path("reference").hasNonNull(field)) {
                    value = scaled(catalog.path("reference"), field, reference.get("quantity").decimalValue());
                    usedCatalog = true;
                }
            }
            if (value == null) throw problem(name, "missing " + field + " for its reference portion");
            putAmount(name, reference, field, value);
        }
        String source = text(old, group.source());
        Boolean estimated = flag(old, group.estimated());
        var suppliedSource = text(patch, group.source());
        var suppliedFlag = flag(patch, group.estimated());
        if (usedPatch && (suppliedSource == null || suppliedFlag == null)) {
            throw problem(name, "supply " + group.source() + " and " + group.estimated() + " for the missing values");
        }
        if (!usedPatch && ((source != null && suppliedSource != null && !source.equals(suppliedSource))
            || (estimated != null && suppliedFlag != null && !estimated.equals(suppliedFlag)))) {
            throw problem(name, "saved " + group.source() + " or estimate flag changed");
        }
        source = combine(source, suppliedSource);
        estimated = mergeFlag(estimated, suppliedFlag);
        if (usedCatalog || source == null || estimated == null) {
            if ((source == null || estimated == null) && group.fields().stream()
                .anyMatch(k -> knownRef.hasNonNull(k) && !catalog.path("reference").hasNonNull(k))) {
                throw problem(name, "supply " + group.source() + " and " + group.estimated() + " for the saved values");
            }
            var catalogSource = text(catalog, group.source());
            var catalogFlag = flag(catalog, group.estimated());
            if (usedCatalog && (catalogSource == null || catalogFlag == null)) {
                throw problem(name, "catalog evidence lacks " + group.source() + " or " + group.estimated());
            }
            source = combine(source, catalogSource);
            estimated = mergeFlag(estimated, catalogFlag);
        }
        if (source == null || estimated == null) throw problem(name, "missing " + group.source() + " or " + group.estimated());
        dish.put(group.source(), source).put(group.estimated(), estimated);
    }

    private static BigDecimal authoritative(String name, String field, JsonNode known, JsonNode supplied) {
        var saved = known.hasNonNull(field) ? known.get(field).decimalValue() : null;
        var next = supplied.hasNonNull(field) ? supplied.get(field).decimalValue() : null;
        if (saved != null && next != null && saved.compareTo(next) != 0) throw problem(name, "saved reference " + field + " changed");
        return saved == null ? next : saved;
    }
    private static BigDecimal scaled(JsonNode reference, String field, BigDecimal quantity) {
        return reference.get(field).decimalValue().multiply(quantity).divide(reference.get("quantity").decimalValue(),
            field.equals("calories") ? 0 : 2, RoundingMode.HALF_UP);
    }
    private static void putAmount(String name, ObjectNode node, String field, BigDecimal amount) {
        if (field.equals("calories")) {
            if (amount.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) throw problem(name, "calories exceed the supported range");
            node.put(field, amount.intValueExact());
        } else node.put(field, amount);
    }
    private static String text(JsonNode node, String key) {
        return node.hasNonNull(key) && !node.get(key).asText().isBlank() ? node.get(key).asText() : null;
    }
    private static Boolean flag(JsonNode node, String key) {
        return node.hasNonNull(key) ? node.get(key).booleanValue() : null;
    }
    private static String combine(String original, String additional) {
        if (original == null) return additional;
        if (additional == null || original.equals(additional)) return original;
        return additional.contains(original) ? additional : original + "; " + additional;
    }
    private static Boolean mergeFlag(Boolean original, Boolean additional) {
        if (additional == null) return original;
        return Boolean.TRUE.equals(original) || additional;
    }
    private <T> void valid(T value, String name) {
        validator.validate(value).stream().findFirst().ifPresent(v -> {
            throw problem(name, v.getPropertyPath() + " " + v.getMessage());
        });
    }
    private static String normalized(String name) { return name.trim().toLowerCase(Locale.ROOT); }
    private static BadRequestException problem(String name, String detail) { return new BadRequestException(name + ": " + detail); }
}
