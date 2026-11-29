package com.jllado.weightcontrol.service;

import static org.junit.jupiter.api.Assertions.*;

import com.jllado.weightcontrol.api.dto.DishRecipeDtos.RecipeRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.*;
import com.jllado.weightcontrol.domain.*;
import com.jllado.weightcontrol.repository.MealRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example", "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long"})
class CatalogFoodPersistenceTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean
        @ServiceConnection
        MariaDBContainer<?> database() {
            return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("foods");
        }
    }

    @Autowired CatalogFoodService service;
    @Autowired HealthDataContextService context;
    @Autowired MealService meals;
    @Autowired MealRepository mealRepository;
    @Autowired DishRecipeService recipes;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;

    @Test void publishedV3CoachWritesSaturatedFatAndPreservesExistingEvidenceOnExactMetadataEdits() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var owner = user("v3-transition");
        var row = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree("""
            {"name":"Owner soup","quantity":25,"unit":"GRAM","calories":50,"proteinGrams":2.5,"carbohydrateGrams":2.5,"fatGrams":2.5,
             "vitaminDMicrograms":0,"magnesiumMilligrams":0,"omega3Milligrams":0,"nutrientSource":"Label","nutrientsEstimated":false,
             "epaDhaMilligrams":0,"epaDhaSource":"Label","epaDhaEstimated":false,"alaMilligrams":0,"alaSource":"Label","alaEstimated":false,
             "fiberGrams":0,"fiberSource":"Label","fiberEstimated":false,"saltGrams":0,"saltSource":"Label","saltEstimated":false,
             "reference":{"quantity":50,"calories":100,"proteinGrams":5,"carbohydrateGrams":5,"fatGrams":5,
             "vitaminDMicrograms":0,"magnesiumMilligrams":0,"omega3Milligrams":0,"epaDhaMilligrams":0,"alaMilligrams":0,"fiberGrams":0,"saltGrams":0}}
            """);
        var catalog = row.deepCopy().put("saturatedFatGrams", 0.80).put("saturatedFatSource", "Owner soup product label").put("saturatedFatEstimated", false);
        ((com.fasterxml.jackson.databind.node.ObjectNode) catalog.get("reference")).put("quantity", 100).put("calories", 200)
            .put("proteinGrams", 10).put("carbohydrateGrams", 10).put("fatGrams", 10).put("saturatedFatGrams", 3.20);
        service.create(owner, mapper.treeToValue(catalog, MealDishRequest.class));
        var matched = mapper.treeToValue(row, CoachMealDishRequest.class);
        var named = mapper.treeToValue(row.deepCopy().put("name", "Olive oil"), CoachMealDishRequest.class);
        var unknown = mapper.treeToValue(row.deepCopy().put("name", "House special"), CoachMealDishRequest.class);
        var request = legacyMeal(List.of(matched, named, unknown), "before", 3);
        var saved = meals.createConfirmed(owner, request);
        var stored = meals.findForUser(owner, saved.getId()).getDishes();
        assertEquals(new BigDecimal("0.80"), stored.get(0).getSaturatedFatGrams());
        assertEquals(new BigDecimal("1.60"), stored.get(0).getReferenceSaturatedFatGrams());
        assertEquals("Owner soup product label", stored.get(0).getSaturatedFatSource());
        assertFalse(stored.get(0).getSaturatedFatEstimated());
        assertEquals(new BigDecimal("0.32"), stored.get(1).getSaturatedFatGrams());
        assertTrue(stored.get(1).getSaturatedFatSource().contains("olive oil"));
        assertTrue(stored.get(1).getSaturatedFatEstimated());
        assertEquals(new BigDecimal("0.81"), stored.get(2).getSaturatedFatGrams());
        assertTrue(stored.get(2).getSaturatedFatSource().contains("mixed-diet proxy"));
        assertTrue(stored.get(2).getSaturatedFatEstimated());

        meals.updateConfirmed(owner, saved.getId(), legacyMeal(request.dishes(), "edited notes", 3));
        var edited = meals.findForUser(owner, saved.getId());
        assertEquals("edited notes", edited.getNotes());
        assertEquals(stored.getFirst().getId(), edited.getDishes().getFirst().getId());
        assertFalse(edited.getDishes().getFirst().getSaturatedFatEstimated());
        assertThrows(BadRequestException.class, () -> meals.updateConfirmed(owner, saved.getId(), legacyMeal(List.of(named), "replace", 3)));
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, legacyMeal(List.of(matched), "v4 missing", 4)));
        var incomplete = mapper.treeToValue(row.deepCopy().putNull("fiberGrams"), CoachMealDishRequest.class);
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, legacyMeal(List.of(incomplete), "missing fiber", 3)));
        var partial = mapper.treeToValue(row.deepCopy().put("saturatedFatGrams", 1), CoachMealDishRequest.class);
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, legacyMeal(List.of(partial), "partial evidence", 3)));

        var recipe = new RecipeRequest("Soup recipe", BigDecimal.ONE, List.of(matched.meal()), 3);
        var savedRecipe = recipes.createCoach(owner, new com.jllado.weightcontrol.api.dto.DishRecipeDtos.CoachRecipeRequest(recipe, true));
        var renamed = new RecipeRequest("Renamed soup recipe", BigDecimal.ONE, recipe.ingredients(), 3);
        var storedRecipe = recipes.updateCoach(owner, savedRecipe.id(), new com.jllado.weightcontrol.api.dto.DishRecipeDtos.CoachRecipeRequest(renamed, true));
        assertEquals("Owner soup product label", storedRecipe.ingredients().getFirst().saturatedFatSource());
        var replacement = new RecipeRequest("Replacement", BigDecimal.ONE, List.of(named.meal()), 3);
        assertThrows(BadRequestException.class, () -> recipes.updateCoach(owner, savedRecipe.id(),
            new com.jllado.weightcontrol.api.dto.DishRecipeDtos.CoachRecipeRequest(replacement, true)));

        var other = user("v3-transition-other");
        var independent = meals.createConfirmed(other, legacyMeal(List.of(matched), "other catalog", 3));
        assertTrue(independent.getDishes().getFirst().getSaturatedFatSource().contains("mixed-diet proxy"));
        var incompatible = row.deepCopy().put("proteinGrams", 3);
        ((com.fasterxml.jackson.databind.node.ObjectNode) incompatible.get("reference")).put("proteinGrams", 6);
        var different = meals.createConfirmed(owner, legacyMeal(List.of(mapper.treeToValue(incompatible, CoachMealDishRequest.class)), "different composition", 3));
        assertTrue(different.getDishes().getFirst().getSaturatedFatSource().contains("mixed-diet proxy"));
    }

    private CoachMealRequest legacyMeal(List<CoachMealDishRequest> dishes, String notes, int version) {
        return new CoachMealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, 50 * dishes.size(), null, null, null,
            java.time.LocalTime.NOON, notes, MealSource.GPT_IMAGE_ESTIMATE, true, dishes, 15, null, version);
    }

    @Test void saltAndSaturatedFatPersistInEveryStoreAndRejectLegacyReplacementsAndArchivedRevival() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules()
            .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var owner = user("salt-snapshots");
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree("""
            {"name":"Salt soup","calories":50,"quantity":50,"unit":"GRAM",
             "vitaminDMicrograms":0,"magnesiumMilligrams":10,"nutrientSource":"Label","nutrientsEstimated":false,
             "saltGrams":0.63,"saltSource":"Label 1.25 g/100 g","saltEstimated":true,"nutrientSchemaVersion":4,
             "saturatedFatGrams":0.57,"saturatedFatSource":"Soup fat profile","saturatedFatEstimated":true,
             "reference":{"quantity":100,"calories":100,"vitaminDMicrograms":0,"magnesiumMilligrams":20,"saltGrams":1.25,"fatGrams":4,"saturatedFatGrams":1.13}}
            """);
        var food = mapper.treeToValue(json, MealDishRequest.class);
        var catalog = service.create(owner, food);
        var recipe = recipes.create(owner, new RecipeRequest("Salt recipe", BigDecimal.ONE, List.of(food), 3));
        var meal = meals.create(owner, meal(food));
        for (var response : List.<com.fasterxml.jackson.databind.JsonNode>of(mapper.valueToTree(service.findAll(owner).getFirst()),
            mapper.valueToTree(recipes.find(owner, recipe.id()).ingredients().getFirst()),
            mapper.valueToTree(MealResponse.from(meals.findAll(owner).getFirst()).dishes().getFirst()))) {
            assertEquals(0.63, response.path("saltGrams").asDouble());
            assertEquals(1.25, response.path("reference").path("saltGrams").asDouble());
            assertEquals("Label 1.25 g/100 g", response.path("saltSource").asText());
            assertTrue(response.path("saltEstimated").asBoolean());
            assertEquals(0.57, response.path("saturatedFatGrams").asDouble());
            assertEquals(1.13, response.path("reference").path("saturatedFatGrams").asDouble());
            assertEquals("Soup fat profile", response.path("saturatedFatSource").asText());
            assertTrue(response.path("saturatedFatEstimated").asBoolean());
        }
        var legacy = food("Salt soup", 1, DishUnit.SERVING, 100);
        assertThrows(BadRequestException.class, () -> service.update(owner, catalog.id(), legacy));
        assertThrows(BadRequestException.class, () -> recipes.update(owner, recipe.id(), new RecipeRequest("Changed", BigDecimal.ONE, List.of(), 2)));
        assertThrows(BadRequestException.class, () -> meals.update(owner, meal.getId(), new MealRequest(LocalDate.of(2026,8,12), MealType.SNACK, 0, null, null, null, null, null, List.of(), null, 2)));
        var versionThree = json.deepCopy().put("nutrientSchemaVersion", 3);
        assertThrows(BadRequestException.class, () -> service.update(owner, catalog.id(), mapper.treeToValue(versionThree, MealDishRequest.class)));
        assertThrows(BadRequestException.class, () -> recipes.update(owner, recipe.id(), new RecipeRequest("Changed", BigDecimal.ONE, List.of(legacy), 3)));
        assertThrows(BadRequestException.class, () -> meals.update(owner, meal.getId(),
            new MealRequest(LocalDate.of(2026,8,12), MealType.SNACK, 0, null, null, null, null, null, List.of(), null, 3)));
        json.put("name", "Renamed salt soup").put("quantity", 75).put("saltGrams", 0.94);
        service.update(owner, catalog.id(), mapper.treeToValue(json, MealDishRequest.class));
        assertEquals(new BigDecimal("0.63"), jdbc.queryForObject("SELECT salt_grams FROM catalog_foods WHERE user_id=? AND deleted=true", BigDecimal.class, owner.getId()));
        assertThrows(BadRequestException.class, () -> service.create(owner, mapper.treeToValue(versionThree, MealDishRequest.class)));
        assertEquals(new BigDecimal("0.57"), jdbc.queryForObject("SELECT saturated_fat_grams FROM catalog_foods WHERE user_id=? AND deleted=true", BigDecimal.class, owner.getId()));
        assertThrows(BadRequestException.class, () -> service.create(owner, legacy));
        assertEquals(0.63, mapper.valueToTree(recipes.find(owner, recipe.id()).ingredients().getFirst()).path("saltGrams").asDouble());
        assertEquals(0.63, mapper.valueToTree(MealResponse.from(meals.findAll(owner).getFirst()).dishes().getFirst()).path("saltGrams").asDouble());
        var evidence = context.getHealthContext(owner, LocalDate.of(2026,8,12), LocalDate.of(2026,8,12), java.util.Set.of(CoachDomain.NUTRITION, CoachDomain.FOODS, CoachDomain.DISHES));
        var daily = ((com.jllado.weightcontrol.api.dto.CoachDtos.NutritionContext) evidence.data().get(CoachDomain.NUTRITION)).dailyTotals().getFirst();
        assertEquals(0.63, mapper.valueToTree(daily.nutrients()).path("saltGrams").asDouble());
        assertEquals(1, mapper.valueToTree(daily.nutrients()).path("saltCoverage").path("foodsWithValues").asInt());
        assertEquals(0.57, daily.nutrients().saturatedFatGrams().doubleValue());
        assertEquals(1, daily.nutrients().saturatedFatCoverage().foodsWithValues());
        assertEquals(1, daily.nutrients().saturatedFatCoverage().estimatedFoods());
        meals.update(owner, meal.getId(), new MealRequest(LocalDate.of(2026,8,12), MealType.SNACK, 0, null, null, null, null, null, List.of(), null, 4));
        assertTrue(meals.findAll(owner).getFirst().getDishes().isEmpty());
    }

    @Test void coachFoodLookupBoundsMatchesAndKeepsUserOwnership() {
        var owner = user("fiber-lookup");
        var other = user("fiber-lookup-other");
        for (int i = 0; i < 23; i++) service.create(owner, food("Oats " + i, 100, DishUnit.GRAM, 380));
        service.create(owner, food("Blueberries", 100, DishUnit.GRAM, 57));
        service.create(other, food("Oats private", 100, DishUnit.GRAM, 380));
        var deleted = service.create(owner, food("Oats deleted", 100, DishUnit.GRAM, 380));
        service.delete(owner, deleted.id());
        var date = LocalDate.of(2026, 8, 12);
        var result = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, " OATS ");
        var foods = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) result.data().get(CoachDomain.FOODS);
        assertEquals(20, foods.foods().size());
        assertEquals("oats", foods.query());
        assertTrue(foods.hasMore());
        assertFalse(foods.preview());
        assertTrue(foods.foods().stream().allMatch(food -> food.name().startsWith("Oats ") && !food.name().equals("Oats private") && !food.name().equals("Oats deleted")));
        var noMatch = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "Missing");
        assertTrue(((com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) noMatch.data().get(CoachDomain.FOODS)).foods().isEmpty());
    }

    @Test void fiberReferencesScaleAcrossSaveReloadAndRejectLossAtomically() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var owner = user("fiber-portions");
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree("""
            {"name":"Oats","quantity":50,"unit":"GRAM","calories":190,
             "proteinGrams":6,"carbohydrateGrams":30,"fatGrams":4,
             "vitaminDMicrograms":0,"magnesiumMilligrams":50,"omega3Milligrams":null,
             "nutrientSource":"Label","nutrientsEstimated":false,"nutrientSchemaVersion":2,
             "fiberGrams":4,"fiberSource":"Label: 8g/100g","fiberEstimated":false,
             "reference":{"quantity":100,"calories":380,"proteinGrams":12,"carbohydrateGrams":60,
                "fatGrams":8,"vitaminDMicrograms":0,"magnesiumMilligrams":100,"fiberGrams":8}}
            """);
        var food = mapper.treeToValue(json, MealDishRequest.class);
        var catalog = service.create(owner, food);
        var saved = meals.create(owner, meal(food));
        assertEquals(new BigDecimal("4.00"), meals.findAll(owner).getFirst().getDishes().getFirst().getFiberGrams());
        json.put("quantity", 75).put("fiberGrams", 6);
        var edited = mapper.treeToValue(json, MealDishRequest.class);
        meals.update(owner, saved.getId(), new MealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, 0, null, null, null, null, null, List.of(edited), null, 2));
        var reloaded = meals.findAll(owner).getFirst().getDishes().getFirst();
        assertEquals(new BigDecimal("6.00"), reloaded.getFiberGrams());
        assertEquals(new BigDecimal("8.00"), reloaded.getReferenceFiberGrams());
        assertEquals("Label: 8g/100g", reloaded.getFiberSource());
        assertFalse(reloaded.getFiberEstimated());
        ((com.fasterxml.jackson.databind.node.ObjectNode) json.get("reference")).putNull("fiberGrams");
        var invalid = mapper.treeToValue(json, MealDishRequest.class);
        assertThrows(BadRequestException.class, () -> meals.update(owner, saved.getId(), new MealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, 0, null, null, null, null, null, List.of(invalid), null, 2)));
        assertEquals(new BigDecimal("6.00"), meals.findAll(owner).getFirst().getDishes().getFirst().getFiberGrams());
        assertEquals(new BigDecimal("4.00"), service.findAll(owner).getFirst().fiberGrams());
        assertEquals(catalog.id(), service.findAll(owner).getFirst().id());
    }

    @Test void newNutrientsSurviveEverySnapshotAndUnawareReplacementsAreRejected() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules()
            .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var owner = user("epa-snapshots");
        var food = mapper.readValue("""
            {"name":"EPA fish","calories":100,"proteinGrams":10,"carbohydrateGrams":1,"fatGrams":1,
             "quantity":50,"unit":"GRAM","vitaminDMicrograms":1,"omega3Milligrams":900,
             "magnesiumMilligrams":10,"nutrientSource":"Legacy source","nutrientsEstimated":false,
             "epaDhaMilligrams":250,"epaDhaSource":"EPA+DHA evidence","epaDhaEstimated":true,
             "alaMilligrams":80,"alaSource":"ALA evidence","alaEstimated":false,
             "fiberGrams":2,"fiberSource":"Fiber evidence","fiberEstimated":false,
             "nutrientSchemaVersion":2}
            """, MealDishRequest.class);
        var catalog = service.create(owner, food);
        var recipe = recipes.create(owner, new RecipeRequest("EPA recipe", BigDecimal.ONE, List.of(food)));
        assertEquals(250, mapper.valueToTree(recipes.find(owner, recipe.id())).path("ingredients").get(0).path("epaDhaMilligrams").asInt());
        assertEquals(80, mapper.valueToTree(recipes.find(owner, recipe.id())).path("ingredients").get(0).path("alaMilligrams").asInt());
        assertEquals(2, mapper.valueToTree(recipes.find(owner, recipe.id())).path("ingredients").get(0).path("fiberGrams").asInt());
        var saved = meals.create(owner, meal(food));
        var coachJson = mapper.valueToTree(coach(food));
        ((com.fasterxml.jackson.databind.node.ObjectNode) coachJson).put("nutrientSchemaVersion", 3);
        ((com.fasterxml.jackson.databind.node.ObjectNode) coachJson).remove("rating");
        var coachFood = (com.fasterxml.jackson.databind.node.ObjectNode) coachJson.path("dishes").get(0);
        coachFood.put("name", "Coach EPA fish");
        coachFood.put("epaDhaMilligrams", 250).put("epaDhaSource", "EPA+DHA evidence").put("epaDhaEstimated", true);
        coachFood.put("alaMilligrams", 80).put("alaSource", "ALA evidence").put("alaEstimated", false);
        coachFood.put("fiberGrams", 2).put("fiberSource", "Fiber evidence").put("fiberEstimated", false);
        meals.updateConfirmed(owner, saved.getId(), mapper.treeToValue(coachJson, CoachMealRequest.class));
        var registered = service.findAll(owner).getFirst();
        assertEquals(250, mapper.valueToTree(registered).path("epaDhaMilligrams").asInt());
        assertEquals("Coach EPA fish", registered.name());
        assertEquals(BigDecimal.ZERO.setScale(2), registered.saltGrams());
        assertEquals(BigDecimal.ZERO.setScale(2), registered.reference().saltGrams());
        assertEquals("Test composition estimate", registered.saltSource());
        assertTrue(registered.saltEstimated());
        assertEquals(BigDecimal.ZERO.setScale(2), registered.saturatedFatGrams());
        assertEquals(BigDecimal.ZERO.setScale(2), registered.reference().saturatedFatGrams());
        assertEquals("Test composition estimate", registered.saturatedFatSource());
        assertTrue(registered.saturatedFatEstimated());
        assertEquals("ALA evidence", registered.alaSource());
        assertEquals(new BigDecimal("2.00"), registered.reference().fiberGrams());
        assertEquals(new BigDecimal("250.00"), meals.findAll(owner).getFirst().getDishes().getFirst().getEpaDhaMilligrams());
        assertEquals(new BigDecimal("80.00"), meals.findAll(owner).getFirst().getDishes().getFirst().getAlaMilligrams());
        assertEquals(new BigDecimal("2.00"), meals.findAll(owner).getFirst().getDishes().getFirst().getFiberGrams());
        var legacy = food("Legacy edit", 1, DishUnit.SERVING, 100);
        assertThrows(BadRequestException.class, () -> service.update(owner, catalog.id(), legacy));
        assertThrows(BadRequestException.class, () -> recipes.update(owner, recipe.id(), new RecipeRequest("Changed", BigDecimal.ONE, List.of(legacy))));
        assertThrows(BadRequestException.class, () -> recipes.update(owner, recipe.id(), new RecipeRequest("Changed", BigDecimal.ONE, List.of())));
        var unaware = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(coach(legacy));
        unaware.remove("nutrientSchemaVersion");
        unaware.remove("rating");
        assertThrows(BadRequestException.class, () -> meals.updateConfirmed(owner, saved.getId(), mapper.treeToValue(unaware, CoachMealRequest.class)));
        assertEquals("EPA recipe", recipes.find(owner, recipe.id()).name());
        assertTrue(service.findAll(owner).stream().anyMatch(item -> item.name().equals("EPA fish")));

        var renamedJson = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(food);
        renamedJson.put("name", "Renamed EPA fish");
        service.update(owner, catalog.id(), mapper.treeToValue(renamedJson, MealDishRequest.class));
        assertEquals("EPA+DHA evidence", jdbc.queryForObject("SELECT epa_dha_source FROM catalog_foods WHERE user_id=? AND deleted=true", String.class, owner.getId()));
        assertEquals("ALA evidence", jdbc.queryForObject("SELECT ala_source FROM catalog_foods WHERE user_id=? AND deleted=true", String.class, owner.getId()));
        assertThrows(BadRequestException.class, () -> service.create(owner, food("EPA fish", 1, DishUnit.SERVING, 100)));
        assertEquals("EPA+DHA evidence", jdbc.queryForObject("SELECT epa_dha_source FROM catalog_foods WHERE user_id=? AND deleted=true", String.class, owner.getId()));
        var renameSource = service.create(owner, food("Rename source", 1, DishUnit.SERVING, 100));
        assertThrows(BadRequestException.class, () -> service.update(owner, renameSource.id(), food("EPA fish", 1, DishUnit.SERVING, 101)));
        assertTrue(service.findAll(owner).stream().anyMatch(item -> item.name().equals("Rename source")));
        assertEquals("EPA+DHA evidence", jdbc.queryForObject("SELECT epa_dha_source FROM catalog_foods WHERE user_id=? AND normalized_name='epa fish' AND deleted=true", String.class, owner.getId()));
        var unknownArchived = service.create(owner, food("Unknown archived", 1, DishUnit.SERVING, 100));
        service.delete(owner, unknownArchived.id());
        assertEquals(unknownArchived.id(), service.create(owner, food("Unknown archived", 1, DishUnit.SERVING, 101)).id());
        var clear = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(meal(legacy));
        clear.put("nutrientSchemaVersion", 4);
        meals.update(owner, saved.getId(), mapper.treeToValue(clear, MealRequest.class));
        assertNull(meals.findAll(owner).getFirst().getDishes().getFirst().getEpaDhaMilligrams());
        assertNull(meals.findAll(owner).getFirst().getDishes().getFirst().getAlaMilligrams());
        assertNull(meals.findAll(owner).getFirst().getDishes().getFirst().getFiberGrams());
        assertEquals(250, mapper.valueToTree(recipes.find(owner, recipe.id())).path("ingredients").get(0).path("epaDhaMilligrams").asInt());
        recipes.update(owner, recipe.id(), new RecipeRequest("Cleared EPA recipe", BigDecimal.ONE, List.of(legacy), 2));
        var clearedIngredient = recipes.find(owner, recipe.id()).ingredients().getFirst();
        assertNull(clearedIngredient.epaDhaMilligrams());
        assertNull(clearedIngredient.alaMilligrams());
        assertNull(clearedIngredient.fiberGrams());
    }

    @Test void nutrientSnapshotsPersistAcrossCatalogRecipeCoachAndMealUpdates() {
        var owner = user("nutrient-snapshots");
        LocalDate date = LocalDate.of(2026, 8, 12);
        var reference = new DishReference(new BigDecimal("100"), 200, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE,
            new BigDecimal("2.01"), new BigDecimal("100.01"), new BigDecimal("20.01"));
        var food = new MealDishRequest("Fish", 100, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE,
            new BigDecimal("50"), DishUnit.GRAM, reference, false,
            BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, "Published composition; estimated portion", true);
        var catalog = service.create(owner, food);
        var recipe = recipes.create(owner, new RecipeRequest("Fish dish", BigDecimal.ONE, List.of(food)));
        var meal = meals.create(owner, new MealRequest(date, MealType.SNACK, 100, null, null, null, null, null, List.of(food), null));
        assertEquals(new BigDecimal("1.01"), service.findAll(owner).getFirst().vitaminDMicrograms());
        assertEquals(new BigDecimal("50.01"), recipes.find(owner, recipe.id()).ingredients().getFirst().omega3Milligrams());
        var snapshot = MealResponse.from(meals.findAll(owner).getFirst());
        assertEquals(new BigDecimal("10.01"), snapshot.nutrients().magnesiumMilligrams());
        assertEquals(1, snapshot.nutrients().estimatedFoods());
        var coach = completeCoachFood(new CoachMealDishRequest("New fish", 100, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE,
            new BigDecimal("50"), DishUnit.GRAM, reference, true, false,
            BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, "Published composition; estimated portion", true));
        meals.updateConfirmed(owner, meal.getId(), new CoachMealRequest(date, MealType.SNACK, 100, null, null, null,
            null, null, MealSource.MANUAL, true, List.of(coach), 5, null, 4));
        var registered = service.findAll(owner).stream().filter(item -> item.name().equals("New fish")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("2.01"), registered.reference().vitaminDMicrograms());
        assertEquals("Published composition; estimated portion", registered.nutrientSource());
        assertTrue(registered.nutrientsEstimated());
        service.update(owner, catalog.id(), new MealDishRequest("Fish", 200, null, null, null, BigDecimal.ONE,
            DishUnit.SERVING, null, false, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, "New label", false));
        assertEquals(new BigDecimal("1.01"), recipes.find(owner, recipe.id()).ingredients().getFirst().vitaminDMicrograms());
        assertEquals(new BigDecimal("1.01"), meals.findAll(owner).getFirst().getDishes().getFirst().getVitaminDMicrograms());
        var evidence = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.NUTRITION));
        var daily = ((com.jllado.weightcontrol.api.dto.CoachDtos.NutritionContext) evidence.data().get(CoachDomain.NUTRITION)).dailyTotals().getFirst();
        assertEquals(new BigDecimal("50.01"), daily.nutrients().omega3Milligrams());
    }

    @Test void fruitClassificationPersistsAcrossCatalogRecipeAndMealSnapshotsAndCoachOmission() {
        var owner = user("fruit-classification");
        LocalDate date = LocalDate.of(2026, 8, 12);
        var apple = new MealDishRequest("Apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, new DishReference(BigDecimal.ONE, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN), true, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false);
        var catalogFood = service.create(owner, apple);
        assertTrue(catalogFood.fruit());
        var recipe = recipes.create(owner, new RecipeRequest("Apple bowl", BigDecimal.ONE, List.of(apple)));
        assertTrue(recipes.find(owner, recipe.id()).ingredients().getFirst().fruit());
        var coachContext = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS, CoachDomain.DISHES));
        assertTrue(((com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) coachContext.data().get(CoachDomain.FOODS)).foods().getFirst().fruit());
        assertTrue(((com.jllado.weightcontrol.api.dto.CoachDtos.DishesContext) coachContext.data().get(CoachDomain.DISHES)).dishes().getFirst().ingredients().getFirst().fruit());

        var meal = meals.create(owner, new MealRequest(date, MealType.SNACK, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            null, null, List.of(apple), null));
        assertTrue(meal.getDishes().getFirst().isFruit());
        var coachDish = completeCoachFood(new CoachMealDishRequest("Apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, apple.reference(), true, null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var coachUpdate = new CoachMealRequest(date, MealType.SNACK, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            null, null, MealSource.GPT_IMAGE_ESTIMATE, true, List.of(coachDish), 5, null, 4);
        assertTrue(meals.updateConfirmed(owner, meal.getId(), coachUpdate).getDishes().getFirst().isFruit());

        var renamed = completeCoachFood(new CoachMealDishRequest("Green apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, apple.reference(), false, null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var oldCoachUpdate = new CoachMealRequest(date, MealType.SNACK, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            null, null, MealSource.GPT_IMAGE_ESTIMATE, true, List.of(renamed), 5, null, 4);
        assertTrue(meals.updateConfirmed(owner, meal.getId(), oldCoachUpdate).getDishes().getFirst().isFruit());

        var notFruit = new MealDishRequest("Apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, apple.reference(), false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false);
        assertFalse(service.update(owner, catalogFood.id(), notFruit).fruit());
        assertFalse(recipes.update(owner, recipe.id(), new RecipeRequest("Apple bowl", BigDecimal.ONE, List.of(notFruit))).ingredients().getFirst().fruit());
        assertTrue(meals.findAll(owner).getFirst().getDishes().getFirst().isFruit());
        service.delete(owner, catalogFood.id());
        recipes.delete(owner, recipe.id());
        assertTrue(service.findAll(owner).isEmpty());
        assertTrue(recipes.findAll(owner).isEmpty());
        assertTrue(meals.findAll(owner).getFirst().getDishes().getFirst().isFruit());

        var explicitFalse = completeCoachFood(new CoachMealDishRequest("Green apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, apple.reference(), false, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var explicitUpdate = new CoachMealRequest(date, MealType.SNACK, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            null, null, MealSource.GPT_IMAGE_ESTIMATE, true, List.of(explicitFalse), 5, null, 4);
        assertFalse(meals.updateConfirmed(owner, meal.getId(), explicitUpdate).getDishes().getFirst().isFruit());
        var explicitTrue = completeCoachFood(new CoachMealDishRequest("Fresh apple", 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            BigDecimal.ONE, DishUnit.UNIT, apple.reference(), true, true, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var coachCreate = new CoachMealRequest(date.plusDays(1), MealType.SNACK, 80, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
            null, null, MealSource.GPT_IMAGE_ESTIMATE, true, List.of(explicitTrue), 5, null, 4);
        assertTrue(meals.createConfirmed(owner, coachCreate).getDishes().getFirst().isFruit());
        assertTrue(service.findAll(owner).getFirst().fruit());
    }

    @Test void coachCatalogsAreCurrentScopedAndNeverCountAsConsumption() throws Exception {
        var owner = user("coach-catalog-owner");
        var other = user("coach-catalog-other");
        var unknown = new MealDishRequest("Rice", 101, new BigDecimal("1.01"), null, BigDecimal.ZERO, new BigDecimal("100"), DishUnit.GRAM, null, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false);
        recipes.create(owner, new RecipeRequest("Rice bowl", new BigDecimal("2.5"), List.of(unknown, food("Oil", 10, DishUnit.GRAM, 90))));
        recipes.create(owner, new RecipeRequest("Breakfast", BigDecimal.ONE, List.of(unknown)));
        service.create(owner, unknown);
        service.create(owner, food("Apple", 1, DishUnit.UNIT, 80));
        var deleted = service.create(owner, food("Deleted food", 1, DishUnit.UNIT, 20));
        service.delete(owner, deleted.id());
        service.create(other, food("Private food", 1, DishUnit.UNIT, 30));
        recipes.create(other, new RecipeRequest("Private recipe", BigDecimal.ONE, List.of(unknown)));
        var catalog = context.getCoachCatalog(owner).domains().stream().collect(java.util.stream.Collectors.toMap(
            com.jllado.weightcontrol.api.dto.CoachDtos.DomainAvailability::domain, java.util.function.Function.identity()));
        for (var domain : List.of(CoachDomain.DISHES, CoachDomain.FOODS)) {
            assertEquals(2, catalog.get(domain).recordCount());
            assertNull(catalog.get(domain).firstDate());
            assertNull(catalog.get(domain).lastDate());
        }
        assertEquals(0, catalog.get(CoachDomain.NUTRITION).recordCount());
        var date = LocalDate.of(2020, 1, 1);
        var response = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.DISHES, CoachDomain.FOODS));
        assertEquals(java.util.Set.of(CoachDomain.DISHES, CoachDomain.FOODS), response.data().keySet());
        var dishes = ((com.jllado.weightcontrol.api.dto.CoachDtos.DishesContext) response.data().get(CoachDomain.DISHES)).dishes();
        var foodContext = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) response.data().get(CoachDomain.FOODS);
        var foods = foodContext.foods();
        assertTrue(foodContext.preview());
        assertNull(foodContext.query());
        assertFalse(foodContext.hasMore());
        assertEquals(List.of("Breakfast", "Rice bowl"), dishes.stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.SavedDishData::name).toList());
        assertEquals(List.of("Apple", "Rice"), foods.stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.NutritionDishData::name).toList());
        assertEquals(new BigDecimal("2.500"), dishes.get(1).servings());
        assertEquals(List.of("Rice", "Oil"), dishes.get(1).ingredients().stream().map(MealDishRequest::name).toList());
        assertNull(foods.get(1).carbohydrateGrams());
        assertEquals(101, foods.get(1).reference().calories());
        var targeted = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, " RICE ");
        var matchingFoods = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) targeted.data().get(CoachDomain.FOODS);
        assertEquals(List.of("Rice"), matchingFoods.foods().stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.NutritionDishData::name).toList());
        assertNull(matchingFoods.foods().getFirst().carbohydrateGrams());
        assertEquals(101, matchingFoods.foods().getFirst().reference().calories());
        var unrelatedQuery = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.DISHES, CoachDomain.BODY), 0, 25, "rice");
        assertEquals(dishes, ((com.jllado.weightcontrol.api.dto.CoachDtos.DishesContext) unrelatedQuery.data().get(CoachDomain.DISHES)).dishes());
        assertEquals(context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.BODY)).data().get(CoachDomain.BODY), unrelatedQuery.data().get(CoachDomain.BODY));
        String json = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(response);
        for (String excluded : List.of("\"id\"", "userId", owner.getEmail(), "Private", "Deleted food")) assertFalse(json.contains(excluded));
        assertTrue(meals.findAll(owner).isEmpty());
    }

    @Test void coachFoodPreviewIsBoundedWhileAppCatalogRemainsComplete() {
        var owner = user("coach-food-preview");
        for (int index = 0; index < 23; index++) {
            service.create(owner, food("Food %02d".formatted(index), 1, DishUnit.UNIT, 100));
        }
        var date = LocalDate.of(2026, 8, 12);
        var response = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS));
        var preview = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) response.data().get(CoachDomain.FOODS);
        assertNull(preview.query());
        assertTrue(preview.preview());
        assertTrue(preview.hasMore());
        assertEquals(20, preview.foods().size());
        assertEquals("Food 00", preview.foods().getFirst().name());
        assertEquals("Food 19", preview.foods().getLast().name());
        assertEquals(23, service.findAll(owner).size());
    }

    @Test void coachFoodSearchIsBoundedScopedAndCaseInsensitive() {
        var owner = user("coach-food-search-owner");
        var other = user("coach-food-search-other");
        for (int index = 0; index < 23; index++) {
            service.create(owner, food("Rice %02d".formatted(index), 1, DishUnit.UNIT, 100));
        }
        var deleted = service.create(owner, food("Rice deleted", 1, DishUnit.UNIT, 100));
        service.delete(owner, deleted.id());
        service.create(other, food("Rice private", 1, DishUnit.UNIT, 100));
        var date = LocalDate.of(2026, 8, 12);
        var response = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "  rIcE  ");
        var foods = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) response.data().get(CoachDomain.FOODS);
        assertEquals("rice", foods.query());
        assertFalse(foods.preview());
        assertTrue(foods.hasMore());
        assertEquals(20, foods.foods().size());
        assertEquals("Rice 00", foods.foods().getFirst().name());
        assertEquals("Rice 19", foods.foods().getLast().name());
        assertEquals(23, service.findAll(owner).size());
    }

    @Test void coachFoodSearchHasMoreChangesAtTwentyOneMatchingFoods() {
        var owner = user("coach-food-search-boundary");
        for (int index = 0; index < 20; index++) {
            service.create(owner, food("Pasta %02d".formatted(index), 1, DishUnit.UNIT, 100));
        }
        var lastId = service.create(owner, food("Pasta 20", 1, DishUnit.UNIT, 100)).id();
        var date = LocalDate.of(2026, 8, 12);
        var twentyOne = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "pasta");
        var firstPage = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) twentyOne.data().get(CoachDomain.FOODS);
        assertEquals(20, firstPage.foods().size());
        assertTrue(firstPage.hasMore());

        service.delete(owner, lastId);
        var twenty = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "pasta");
        var complete = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) twenty.data().get(CoachDomain.FOODS);
        assertEquals(20, complete.foods().size());
        assertFalse(complete.hasMore());
        assertFalse(complete.preview());
    }

    @Test void coachFoodSearchTreatsSqlWildcardsAsLiteralCharacters() {
        var owner = user("coach-food-literal-search");
        service.create(owner, food("50% oat mix", 1, DishUnit.UNIT, 100));
        service.create(owner, food("50 percent oat mix", 1, DishUnit.UNIT, 100));
        service.create(owner, food("Oat_bar", 1, DishUnit.UNIT, 100));
        service.create(owner, food("OatXbar", 1, DishUnit.UNIT, 100));
        service.create(owner, food("Path\\mix", 1, DishUnit.UNIT, 100));
        service.create(owner, food("PathXmix", 1, DishUnit.UNIT, 100));
        var date = LocalDate.of(2026, 8, 12);
        var percent = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "50%");
        var underscore = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "at_");
        var escape = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "h\\");
        var absent = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "missing");
        assertEquals(List.of("50% oat mix"), ((com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) percent.data().get(CoachDomain.FOODS)).foods().stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.NutritionDishData::name).toList());
        assertEquals(List.of("Oat_bar"), ((com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) underscore.data().get(CoachDomain.FOODS)).foods().stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.NutritionDishData::name).toList());
        assertEquals(List.of("Path\\mix"), ((com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) escape.data().get(CoachDomain.FOODS)).foods().stream().map(com.jllado.weightcontrol.api.dto.CoachDtos.NutritionDishData::name).toList());
        var noMatches = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) absent.data().get(CoachDomain.FOODS);
        assertEquals("missing", noMatches.query());
        assertFalse(noMatches.hasMore());
        assertTrue(noMatches.foods().isEmpty());
    }

    @Test void coachFoodSearchRejectsSuppliedQueriesOutsideTwoToEightyCharacters() {
        var owner = user("coach-food-query-bounds");
        var date = LocalDate.of(2026, 8, 12);
        for (String invalid : List.of("", " ", "a", "  A  ", "x".repeat(81))) {
            assertThrows(BadRequestException.class, () ->
                context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, invalid));
        }
        var valid = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.FOODS), 0, 25, "X".repeat(80));
        var foods = (com.jllado.weightcontrol.api.dto.CoachDtos.FoodsContext) valid.data().get(CoachDomain.FOODS);
        assertEquals("x".repeat(80), foods.query());
        assertTrue(foods.foods().isEmpty());
        assertFalse(foods.hasMore());
    }

    @Test void coachReusesFractionalRecipePortionsOnlyAfterConfirmationAndPreservesSnapshots() {
        var owner = user("coach-recipe-meal");
        var reference = new DishReference(new BigDecimal("100"), 101, new BigDecimal("1.01"), null, BigDecimal.ZERO, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN);
        var recipe = recipes.create(owner, new RecipeRequest("Rice bowl", new BigDecimal("2.5"), List.of(
            new MealDishRequest("Rice", 0, null, null, null, new BigDecimal("50"), DishUnit.GRAM, reference, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false),
            new MealDishRequest("Oil", 0, null, null, null, new BigDecimal("50"), DishUnit.GRAM,
                new DishReference(new BigDecimal("100"), 901, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100"), java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN), false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false))));
        var date = LocalDate.of(2026, 8, 12);
        var response = context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.DISHES));
        var saved = ((com.jllado.weightcontrol.api.dto.CoachDtos.DishesContext) response.data().get(CoachDomain.DISHES)).dishes().getFirst();
        var rice = saved.ingredients().getFirst();
        assertNull(rice.carbohydrateGrams());
        // 1.25 servings of a 2.5-serving recipe: 25 g, 25 kcal, 0.25 g protein.
        // Coach explicitly estimates the missing carbohydrate value before confirmation and resets the reference.
        var proposed = completeCoachFood(new CoachMealDishRequest(rice.name(), 25, new BigDecimal("0.25"), new BigDecimal("5.50"), BigDecimal.ZERO,
            new BigDecimal("25"), rice.unit(), null, false, null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var oil = saved.ingredients().get(1);
        var scaledOil = completeCoachFood(new CoachMealDishRequest(oil.name(), 225, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("25"),
            new BigDecimal("25"), oil.unit(), oil.reference(), false, null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var rejected = new CoachMealRequest(date, MealType.LUNCH, 250, proposed.proteinGrams(), proposed.carbohydrateGrams(), scaledOil.fatGrams(),
            java.time.LocalTime.NOON, "1.25 servings of Rice bowl; carbohydrates estimated", MealSource.MANUAL, false, List.of(proposed, scaledOil), 20, null, 2);
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, rejected));
        assertTrue(meals.findAll(owner).isEmpty());
        var confirmed = new CoachMealRequest(date, MealType.LUNCH, 250, proposed.proteinGrams(), proposed.carbohydrateGrams(), scaledOil.fatGrams(),
            java.time.LocalTime.NOON, rejected.notes(), MealSource.MANUAL, true, List.of(proposed, scaledOil), 20, null, 2);
        var meal = meals.createConfirmed(owner, confirmed);
        recipes.update(owner, recipe.id(), new RecipeRequest("Changed recipe", BigDecimal.ONE, List.of(food("Oil", 10, DishUnit.GRAM, 90))));
        var foodId = service.create(owner, rice).id();
        service.update(owner, foodId, food("Changed food", 100, DishUnit.GRAM, 999));
        var nutrition = (com.jllado.weightcontrol.api.dto.CoachDtos.NutritionContext) context.getHealthContext(owner, date, date, java.util.Set.of(CoachDomain.NUTRITION)).data().get(CoachDomain.NUTRITION);
        assertEquals(250, nutrition.dailyTotals().getFirst().calories());
        assertTrue(nutrition.dailyTotals().getFirst().macrosComplete());
        var stored = meals.findAll(owner).getFirst().getDishes().getFirst();
        assertEquals("Rice", stored.getName());
        assertEquals(new BigDecimal("25.000"), stored.getQuantity());
        assertEquals(new BigDecimal("0.25"), stored.getProteinGrams());
        assertEquals(25, stored.getReferenceCalories());
        assertEquals(meal.getId(), meals.findAll(owner).getFirst().getId());
    }

    @Test void correctsPortionsAndKeepsMealAndRecipeSnapshotsIndependent() {
        var user = user("snapshot");
        var oats = food("Oats, 60 g", 1, DishUnit.SERVING, 206);
        service.create(user, oats);
        var meal = meals.create(user, meal(oats));
        var recipe = recipes.create(user, new RecipeRequest("Breakfast", BigDecimal.ONE, List.of(oats)));
        var catalog = service.findAll(user).getFirst();
        var corrected = service.update(user, catalog.id(), food(oats.name(), 60, DishUnit.GRAM, 206));
        assertEquals(206, corrected.calories());
        assertEquals(new BigDecimal("60"), corrected.reference().quantity());
        var scaled = service.update(user, catalog.id(), new MealDishRequest(oats.name(), 206, null, null, null, new BigDecimal("120"), DishUnit.GRAM, corrected.reference(), false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        assertEquals(412, scaled.calories());
        assertEquals(new BigDecimal("16.00"), scaled.proteinGrams());
        assertEquals(new BigDecimal("68.00"), scaled.carbohydrateGrams());
        assertEquals(new BigDecimal("8.00"), scaled.fatGrams());
        assertEquals("SERVING", jdbc.queryForObject("select unit from meal_dishes where meal_id = ?", String.class, meal.getId()));
        assertEquals(206, recipes.find(user, recipe.id()).ingredients().getFirst().calories());
        service.delete(user, catalog.id());
        assertTrue(service.findAll(user).isEmpty());
        assertEquals(206, meals.findAll(user).getFirst().getCalories());
        assertEquals(1, recipes.findAll(user).size());
    }

    @Test void preservesEditedAndDeletedNamesAcrossManualAndCoachWritesAndAllowsExplicitRestoration() {
        var user = user("registration");
        service.create(user, food("Oats", 1, DishUnit.SERVING, 100));
        var first = meals.create(user, meal(food(" Oats ", 1, DishUnit.SERVING, 100)));
        var id = service.findAll(user).getFirst().id();
        service.update(user, id, food("Oats", 60, DishUnit.GRAM, 206));
        meals.update(user, first.getId(), meal(food("OATS", 1, DishUnit.SERVING, 300)));
        assertEquals(206, service.findAll(user).getFirst().calories());
        service.update(user, id, food("Rolled oats", 60, DishUnit.GRAM, 206));
        var coach = coach(food("Oats", 1, DishUnit.SERVING, 400));
        var second = meals.createConfirmed(user, coach);
        assertEquals(List.of("Rolled oats"), service.findAll(user).stream().map(CatalogFoodResponse::name).toList());
        service.delete(user, id);
        meals.updateConfirmed(user, second.getId(), coach(food("Rolled oats", 1, DishUnit.SERVING, 500)));
        assertTrue(service.findAll(user).isEmpty());
        var restored = service.create(user, food("ROLLED OATS", 100, DishUnit.GRAM, 350));
        assertEquals(id, restored.id());
        assertEquals(350, restored.calories());
        service.create(user, food("Oats", 1, DishUnit.SERVING, 200));
        assertEquals(2, service.findAll(user).size());
        meals.updateConfirmed(user, second.getId(), coach(food("Milk", 60, DishUnit.MILLILITRE, 30)));
        assertEquals(3, service.findAll(user).size());
        meals.delete(user, first.getId());
        assertEquals(3, service.findAll(user).size());
    }

    @Test void enforcesOwnershipUniquenessAndRollback() {
        var owner = user("owner");
        var other = user("other");
        var request = food("Oats", 1, DishUnit.SERVING, 206);
        var saved = service.create(owner, request);
        assertThrows(BadRequestException.class, () -> service.create(owner, food(" OATS ", 1, DishUnit.SERVING, 1)));
        assertDoesNotThrow(() -> service.create(other, request));
        assertThrows(NotFoundException.class, () -> service.update(other, saved.id(), request));
        assertThrows(NotFoundException.class, () -> service.delete(other, saved.id()));
        var rice = service.create(owner, food("Rice", 1, DishUnit.SERVING, 100));
        assertThrows(BadRequestException.class, () -> service.update(owner, saved.id(), food("Rice", 1, DishUnit.SERVING, 1)));
        service.delete(owner, rice.id());
        service.update(owner, saved.id(), food("Rice", 60, DishUnit.GRAM, 206));
        assertEquals(List.of("Rice"), service.findAll(owner).stream().map(CatalogFoodResponse::name).toList());
        assertThrows(BadRequestException.class, () -> service.update(owner, saved.id(), new MealDishRequest("Invalid", 1, null, null, null, null, null, null, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false)));
        assertEquals("Rice", service.findAll(owner).getFirst().name());
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            meals.create(owner, meal(food("Rollback", 1, DishUnit.SERVING, 100)));
            throw new IllegalStateException("Rollback meal and registration together");
        }));
        assertEquals(1, service.findAll(owner).size());
        assertTrue(meals.findAll(owner).isEmpty());
        var unknown = service.create(owner, new MealDishRequest("Unknown macros", 10, null, null, null, BigDecimal.ONE, DishUnit.UNIT, null, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        assertNull(unknown.proteinGrams());
        assertNull(unknown.reference().fatGrams());
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, new CoachMealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, 10, null, null, null, null, null, MealSource.GPT_IMAGE_ESTIMATE, false, List.of(), null)));
    }
    @Test void registersOnlyAutomaticallySelectedNewCoachFoods() {
        var owner = user("selected-coach-foods");
        var oats = food("Oats", 100, DishUnit.GRAM, 350);
        var manual = meals.create(owner, meal(oats));
        meals.update(owner, manual.getId(), meal(food("Manual edit", 1, DishUnit.UNIT, 50)));
        assertTrue(service.findAll(owner).isEmpty());
        var uncertain = completeCoachFood(new CoachMealDishRequest("Possible oats variant", 100, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, DishUnit.SERVING, null, false, null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false));
        var selected = coach(oats).dishes().getFirst();
        var request = new CoachMealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, 450, null, null, null,
            java.time.LocalTime.NOON, null, MealSource.MANUAL, true, List.of(uncertain, selected), 10, null, 4);
        var saved = meals.createConfirmed(owner, request);
        assertEquals(2, saved.getDishes().size());
        assertEquals(450, saved.getCalories());
        assertEquals(List.of("Oats"), service.findAll(owner).stream().map(CatalogFoodResponse::name).toList());
        meals.updateConfirmed(owner, saved.getId(), request);
        assertEquals(1, service.findAll(owner).size());
        var rejected = new CoachMealRequest(request.date(), request.mealType(), 450, null, null, null,
            request.mealTime(), null, request.source(), false, List.of(coach(food("New food", 1, DishUnit.UNIT, 20)).dishes().getFirst()), 10, null, 4);
        assertThrows(BadRequestException.class, () -> meals.createConfirmed(owner, rejected));
        assertEquals(1, service.findAll(owner).size());
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            meals.createConfirmed(owner, coach(food("Rolled back", 1, DishUnit.UNIT, 20)));
            throw new IllegalStateException("rollback");
        }));
        assertEquals(1, service.findAll(owner).size());
        var other = user("selected-other");
        meals.createConfirmed(other, coach(oats));
        assertEquals(1, service.findAll(other).size());
    }

    @Test void waitingLegacyFoodAndRecipeWritesReadTheCommittedSaturatedFatBeforeReplacement() throws Exception {
        var owner = user("concurrent-saturated-fat");
        var legacy = food("Oats", 100, DishUnit.GRAM, 350);
        var catalog = service.create(owner, legacy);
        var recipeRequest = new RecipeRequest("Oat dish", BigDecimal.ONE, List.of(legacy), 3);
        var recipe = recipes.create(owner, recipeRequest);
        var started = new java.util.concurrent.CountDownLatch(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var waiting = transactions.execute(status -> {
                users.findByIdForUpdate(owner.getId()).orElseThrow();
                jdbc.update("UPDATE catalog_foods SET saturated_fat_grams=1, reference_saturated_fat_grams=1, saturated_fat_source='Label', saturated_fat_estimated=false WHERE id=?", catalog.id());
                jdbc.update("UPDATE recipe_ingredients SET saturated_fat_grams=1, reference_saturated_fat_grams=1, saturated_fat_source='Label', saturated_fat_estimated=false WHERE recipe_id=?", recipe.id());
                var updates = List.of(pool.submit(() -> {
                    started.countDown();
                    return assertThrows(BadRequestException.class, () -> service.update(owner, catalog.id(), legacy));
                }), pool.submit(() -> {
                    started.countDown();
                    return assertThrows(BadRequestException.class, () -> recipes.update(owner, recipe.id(), recipeRequest));
                }));
                try {
                    assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    for (var update : updates) assertThrows(java.util.concurrent.TimeoutException.class, () -> update.get(200, java.util.concurrent.TimeUnit.MILLISECONDS));
                } catch (InterruptedException e) { throw new RuntimeException(e); }
                return updates;
            });
            for (var result : waiting) assertTrue(result.get(10, java.util.concurrent.TimeUnit.SECONDS).getMessage().contains("saturated fat"));
        }
        assertEquals(new BigDecimal("1.00"), service.findAll(owner).getFirst().saturatedFatGrams());
        assertEquals(new BigDecimal("1.00"), recipes.find(owner, recipe.id()).ingredients().getFirst().saturatedFatGrams());
    }

    @Test void concurrentSelectedNamesKeepOneCatalogSnapshot() throws Exception {
        var owner = user("concurrent-registration");
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks = java.util.stream.IntStream.range(0, 2).mapToObj(index -> executor.submit(() -> {
                start.await();
                transactions.executeWithoutResult(status -> {
                    var food = new MealDish();
                    food.setName(index == 0 ? "Oats" : " OATS ");
                    DishNutrition.apply(food, food("Oats", 100, DishUnit.GRAM, 350 + index));
                    service.register(owner, List.of(food));
                });
                return true;
            })).toList();
            start.countDown();
            for (var task : tasks) assertTrue(task.get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals(1, service.findAll(owner).size());
        assertTrue(List.of(350, 351).contains(service.findAll(owner).getFirst().calories()));
    }

    @Test void loggedDishEvidenceMatchesOnlyTheOwnersExactNormalizedNameAndUnitNewestFirst() {
        var owner = user("dish-evidence-owner");
        var other = user("dish-evidence-other");
        var date = LocalDate.of(2026, 8, 12);
        var cafe = food("Café", 100, DishUnit.GRAM, 100);
        var first = meals.create(owner, meal(cafe));
        var second = meals.create(owner, meal(date, cafe, food("CAFÉ", 125, DishUnit.GRAM, 125)));
        var older = meals.create(owner, meal(date.minusDays(1), cafe));
        jdbc.update("UPDATE meal_dishes SET name = '  cAfÉ  ' WHERE id = ?", older.getDishes().getFirst().getId());
        meals.create(other, meal(cafe));
        meals.create(owner, meal(food("Café", 1, DishUnit.UNIT, 100)));
        meals.create(owner, meal(food("Cafe", 100, DishUnit.GRAM, 100)));
        var deleted = meals.create(owner, meal(cafe));
        meals.delete(owner, deleted.getId());

        var evidence = mealRepository.findDishEvidence(owner, "café", DishUnit.GRAM);
        assertEquals(List.of(second.getDishes().get(1).getId(), second.getDishes().getFirst().getId(),
            first.getDishes().getFirst().getId(), older.getDishes().getFirst().getId()), evidence.stream().map(MealDish::getId).toList());
    }

    private User user(String name) { var user = new User(); user.setEmail(name + "@example.com"); return users.save(user); }
    private MealDishRequest food(String name, int quantity, DishUnit unit, int calories) {
        return new MealDishRequest(name, calories, new BigDecimal("8"), new BigDecimal("34"), new BigDecimal("4"), BigDecimal.valueOf(quantity), unit, null, false, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, "Test composition", false);
    }
    private MealRequest meal(MealDishRequest food) { return meal(LocalDate.of(2026, 8, 12), food); }
    private MealRequest meal(LocalDate date, MealDishRequest... foods) { return new MealRequest(date, MealType.SNACK, 0, null, null, null, null, null, List.of(foods), null); }
    private CoachMealRequest coach(MealDishRequest food) {
        var proposed = new CoachMealDishRequest(food.name(), food.calories(), food.proteinGrams(), food.carbohydrateGrams(), food.fatGrams(),
            food.quantity(), food.unit(), food.reference(), true, null, food.vitaminDMicrograms(), food.omega3Milligrams(),
            food.magnesiumMilligrams(), food.nutrientSource(), food.nutrientsEstimated(), food.epaDhaMilligrams(),
            food.epaDhaSource(), food.epaDhaEstimated(), food.alaMilligrams(), food.alaSource(), food.alaEstimated(),
            food.fiberGrams(), food.fiberSource(), food.fiberEstimated(), food.saltGrams(), food.saltSource(), food.saltEstimated(),
            food.saturatedFatGrams(), food.saturatedFatSource(), food.saturatedFatEstimated());
        return new CoachMealRequest(LocalDate.of(2026, 8, 12), MealType.SNACK, food.calories(), food.proteinGrams(),
            food.carbohydrateGrams(), food.fatGrams(), null, null, MealSource.GPT_IMAGE_ESTIMATE, true,
            List.of(completeCoachFood(proposed)), 10, null, 4);
    }
    private CoachMealDishRequest completeCoachFood(CoachMealDishRequest partial) {
        var normalized = new MealDish();
        DishNutrition.apply(normalized, partial.meal());
        var sourceReference = DishReference.from(normalized);
        var reference = new DishReference(sourceReference.quantity(), sourceReference.calories(),
            sourceReference.proteinGrams(), sourceReference.carbohydrateGrams(), sourceReference.fatGrams(),
            sourceReference.vitaminDMicrograms(), known(sourceReference.omega3Milligrams()), sourceReference.magnesiumMilligrams(),
            known(sourceReference.epaDhaMilligrams()), known(sourceReference.alaMilligrams()), known(sourceReference.fiberGrams()), known(sourceReference.saltGrams()), known(sourceReference.saturatedFatGrams()));
        return new CoachMealDishRequest(partial.name(), normalized.getCalories(), normalized.getProteinGrams(),
            normalized.getCarbohydrateGrams(), normalized.getFatGrams(), partial.quantity(), partial.unit(), reference,
            partial.addToCatalog(), partial.fruit(), normalized.getVitaminDMicrograms(), known(normalized.getOmega3Milligrams()),
            normalized.getMagnesiumMilligrams(), partial.nutrientSource(), partial.nutrientsEstimated(),
            known(normalized.getEpaDhaMilligrams()), source(partial.epaDhaSource()), estimated(partial.epaDhaEstimated()),
            known(normalized.getAlaMilligrams()), source(partial.alaSource()), estimated(partial.alaEstimated()),
            known(normalized.getFiberGrams()), source(partial.fiberSource()), estimated(partial.fiberEstimated()),
            known(normalized.getSaltGrams()), source(partial.saltSource()), estimated(partial.saltEstimated()),
            known(normalized.getSaturatedFatGrams()), source(partial.saturatedFatSource()), estimated(partial.saturatedFatEstimated()));
    }
    private BigDecimal known(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private String source(String value) { return value == null ? "Test composition estimate" : value; }
    private boolean estimated(Boolean value) { return value == null || value; }
}
