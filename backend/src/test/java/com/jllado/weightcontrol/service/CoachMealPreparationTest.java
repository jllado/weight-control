package com.jllado.weightcontrol.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.*;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.*;

class CoachMealPreparationTest {
    static final ValidatorFactory validation = Validation.buildDefaultValidatorFactory();
    static final ObjectMapper json = new ObjectMapper();
    final DishRecipeRepository recipes = mock(DishRecipeRepository.class);
    final CatalogFoodRepository catalog = mock(CatalogFoodRepository.class);
    final MealRepository meals = mock(MealRepository.class);
    final CoachMealPreparation service = new CoachMealPreparation(recipes, catalog, meals, validation.getValidator(), json);
    final User owner = new User();
    final UUID key = UUID.randomUUID();

    @AfterAll static void closeValidator() { validation.close(); }

    @Test void replacesRecipeIngredientWithTotalForBothServingsAndPreservesOtherRows() {
        var recipe = new DishRecipe();
        recipe.setServings(new BigDecimal("4"));
        var milk = ingredient("Protein milk", "1000", DishUnit.MILLILITRE);
        var cereal = ingredient("Cereal flakes", "80", DishUnit.GRAM);
        var oats = ingredient("Oats", "160", DishUnit.GRAM);
        recipe.setIngredients(List.of(milk, cereal, oats));
        when(recipes.findByUserAndNormalizedName(owner, "milk recipe")).thenReturn(Optional.of(recipe));

        var source = new Recipe("Milk recipe", new BigDecimal("2"),
            List.of(new IngredientTotal("Cereal flakes", new BigDecimal("60"), null)));
        var result = service.prepare(owner, draft(List.of(), List.of(source)), key);
        assertThat(result.dishes()).extracting(d -> d.quantity().stripTrailingZeros().toPlainString())
            .containsExactly("500", "60", "80");
        assertThat(result.dishes()).extracting(d -> d.calories()).containsExactly(505, 61, 81);
        assertThat(result.calories()).isEqualTo(647);
        assertThat(result.proteinGrams()).isEqualByComparingTo("25.6");
        assertThat(result.mealTime()).isEqualTo(LocalTime.of(23, 30));
        assertThat(result.confirmed()).isTrue();
        assertThat(result.requestKey()).isEqualTo(key);
        assertThat(cereal.getQuantity()).isEqualByComparingTo("80");

        var duplicate = new Food("Cereal flakes", null, DishUnit.GRAM, BigDecimal.TEN, null, false, false,
            null, null, null, null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(duplicate), List.of(source)), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("ingredientTotals");
        var stale = new Recipe("Milk recipe", BigDecimal.ONE,
            List.of(new IngredientTotal("Removed flakes", BigDecimal.TEN, null)));
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(), List.of(stale)), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("Removed flakes")
            .hasMessageContaining("draft.foods").hasMessageContaining("once").hasMessageContaining("retry");
    }

    @Test void fillsOnlyMissingRecipeEvidenceFromAlignedOwnedCatalogAndRequiresUnsupportedGaps() {
        var saved = ingredient("Flakes", "30", DishUnit.GRAM);
        saved.setReferenceSaltGrams(null);
        saved.setSaltSource(null);
        saved.setSaltEstimated(null);
        var recipe = new DishRecipe();
        recipe.setIngredients(List.of(saved));
        recipe.setServings(BigDecimal.ONE);
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));
        var source = new Recipe("Breakfast", BigDecimal.ONE, List.of());
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(), List.of(source)), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("Flakes").hasMessageContaining("saltGrams")
            .hasMessageContaining("100 GRAM").hasMessageContaining("saltSource").hasMessageContaining("saltEstimated")
            .hasMessageContaining("ingredientTotals").hasMessageContaining("retry");
        var matching = new CatalogFood();
        setFood(matching, "Flakes", "100", DishUnit.GRAM);
        matching.setReferenceSaltGrams(new BigDecimal("1.25"));
        matching.setSaltSource("Catalog salt label");
        when(catalog.findByUserAndNormalizedName(owner, "flakes")).thenReturn(Optional.of(matching));
        var dish = service.prepare(owner, draft(List.of(), List.of(source)), key).dishes().getFirst();
        assertThat(dish.saltGrams()).isEqualByComparingTo("0.38");
        assertThat(dish.saltSource()).isEqualTo("Catalog salt label");
        assertThat(saved.getReferenceSaltGrams()).isNull();

        var conflict = json.convertValue(java.util.Map.of("reference", java.util.Map.of("calories", 4)), Food.class);
        var edit = new Recipe("Breakfast", BigDecimal.ONE, List.of(new IngredientTotal("Flakes", null, conflict)));
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(), List.of(edit)), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("calories");
        matching.setDeleted(true);
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(Food.catalog("Flakes", BigDecimal.ONE)), List.of()), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("Flakes");
    }

    @Test void standaloneCatalogFoodKeepsKnownValuesAndSourcesAndFillsOnlyItsReferenceGaps() {
        var beans = new CatalogFood();
        setFood(beans, "White beans", "100", DishUnit.GRAM);
        beans.setReferenceOmega3Milligrams(null);
        beans.setReferenceFiberGrams(null);
        when(catalog.findByUserAndNormalizedName(owner, "white beans")).thenReturn(Optional.of(beans));

        ObjectNode input = json.valueToTree(Food.from(beans));
        input.put("catalogName", "White beans").put("quantity", 575);
        input.put("nutrientSource", "Comparable cooked beans").put("nutrientsEstimated", true)
            .put("saltSource", "Unused salt estimate").put("saltEstimated", true)
            .put("fiberSource", "Cooked bean fiber data").put("fiberEstimated", true);
        ((ObjectNode) input.get("reference")).put("calories", 150).put("saltGrams", 2)
            .put("omega3Milligrams", 4).put("fiberGrams", 5);

        var result = service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key);
        var dish = result.dishes().getFirst();
        assertThat(dish.reference().calories()).isEqualTo(101);
        assertThat(result.calories()).isEqualTo(581);
        assertThat(dish.reference().saltGrams()).isEqualByComparingTo("1");
        assertThat(dish.saltGrams()).isEqualByComparingTo("5.75");
        assertThat(dish.saltSource()).isEqualTo("Fixture salt");
        assertThat(dish.saltEstimated()).isFalse();
        assertThat(dish.reference().omega3Milligrams()).isEqualByComparingTo("4");
        assertThat(dish.omega3Milligrams()).isEqualByComparingTo("23");
        assertThat(dish.nutrientSource().split("; ")).containsExactly("Fixture label", "Comparable cooked beans");
        assertThat(dish.nutrientsEstimated()).isTrue();
        assertThat(dish.fiberGrams()).isEqualByComparingTo("28.75");
        assertThat(dish.fiberSource()).isEqualTo("Cooked bean fiber data");
        assertThat(dish.fiberEstimated()).isTrue();
        assertThat(beans.getReferenceOmega3Milligrams()).isNull();
        assertThat(beans.getReferenceFiberGrams()).isNull();
        assertThat(beans.getReferenceCalories()).isEqualTo(101);
    }

    @Test void standaloneCatalogFoodRequiresCompatibleIdentityUnitsAndReferenceBasis() {
        var beans = new CatalogFood();
        setFood(beans, "White beans", "100", DishUnit.GRAM);
        beans.setReferenceOmega3Milligrams(null);
        when(catalog.findByUserAndNormalizedName(owner, "white beans")).thenReturn(Optional.of(beans));
        ObjectNode input = json.valueToTree(Food.from(beans));
        input.put("catalogName", "White beans").put("quantity", 575).put("name", "Lentils");
        ((ObjectNode) input.get("reference")).put("omega3Milligrams", 4);
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("White beans");

        input.put("name", "White beans").put("unit", "MILLILITRE");
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("GRAM");
        input.put("unit", "GRAM");
        ((ObjectNode) input.get("reference")).put("quantity", 575);
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("100").hasMessageContaining("reference");
    }

    @Test void preservesAnExplicitFruitClassificationForTheConsumedCatalogFood() {
        var pear = new CatalogFood();
        setFood(pear, "Pear", "100", DishUnit.GRAM);
        when(catalog.findByUserAndNormalizedName(owner, "pear")).thenReturn(Optional.of(pear));
        ObjectNode input = json.valueToTree(Food.from(pear));
        input.put("fruit", true);
        var meal = service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key);
        assertThat(meal.dishes().getFirst().fruit()).isTrue();
        assertThat(pear.isFruit()).isFalse();
    }

    @Test void conflictingEstimateCannotSupplyProvenanceForADifferentSavedValue() {
        var beans = new CatalogFood();
        setFood(beans, "White beans", "100", DishUnit.GRAM);
        beans.setFiberSource(null);
        when(catalog.findByUserAndNormalizedName(owner, "white beans")).thenReturn(Optional.of(beans));
        ObjectNode input = json.valueToTree(Food.from(beans));
        input.put("quantity", 575).put("fiberSource", "Estimate for a different fiber value");
        ((ObjectNode) input.get("reference")).put("fiberGrams", 8);
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(json.convertValue(input, Food.class)), List.of()), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("fiberSource").hasMessageContaining("fiberGrams");
    }

    @Test void rejectsFutureDateAndEmptyRoster() {
        var empty = draft(List.of(), List.of());
        assertThatThrownBy(() -> service.prepare(owner, empty, key)).isInstanceOf(BadRequestException.class);
        var future = new Draft(LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(1), empty.mealType(),
            empty.mealTime(), empty.source(), null, null, List.of(), List.of(), List.of());
        assertThatThrownBy(() -> service.prepare(owner, future, key)).isInstanceOf(BadRequestException.class)
            .hasMessageContaining("future");
    }

    @Test void explicitEstimateFillsARecipeGapAndRetainsOtherSources() {
        var recipe = new DishRecipe();
        var ingredient = ingredient("Noodles", "100", DishUnit.GRAM);
        ingredient.setReferenceOmega3Milligrams(null);
        recipe.setIngredients(List.of(ingredient));
        recipe.setServings(BigDecimal.ONE);
        when(recipes.findByUserAndNormalizedName(owner, "yakisoba")).thenReturn(Optional.of(recipe));
        var estimate = json.convertValue(java.util.Map.of(
            "reference", java.util.Map.of("omega3Milligrams", 12.34),
            "nutrientSource", "Comparable noodle composition", "nutrientsEstimated", true), Food.class);
        var selection = new Recipe("Yakisoba", new BigDecimal(".667"), List.of(new IngredientTotal("Noodles", null, estimate)));
        var dish = service.prepare(owner, draft(List.of(), List.of(selection)), key).dishes().getFirst();
        assertThat(dish.omega3Milligrams()).isEqualByComparingTo("8.23");
        assertThat(dish.reference().omega3Milligrams()).isEqualByComparingTo("12.34");
        assertThat(dish.nutrientSource()).contains("Fixture label", "Comparable noodle composition");
        assertThat(dish.nutrientsEstimated()).isTrue();
        assertThat(dish.saltSource()).isEqualTo("Fixture salt");
        assertThat(dish.saltEstimated()).isFalse();
    }

    @Test void fullIngredientPatchesFillOnlyMissingCerealSubtypesAndPreserveAllSavedEvidence() {
        var milk = ingredient("Protein milk", "250", DishUnit.MILLILITRE);
        var cereal = ingredient("Whole-wheat cereal", "30", DishUnit.GRAM);
        cereal.setReferenceEpaDhaMilligrams(null); cereal.setEpaDhaSource(null); cereal.setEpaDhaEstimated(null);
        cereal.setReferenceAlaMilligrams(null); // A leftover label without a value is not evidence for the new estimate.
        var recipe = new DishRecipe();
        recipe.setServings(BigDecimal.ONE);
        recipe.setIngredients(List.of(milk, cereal));
        when(recipes.findByUserAndNormalizedName(owner, "cereal with milk")).thenReturn(Optional.of(recipe));

        ObjectNode milkPatch = json.valueToTree(Food.from(milk));
        milkPatch.put("quantity", 500).put("name", "protein milk").put("catalogName", "Protein milk")
            .put("nutrientSource", "Milk package").put("saltSource", "Milk package sodium");
        ObjectNode cerealPatch = json.valueToTree(Food.from(cereal));
        cerealPatch.put("quantity", 60).put("nutrientSource", "Package reference").put("fiberSource", "Package fiber")
            .put("saltSource", "Package salt").put("saturatedFatSource", "Package saturated fat")
            .put("epaDhaSource", "Cereal ingredient estimate").put("epaDhaEstimated", true)
            .put("alaSource", "Comparable grain").put("alaEstimated", true);
        ((ObjectNode) cerealPatch.get("reference")).put("epaDhaMilligrams", 0).put("alaMilligrams", new BigDecimal("12.50"));
        var selection = new Recipe("Cereal with milk", BigDecimal.valueOf(2), List.of(
            new IngredientTotal("Protein milk", null, json.convertValue(milkPatch, Food.class)),
            new IngredientTotal("Whole-wheat cereal", BigDecimal.valueOf(60), json.convertValue(cerealPatch, Food.class))));

        var dishes = service.prepare(owner, draft(List.of(), List.of(selection)), key).dishes();
        assertThat(dishes).extracting(d -> d.name()).containsExactly("Protein milk", "Whole-wheat cereal");
        assertThat(dishes.getFirst().quantity()).isEqualByComparingTo("500");
        assertThat(dishes.getFirst().nutrientSource()).isEqualTo("Fixture label");
        assertThat(dishes.getFirst().saltSource()).isEqualTo("Fixture salt");
        var flakes = dishes.getLast();
        assertThat(flakes.quantity()).isEqualByComparingTo("60");
        assertThat(flakes.nutrientSource()).isEqualTo("Fixture label");
        assertThat(flakes.fiberSource()).isEqualTo("Fixture fiber");
        assertThat(flakes.saltSource()).isEqualTo("Fixture salt");
        assertThat(flakes.saturatedFatSource()).isEqualTo("Fixture saturated fat");
        assertThat(flakes.nutrientsEstimated()).isFalse();
        assertThat(flakes.epaDhaMilligrams()).isEqualByComparingTo("0");
        assertThat(flakes.epaDhaSource()).isEqualTo("Cereal ingredient estimate");
        assertThat(flakes.epaDhaEstimated()).isTrue();
        assertThat(flakes.alaMilligrams()).isEqualByComparingTo("7.50");
        assertThat(flakes.alaSource()).isEqualTo("Comparable grain");
        assertThat(cereal.getReferenceAlaMilligrams()).isNull();
        assertThat(milk.getQuantity()).isEqualByComparingTo("250");
    }

    @Test void ingredientPatchesRejectChangedIdentityPortionClassificationFlagsAndReference() {
        var cereal = ingredient("Flakes", "30", DishUnit.GRAM);
        var recipe = new DishRecipe();
        recipe.setIngredients(List.of(cereal));
        recipe.setServings(BigDecimal.ONE);
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));
        for (var fields : List.of(
            java.util.Map.of("name", "Rice"), java.util.Map.of("catalogName", "Rice"), java.util.Map.of("quantity", 30),
            java.util.Map.of("unit", "SERVING"), java.util.Map.of("fruit", true), java.util.Map.of("addToCatalog", true),
            java.util.Map.of("saltEstimated", true), java.util.Map.of("reference", java.util.Map.of("quantity", 60)),
            java.util.Map.of("reference", java.util.Map.of("fiberGrams", 3)))) {
            var patch = json.convertValue(fields, Food.class);
            var selection = new Recipe("Breakfast", BigDecimal.ONE, List.of(new IngredientTotal("Flakes", BigDecimal.valueOf(60), patch)));
            assertThatThrownBy(() -> service.prepare(owner, draft(List.of(), List.of(selection)), key))
                .as("conflicting %s", fields).isInstanceOf(BadRequestException.class).hasMessageContaining("Flakes");
        }
    }

    @Test void fillMissingProvenanceWithoutReplacingItsKnownCounterpart() {
        var cereal = ingredient("Flakes", "30", DishUnit.GRAM);
        cereal.setSaltEstimated(null);
        cereal.setFiberSource(null);
        var recipe = new DishRecipe();
        recipe.setServings(BigDecimal.ONE);
        recipe.setIngredients(List.of(cereal));
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));
        var patch = json.convertValue(java.util.Map.of("saltSource", "Paraphrased salt label", "saltEstimated", false,
            "fiberSource", "Original package scan", "fiberEstimated", false), Food.class);
        var selection = new Recipe("Breakfast", BigDecimal.ONE, List.of(new IngredientTotal("Flakes", null, patch)));
        var dish = service.prepare(owner, draft(List.of(), List.of(selection)), key).dishes().getFirst();
        assertThat(dish.saltSource()).isEqualTo("Fixture salt");
        assertThat(dish.saltEstimated()).isFalse();
        assertThat(dish.fiberSource()).isEqualTo("Original package scan");
        assertThat(dish.fiberEstimated()).isFalse();
    }

    @Test void refusesCatalogAttributionWhenCatalogLacksTheValue() {
        var recipe = new DishRecipe();
        var ingredient = ingredient("Flakes", "100", DishUnit.GRAM);
        ingredient.setSaltSource(null);
        recipe.setIngredients(List.of(ingredient));
        recipe.setServings(BigDecimal.ONE);
        var catalogFood = new CatalogFood();
        setFood(catalogFood, "Flakes", "100", DishUnit.GRAM);
        catalogFood.setReferenceSaltGrams(null);
        when(catalog.findByUserAndNormalizedName(owner, "flakes")).thenReturn(Optional.of(catalogFood));
        when(recipes.findByUserAndNormalizedName(owner, "cereal")).thenReturn(Optional.of(recipe));
        var selection = new Recipe("Cereal", BigDecimal.ONE, List.of());
        assertThatThrownBy(() -> service.prepare(owner, draft(List.of(), List.of(selection)), key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("saltSource");
    }

    @Test void usesAnAlignedLoggedIngredientToCompleteAnOlderRecipe() {
        var flakes = ingredient("Flakes", "20", DishUnit.GRAM);
        flakes.setReferenceEpaDhaMilligrams(null);
        flakes.setEpaDhaSource(null);
        flakes.setEpaDhaEstimated(null);
        var recipe = new DishRecipe();
        recipe.setServings(BigDecimal.ONE);
        recipe.setIngredients(List.of(flakes));
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));

        var different = new MealDish();
        setFood(different, "Flakes", "40", DishUnit.GRAM);
        different.setReferenceProteinGrams(new BigDecimal("8"));
        var matching = new MealDish();
        setFood(matching, "Flakes", "30", DishUnit.GRAM);
        matching.setReferenceEpaDhaMilligrams(new BigDecimal("5"));
        matching.setEpaDhaSource("Recorded manufacturer estimate");
        matching.setEpaDhaEstimated(true);
        when(meals.findDishEvidence(owner, "flakes", DishUnit.GRAM)).thenReturn(List.of(different, matching));
        var selection = new Recipe("Breakfast", new BigDecimal("2"),
            List.of(new IngredientTotal("Flakes", new BigDecimal("60"), null)));
        var input = draft(List.of(), List.of(selection));

        var result = service.prepare(owner, input, key).dishes().getFirst();
        assertThat(result.quantity()).isEqualByComparingTo("60");
        assertThat(result.epaDhaMilligrams()).isEqualByComparingTo("3");
        assertThat(result.epaDhaSource()).isEqualTo("Recorded manufacturer estimate");
        assertThat(result.epaDhaEstimated()).isTrue();
        assertThat(result.nutrientSource()).isEqualTo(flakes.getNutrientSource());
        assertThat(flakes.getReferenceEpaDhaMilligrams()).isNull();
        when(meals.findDishEvidence(owner, "flakes", DishUnit.GRAM)).thenReturn(List.of(different));
        assertThatThrownBy(() -> service.prepare(owner, input, key))
            .isInstanceOf(BadRequestException.class).hasMessageContaining("epaDhaMilligrams");
    }

    @Test void fillsEachGapFromTheFirstQualifiedSourceAndIgnoresRedundantEstimates() {
        var flakes = ingredient("Flakes", "50", DishUnit.GRAM);
        flakes.setReferenceAlaMilligrams(null);
        flakes.setReferenceEpaDhaMilligrams(null);
        flakes.setReferenceSaltGrams(null);
        flakes.setFiberSource(null);
        var recipe = new DishRecipe();
        recipe.setServings(BigDecimal.ONE);
        recipe.setIngredients(List.of(flakes));
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));

        var label = new CatalogFood();
        setFood(label, "Flakes", "100", DishUnit.GRAM);
        label.setReferenceAlaMilligrams(new BigDecimal("12"));
        label.setAlaSource("Manufacturer ALA label");
        label.setReferenceEpaDhaMilligrams(null);
        label.setSaltEstimated(null);
        label.setReferenceFiberGrams(null);
        when(catalog.findByUserAndNormalizedName(owner, "flakes")).thenReturn(Optional.of(label));

        var logged = new MealDish();
        setFood(logged, "Flakes", "30", DishUnit.GRAM);
        logged.setReferenceAlaMilligrams(new BigDecimal("9"));
        logged.setAlaEstimated(true);
        logged.setReferenceEpaDhaMilligrams(new BigDecimal("3"));
        logged.setEpaDhaSource("Logged EPA estimate");
        logged.setEpaDhaEstimated(true);
        logged.setFiberSource("Recorded fiber label");
        logged.setSaltSource(" ");
        when(meals.findDishEvidence(owner, "flakes", DishUnit.GRAM)).thenReturn(List.of(logged));

        var patch = json.convertValue(java.util.Map.of(
            "reference", java.util.Map.of("alaMilligrams", 15, "epaDhaMilligrams", 5, "saltGrams", 0.4),
            "alaSource", "Generic ALA", "alaEstimated", true, "epaDhaSource", "Generic EPA", "epaDhaEstimated", true,
            "saltSource", "Comparable salt", "saltEstimated", true, "fiberSource", "Generic fiber", "fiberEstimated", false), Food.class);
        var selection = new Recipe("Breakfast", BigDecimal.ONE, List.of(new IngredientTotal("Flakes", null, patch)));
        var dish = service.prepare(owner, draft(List.of(), List.of(selection)), key).dishes().getFirst();

        assertThat(dish.reference().alaMilligrams()).isEqualByComparingTo("12");
        assertThat(dish.alaMilligrams()).isEqualByComparingTo("6");
        assertThat(dish.alaSource()).isEqualTo("Manufacturer ALA label");
        assertThat(dish.alaEstimated()).isFalse();
        assertThat(dish.reference().epaDhaMilligrams()).isEqualByComparingTo("3");
        assertThat(dish.epaDhaSource()).isEqualTo("Logged EPA estimate");
        assertThat(dish.epaDhaEstimated()).isTrue();
        assertThat(dish.reference().saltGrams()).isEqualByComparingTo("0.4");
        assertThat(dish.saltSource()).isEqualTo("Comparable salt");
        assertThat(dish.saltEstimated()).isTrue();
        assertThat(dish.fiberSource()).isEqualTo("Recorded fiber label");
        assertThat(dish.fiberEstimated()).isFalse();
    }

    @Test void combinesOnlyContributingSourcesWithinTheSharedNutrientGroup() {
        var flakes = ingredient("Flakes", "50", DishUnit.GRAM);
        flakes.setReferenceMagnesiumMilligrams(null);
        flakes.setReferenceOmega3Milligrams(null);
        var recipe = new DishRecipe();
        recipe.setServings(BigDecimal.ONE);
        recipe.setIngredients(List.of(flakes));
        when(recipes.findByUserAndNormalizedName(owner, "breakfast")).thenReturn(Optional.of(recipe));

        var label = new CatalogFood();
        setFood(label, "Flakes", "100", DishUnit.GRAM);
        label.setReferenceMagnesiumMilligrams(null);
        label.setReferenceOmega3Milligrams(new BigDecimal("6"));
        label.setNutrientSource("Catalog omega-3 label");
        when(catalog.findByUserAndNormalizedName(owner, "flakes")).thenReturn(Optional.of(label));
        var logged = new MealDish();
        setFood(logged, "Flakes", "30", DishUnit.GRAM);
        logged.setReferenceMagnesiumMilligrams(new BigDecimal("7"));
        logged.setNutrientSource("Logged magnesium estimate");
        logged.setNutrientsEstimated(true);
        when(meals.findDishEvidence(owner, "flakes", DishUnit.GRAM)).thenReturn(List.of(logged));

        var patch = json.convertValue(java.util.Map.of(
            "reference", java.util.Map.of("omega3Milligrams", 8, "magnesiumMilligrams", 9),
            "nutrientSource", "Unneeded generic estimate", "nutrientsEstimated", true), Food.class);
        var selection = new Recipe("Breakfast", BigDecimal.ONE, List.of(new IngredientTotal("Flakes", null, patch)));
        var dish = service.prepare(owner, draft(List.of(), List.of(selection)), key).dishes().getFirst();
        assertThat(dish.reference().omega3Milligrams()).isEqualByComparingTo("6");
        assertThat(dish.reference().magnesiumMilligrams()).isEqualByComparingTo("7");
        assertThat(dish.nutrientSource().split("; ")).containsExactlyInAnyOrder("Fixture label", "Catalog omega-3 label", "Logged magnesium estimate");
        assertThat(dish.nutrientsEstimated()).isTrue();
    }

    static Draft draft(List<Food> foods, List<Recipe> recipes) {
        return new Draft(LocalDate.of(2020, 11, 27), MealType.DINNER, LocalTime.of(23, 30), MealSource.MANUAL,
            null, null, foods, recipes, List.of());
    }

    static RecipeIngredient ingredient(String name, String quantity, DishUnit unit) {
        var food = new RecipeIngredient();
        setFood(food, name, quantity, unit);
        return food;
    }

    static void setFood(FoodPortion food, String name, String quantity, DishUnit unit) {
        food.setName(name);
        food.setQuantity(new BigDecimal(quantity));
        food.setUnit(unit);
        food.setReferenceQuantity(new BigDecimal("100"));
        food.setReferenceCalories(101);
        food.setReferenceProteinGrams(new BigDecimal("4"));
        food.setReferenceCarbohydrateGrams(BigDecimal.TEN);
        food.setReferenceFatGrams(BigDecimal.ONE);
        food.setReferenceVitaminDMicrograms(BigDecimal.ONE);
        food.setReferenceOmega3Milligrams(BigDecimal.ONE);
        food.setReferenceMagnesiumMilligrams(BigDecimal.ONE);
        food.setReferenceEpaDhaMilligrams(BigDecimal.ONE);
        food.setReferenceAlaMilligrams(BigDecimal.ONE);
        food.setReferenceFiberGrams(BigDecimal.ONE);
        food.setReferenceSaltGrams(BigDecimal.ONE);
        food.setReferenceSaturatedFatGrams(BigDecimal.ONE);
        food.setNutrientSource("Fixture label"); food.setNutrientsEstimated(false);
        food.setEpaDhaSource("Fixture EPA+DHA"); food.setEpaDhaEstimated(false);
        food.setAlaSource("Fixture ALA"); food.setAlaEstimated(false);
        food.setFiberSource("Fixture fiber"); food.setFiberEstimated(false);
        food.setSaltSource("Fixture salt"); food.setSaltEstimated(false);
        food.setSaturatedFatSource("Fixture saturated fat"); food.setSaturatedFatEstimated(false);
    }
}
