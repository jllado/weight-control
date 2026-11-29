package com.jllado.weightcontrol.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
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
    final CoachMealPreparation service = new CoachMealPreparation(recipes, catalog, validation.getValidator(), json);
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
            .isInstanceOf(BadRequestException.class).hasMessageContaining("Removed flakes");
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
            .isInstanceOf(BadRequestException.class).hasMessageContaining("Flakes").hasMessageContaining("salt");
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
