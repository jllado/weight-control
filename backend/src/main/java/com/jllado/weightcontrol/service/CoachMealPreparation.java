package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.dto.MealDtos.*;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.CatalogFoodRepository;
import com.jllado.weightcontrol.repository.DishRecipeRepository;
import com.jllado.weightcontrol.repository.MealRepository;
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

    private static final String RECIPE_SUBSTITUTION = "For a substitution, remove the affected recipe from draft.recipes, "
        + "list all its actually eaten foods and portions once in draft.foods, and retry automatically using the user's details.";

    private final DishRecipeRepository recipes;
    private final CatalogFoodRepository catalog;
    private final MealRepository meals;
    private final Validator validator;
    private final ObjectMapper mapper;

    public CoachMealPreparation(DishRecipeRepository recipes, CatalogFoodRepository catalog, MealRepository meals,
                                Validator validator, ObjectMapper mapper) {
        this.recipes = recipes;
        this.catalog = catalog;
        this.meals = meals;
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
                throw problem(name, "already belongs to the selected recipe. Put its total across servings in ingredientTotals "
                    + "and remove the duplicate food. " + RECIPE_SUBSTITUTION);
            }
            if (food.quantity() == null) throw problem(name, "quantity is required");
            var saved = lookup(user, name).orElse(null);
            if (food.catalogName() != null && saved == null) throw problem(name, "catalog food is no longer available");
            if (saved != null) {
                if (food.name() != null && !normalized(food.name()).equals(normalized(saved.getName())))
                    throw problem(name, "catalogName must identify the food eaten. Use its own matching catalog entry or supply the actual food independently in draft.foods and retry.");
                if (Boolean.TRUE.equals(food.addToCatalog())) throw problem(name, "use the existing catalog food with no catalog addition");
            }
            dishes.add(portion(saved == null ? name.trim() : saved.getName(), food.quantity(), saved, food, List.of()));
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
            .orElseThrow(() -> problem(selection.name(), "saved recipe is no longer available. Remove this recipe, "
                + "list the known foods and portions once in draft.foods, and retry automatically."));
        var totals = new LinkedHashMap<String, IngredientTotal>();
        for (var override : selection.ingredientTotals()) {
            String name = normalized(override.ingredientName());
            if (override.quantity() == null && override.nutrition() == null) throw problem(name, "supply an ingredient total or missing nutrition");
            if (totals.putIfAbsent(name, override) != null) throw problem(name, "specify just one total across all servings");
            long matches = recipe.getIngredients().stream().filter(i -> normalized(i.getName()).equals(name)).count();
            if (matches != 1) throw problem(override.ingredientName(),
                "ingredientTotal must match one existing ingredient in " + selection.name() + ". " + RECIPE_SUBSTITUTION);
        }
        for (var ingredient : recipe.getIngredients()) {
            var override = totals.get(normalized(ingredient.getName()));
            var quantity = override != null && override.quantity() != null ? override.quantity()
                : ingredient.getQuantity().multiply(selection.servings()).divide(recipe.getServings(), 3, RoundingMode.HALF_UP);
            var patch = override == null ? null : override.nutrition();
            if (patch != null) checkIngredientDetails(ingredient, quantity, patch);
            output.add(portion(ingredient.getName(), quantity, ingredient, patch, ingredientEvidence(user, ingredient)));
        }
    }

    private List<ObjectNode> ingredientEvidence(User user, RecipeIngredient ingredient) {
        var saved = data(Food.from(ingredient));
        if (!needsEvidence(saved, null)) return List.of();
        var reference = saved.path("reference");
        var candidates = new ArrayList<ObjectNode>();
        var catalogMatch = lookup(user, ingredient.getName()).filter(food -> food.getUnit() == ingredient.getUnit() && food.isFruit() == ingredient.isFruit())
            .map(Food::from).map(this::data).filter(food -> aligned(reference, food.path("reference"))).orElse(null);
        if (catalogMatch != null) {
            candidates.add(catalogMatch);
            if (!needsEvidence(saved, catalogMatch)) return candidates;
        }

        // Historical servings need the recipe's macronutrient profile to distinguish same-name foods.
        if (!hasMacronutrients(reference)) return candidates;
        meals.findDishEvidence(user, normalized(ingredient.getName()), ingredient.getUnit()).stream()
            .filter(food -> food.isFruit() == ingredient.isFruit())
            .map(Food::from).map(this::data).filter(food -> hasMacronutrients(food.path("reference")))
            .filter(food -> aligned(reference, food.path("reference"))).forEachOrdered(candidates::add);
        return candidates;
    }

    private static boolean hasMacronutrients(JsonNode reference) {
        return reference.hasNonNull("proteinGrams") && reference.hasNonNull("carbohydrateGrams") && reference.hasNonNull("fatGrams");
    }

    private static void checkIngredientDetails(RecipeIngredient ingredient, BigDecimal total, Food patch) {
        var name = ingredient.getName();
        if ((patch.name() != null && !normalized(patch.name()).equals(normalized(name)))
            || (patch.catalogName() != null && !normalized(patch.catalogName()).equals(normalized(name)))) {
            throw problem(name, "ingredient patch names a different food. " + RECIPE_SUBSTITUTION);
        }
        if (patch.quantity() != null && patch.quantity().compareTo(total) != 0)
            throw problem(name, "ingredient quantity must match the total across all selected servings");
        if (patch.fruit() != null && patch.fruit() != ingredient.isFruit())
            throw problem(name, "saved ingredient fruit classification changed");
        if (Boolean.TRUE.equals(patch.addToCatalog()))
            throw problem(name, "a saved recipe ingredient cannot be added to the catalog from an ingredient patch");
    }

    private Optional<CatalogFood> lookup(User user, String name) {
        return catalog.findByUserAndNormalizedName(user, normalized(name)).filter(f -> !f.isDeleted());
    }

    private ObjectNode data(Food food) {
        return food == null ? mapper.createObjectNode() : mapper.valueToTree(food);
    }

    private static boolean needsEvidence(ObjectNode saved, ObjectNode candidate) {
        for (var group : GROUPS) {
            var savedFlag = flag(saved, group.estimated());
            boolean documented = text(saved, group.source()) != null && savedFlag != null;
            for (var field : group.fields()) {
                boolean hasSavedValue = saved.path("reference").hasNonNull(field);
                if (hasSavedValue && documented) continue;
                if (candidate == null || !supports(candidate, group, field, hasSavedValue ? savedFlag : null)) return true;
            }
        }
        return false;
    }

    private static boolean supports(ObjectNode row, Nutrients group, String field, Boolean savedFlag) {
        var estimate = flag(row, group.estimated());
        return row.path("reference").hasNonNull(field) && text(row, group.source()) != null
            && estimate != null && (savedFlag == null || savedFlag.equals(estimate));
    }

    // A name match alone cannot establish composition. Compare every overlapping value at the recipe reference amount.
    private static boolean aligned(JsonNode saved, JsonNode candidate) {
        if (!saved.hasNonNull("quantity") || !candidate.hasNonNull("quantity") || candidate.get("quantity").decimalValue().signum() <= 0) return false;
        boolean overlap = false;
        for (var group : GROUPS) {
            for (var field : group.fields()) {
                if (saved.hasNonNull(field) && candidate.hasNonNull(field)) {
                    overlap = true;
                    if (saved.get(field).decimalValue().compareTo(scaled(candidate, field, saved.get("quantity").decimalValue())) != 0) return false;
                }
            }
        }
        return overlap;
    }

    private CoachMealDishRequest portion(String name, BigDecimal quantity, FoodPortion saved, Food supplied, List<ObjectNode> evidence) {
        var old = data(saved == null ? null : Food.from(saved));
        var patch = data(supplied);
        var unit = saved == null ? supplied.unit() : saved.getUnit();
        if (unit == null) throw problem(name, "supply the food's reference unit");
        if (supplied != null && supplied.unit() != null && unit != supplied.unit()) {
            throw problem(name, "use the saved unit " + unit + " for both the eaten quantity and reference. "
                + (saved instanceof RecipeIngredient ? RECIPE_SUBSTITUTION : "Retry with the portions expressed in that unit."));
        }
        Boolean fruit = supplied != null && supplied.fruit() != null ? supplied.fruit() : saved == null ? null : Boolean.valueOf(saved.isFruit());
        if (fruit == null) throw problem(name, "fruit classification is required");
        var dish = mapper.createObjectNode();
        dish.put("name", name).put("quantity", quantity).put("unit", unit.name()).put("fruit", fruit)
            .put("addToCatalog", supplied != null && Boolean.TRUE.equals(supplied.addToCatalog()));
        var reference = dish.putObject("reference");
        var savedQuantity = saved == null ? null : saved.getReferenceQuantity();
        var suppliedQuantity = supplied != null && supplied.reference() != null ? supplied.reference().quantity() : null;
        if (savedQuantity != null && suppliedQuantity != null && savedQuantity.compareTo(suppliedQuantity) != 0)
            throw problem(name, "use the saved reference quantity of " + savedQuantity + " " + unit
                + " for missing nutrient values. Keep the eaten quantity in quantity and retry automatically.");
        var refQuantity = savedQuantity != null ? savedQuantity : suppliedQuantity;
        if (refQuantity == null || refQuantity.signum() <= 0) throw problem(name, "positive reference quantity is required");
        reference.put("quantity", refQuantity);
        var missing = new LinkedHashSet<String>();
        for (var group : GROUPS) completeGroup(name, group, old, patch, evidence, reference, dish, saved instanceof CatalogFood, missing);
        if (!missing.isEmpty()) {
            var destination = saved instanceof RecipeIngredient ? "the matching ingredientTotals entry's nutrition" : "this draft.foods entry";
            throw problem(name, "missing " + String.join(", ", missing) + " for " + refQuantity.toPlainString() + " " + unit
                + ". Fill only the missing fields in " + destination + " using supported values or sourced, labeled estimates for that reference,"
                + " then retry automatically with the user's existing foods and portions.");
        }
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

    private static void completeGroup(String name, Nutrients group, ObjectNode old, ObjectNode patch, List<ObjectNode> evidence,
        ObjectNode reference, ObjectNode dish, boolean catalogFood, Set<String> missing) {
        var knownRef = old.path("reference");
        var suppliedRef = patch.path("reference");
        var savedSource = text(old, group.source());
        var savedFlag = flag(old, group.estimated());
        var suppliedSource = text(patch, group.source());
        var suppliedFlag = flag(patch, group.estimated());
        boolean differentFlag = savedFlag != null && suppliedFlag != null && !savedFlag.equals(suppliedFlag);
        if (!catalogFood && differentFlag && group.fields().stream().allMatch(knownRef::hasNonNull))
            throw problem(name, "saved " + group.estimated() + " flag changed");

        var sources = new LinkedHashSet<String>();
        boolean estimated = false;
        for (var field : group.fields()) {
            boolean hasSavedValue = knownRef.hasNonNull(field);
            var suppliedValue = suppliedRef.hasNonNull(field) ? suppliedRef.get(field).decimalValue() : null;
            var value = hasSavedValue ? knownRef.get(field).decimalValue() : suppliedValue;
            boolean differentValue = hasSavedValue && suppliedValue != null && value.compareTo(suppliedValue) != 0;
            if (differentValue && !catalogFood)
                throw problem(name, "saved reference " + field + " changed. Omit known values from the ingredient's nutrition and retry. " + RECIPE_SUBSTITUTION);
            String source = hasSavedValue ? savedSource : null;
            Boolean estimate = hasSavedValue ? savedFlag : null;
            if (source == null || estimate == null) {
                // Candidates share the recipe's overlapping values and are ordered catalog first, then newest logged serving.
                var match = evidence.stream().filter(row -> supports(row, group, field, hasSavedValue ? savedFlag : null)).findFirst();
                if (match.isPresent()) {
                    var row = match.get();
                    if (!hasSavedValue) value = scaled(row.path("reference"), field, reference.get("quantity").decimalValue());
                    if (source == null) source = text(row, group.source());
                    if (estimate == null) estimate = flag(row, group.estimated());
                } else {
                    boolean incompatibleFlag = hasSavedValue && differentFlag;
                    if (incompatibleFlag && !catalogFood) throw problem(name, "saved " + group.estimated() + " flag changed");
                    if (!incompatibleFlag && !differentValue) {
                        if (source == null) source = suppliedSource;
                        if (estimate == null) estimate = suppliedFlag;
                    }
                }
            }
            if (value == null) missing.add("reference." + field);
            if (source == null) missing.add(group.source() + " for " + field);
            if (estimate == null) missing.add(group.estimated() + " for " + field);
            if (value == null || source == null || estimate == null) continue;
            putAmount(name, reference, field, value);
            sources.add(source);
            estimated |= estimate;
        }
        dish.put(group.source(), String.join("; ", sources)).put(group.estimated(), estimated);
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
    private <T> void valid(T value, String name) {
        validator.validate(value).stream().findFirst().ifPresent(v -> {
            throw problem(name, v.getPropertyPath() + " " + v.getMessage());
        });
    }
    private static String normalized(String name) { return name.trim().toLowerCase(Locale.ROOT); }
    private static BadRequestException problem(String name, String detail) { return new BadRequestException(name + ": " + detail); }
}
