package com.jllado.weightcontrol.service;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRequest;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.Draft;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.PendingPreviewMatch;
import com.jllado.weightcontrol.domain.CoachMealDraft;
import com.jllado.weightcontrol.domain.MealType;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.CoachMealDraftRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.MariaDBContainer;

@SpringBootTest(properties = {"app.auth.google-client-id=test-client-id", "app.chat-gpt-actions.public-base-url=https://test.example",
    "app.chat-gpt-actions.file-signing-secret=test-file-signing-secret-32-bytes-long"})
class CoachMealPreviewPersistenceTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {
        @Bean @ServiceConnection MariaDBContainer<?> database() {
            return new MariaDBContainer<>("mariadb:11.8").withDatabaseName("meal_previews");
        }
    }

    @Autowired CoachMealPreviewService previews;
    @Autowired CoachMealDraftRepository drafts;
    @Autowired CoachMealCreateService creates;
    @Autowired MealService meals;
    @Autowired UserRepository users;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;

    @Test void preparingOnlyStoresThePrivateFrozenDraftAndRejectsUnconfirmedOrForeignConsumption() throws Exception {
        var owner = user();
        var foreign = user();
        var request = draft();
        var earliestExpiry = Instant.now().truncatedTo(ChronoUnit.MICROS).plus(Duration.ofHours(24));
        var preview = previews.prepare(owner, request);
        var latestExpiry = Instant.now().plus(Duration.ofHours(24));
        assertThat(preview.foods()).hasSize(1);
        assertThat(preview.foods().getFirst().name()).isEqualTo("California roll");
        assertThat(preview.foods().getFirst().quantity()).isEqualByComparingTo("4");
        assertThat(preview.estimatedCalories()).isEqualTo(164);
        assertThat(preview.catalogAdditions()).containsExactly("California roll");
        assertThat(preview.assumptions()).containsExactly("Synthetic portion estimate.");
        assertThat(count("coach_meal_drafts", owner)).isEqualTo(1);
        var expiration = drafts.findById(preview.previewId().toString()).orElseThrow().getExpiresAt();
        assertThat(expiration).isBetween(earliestExpiry, latestExpiry);
        for (String table : List.of("meals", "catalog_foods", "coach_meal_create_receipts", "in_app_notifications", "fasting_periods", "personal_record_snapshots")) {
            assertThat(count(table, owner)).as(table).isZero();
        }
        assertThrows(BadRequestException.class, () -> previews.confirm(owner, preview.previewId(), false));
        assertThrows(NotFoundException.class, () -> previews.confirm(foreign, preview.previewId(), true));
        assertThat(previews.discard(foreign, preview.previewId())).isFalse();
        assertThat(count("coach_meal_drafts", owner)).isEqualTo(1);
        assertThat(previews.discard(owner, preview.previewId())).isTrue();
        assertThat(previews.discard(owner, preview.previewId())).isFalse();
        assertThat(count("coach_meal_drafts", owner)).isZero();
        assertThrows(NotFoundException.class, () -> previews.confirm(owner, preview.previewId(), true));
        assertThat(count("meals", owner)).isZero();
    }

    @Test void recoveryReturnsOnlyTheOwnersExactFrozenPreviewUntilConfirmation() throws Exception {
        var owner = user();
        var other = user();
        var request = draft();
        var preview = previews.prepare(owner, request);
        var id = preview.previewId().toString();
        var before = drafts.findById(id).orElseThrow();
        var frozen = before.getPayload();
        var match = new PendingPreviewMatch(request.date(), MealType.DINNER, LocalTime.parse("23:30:00"), 164);
        assertThrows(NotFoundException.class, () -> previews.recover(other, match));
        var foreign = previews.prepare(other, request);
        for (var mismatch : List.of(
            new PendingPreviewMatch(match.date().minusDays(1), match.mealType(), match.mealTime(), 164),
            new PendingPreviewMatch(match.date(), MealType.SNACK, match.mealTime(), 164),
            new PendingPreviewMatch(match.date(), match.mealType(), match.mealTime().plusSeconds(1), 164),
            new PendingPreviewMatch(match.date(), match.mealType(), match.mealTime(), 165))) {
            assertThrows(NotFoundException.class, () -> previews.recover(owner, mismatch));
        }

        var recovered = previews.recover(owner, match);
        assertThat(recovered.previewId()).isEqualTo(preview.previewId());
        assertThat(recovered.date()).isEqualTo(preview.date());
        assertThat(recovered.mealType()).isEqualTo(preview.mealType());
        assertThat(recovered.mealTime()).isEqualTo(preview.mealTime());
        assertThat(recovered.durationMinutes()).isEqualTo(preview.durationMinutes());
        assertThat(recovered.estimatedCalories()).isEqualTo(preview.estimatedCalories());
        assertThat(recovered.foods()).isEqualTo(preview.foods());
        assertThat(recovered.catalogAdditions()).isEqualTo(preview.catalogAdditions());
        var after = drafts.findById(id).orElseThrow();
        assertThat(after.getPayload()).isEqualTo(frozen);
        assertThat(after.getExpiresAt()).isEqualTo(before.getExpiresAt());
        assertThat(count("coach_meal_drafts", owner)).isOne();
        for (var table : List.of("meals", "catalog_foods", "coach_meal_create_receipts", "in_app_notifications")) {
            assertThat(count(table, owner)).as(table).isZero();
        }

        assertThat(previews.confirm(owner, recovered.previewId(), true).created()).isTrue();
        assertThrows(NotFoundException.class, () -> previews.recover(owner, match));
        assertThat(previews.recover(other, match).previewId()).isEqualTo(foreign.previewId());
    }

    @Test void recoversAnExistingSerializedDinnerWithMinutePrecisionAndEveryOriginalPortion() throws Exception {
        var owner = user();
        var id = UUID.randomUUID();
        var body = (ObjectNode) mapper.readTree(new ClassPathResource("coach/corrected-dinner.json").getInputStream());
        body.put("requestKey", id.toString());
        var frozen = mapper.writeValueAsString(body);
        drafts.save(new CoachMealDraft(id.toString(), owner, Instant.now().plus(Duration.ofHours(1)), frozen));

        var match = new PendingPreviewMatch(LocalDate.of(2026, 11, 27), MealType.DINNER, LocalTime.parse("23:30:00"), 1008);
        var recovered = previews.recover(owner, match);
        assertThat(recovered.previewId()).isEqualTo(id);
        assertThat(recovered.foods()).extracting(food -> food.name()).containsExactly(
            "California roll", "Miso soup", "Chicken yakisoba", "Protein milk", "Cereal");
        assertThat(recovered.foods()).extracting(food -> food.quantity().stripTrailingZeros().toPlainString())
            .containsExactly("4", "1", "240", "2", "60");
        assertThat(recovered.catalogAdditions()).isEmpty();
        assertThat(drafts.findById(id.toString()).orElseThrow().getPayload()).isEqualTo(frozen);
        assertThat(count("meals", owner)).isZero();
    }

    @Test void ambiguousAndExpiredRecoveryPreservesAllRowsAndOnlyAnExactSurvivorCanBeRecovered() throws Exception {
        var owner = user();
        ObjectNode body = mapper.valueToTree(draft());
        body.put("mealTime", "23:30:07.123456789");
        var original = mapper.treeToValue(body, Draft.class);
        var first = previews.prepare(owner, original);
        // Different dishes and duration can yield the same visible match fields.
        ((ObjectNode) body.get("foods").get(0)).put("name", "A different roll");
        body.put("durationMinutes", 45);
        var second = previews.prepare(owner, mapper.treeToValue(body, Draft.class));
        var match = new PendingPreviewMatch(original.date(), original.mealType(), original.mealTime(), first.estimatedCalories());
        assertThat(assertThrows(ResponseStatusException.class, () -> previews.recover(owner, match)).getStatusCode().value()).isEqualTo(409);
        assertThat(count("coach_meal_drafts", owner)).isEqualTo(2);
        assertThrows(NotFoundException.class, () -> previews.recover(owner,
            new PendingPreviewMatch(match.date(), match.mealType(), match.mealTime().minusNanos(1), match.estimatedCalories())));

        jdbc.update("update coach_meal_drafts set expires_at = from_unixtime(?) where id = ?",
            Instant.now().minusSeconds(1).getEpochSecond(), first.previewId().toString());
        var recovered = previews.recover(owner, match);
        assertThat(recovered.previewId()).isEqualTo(second.previewId());
        assertThat(recovered.foods()).isEqualTo(second.foods());
        assertThat(recovered.durationMinutes()).isEqualTo(45);
        assertThat(previews.discard(owner, recovered.previewId())).isTrue();
        assertThrows(NotFoundException.class, () -> previews.recover(owner, match));
        assertThat(drafts.existsById(first.previewId().toString())).isTrue();
        assertThat(count("meals", owner)).isZero();
    }

    @Test void aSavedIdenticalSnackPreventsRecoveringItsPendingTwinButADifferentSnackIsRecoverable() throws Exception {
        var owner = user();
        ObjectNode body = mapper.valueToTree(draft());
        body.put("mealType", "SNACK").put("mealTime", "23:30:07.123");
        var food = (ObjectNode) body.get("foods").get(0);
        food.put("addToCatalog", false);
        var snack = mapper.treeToValue(body, Draft.class);
        var first = previews.prepare(owner, snack);
        var second = previews.prepare(owner, snack);
        assertThat(previews.confirm(owner, first.previewId(), true).created()).isTrue();

        var match = new PendingPreviewMatch(snack.date(), MealType.SNACK, snack.mealTime(), first.estimatedCalories());
        assertThat(assertThrows(ResponseStatusException.class, () -> previews.recover(owner, match)).getStatusCode().value()).isEqualTo(409);
        assertThat(count("meals", owner)).isOne();
        assertThat(count("coach_meal_drafts", owner)).isOne();
        assertThat(drafts.existsById(second.previewId().toString())).isTrue();
        assertThat(previews.confirm(owner, first.previewId(), true).created()).isFalse();

        assertThat(previews.discard(owner, second.previewId())).isTrue();
        food.put("name", "A different roll");
        var distinct = previews.prepare(owner, mapper.treeToValue(body, Draft.class));
        assertThat(previews.recover(owner, match).previewId()).isEqualTo(distinct.previewId());
        assertThat(count("meals", owner)).isOne();
    }

    @Test void aSavedDinnerPreventsAnotherDinnerPreviewWhileSnacksCanRepeat() throws Exception {
        var owner = user();
        var original = draft();
        previews.confirm(owner, previews.prepare(owner, original).previewId(), true);
        var error = assertThrows(BadRequestException.class, () -> previews.prepare(owner, original));
        assertThat(error.getMessage()).contains("Meal already exists");
        assertThat(count("coach_meal_drafts", owner)).isZero();

        ObjectNode snackInput = mapper.valueToTree(original);
        snackInput.put("mealType", "SNACK");
        ((ObjectNode) snackInput.get("foods").get(0)).put("addToCatalog", false);
        var snack = mapper.treeToValue(snackInput, Draft.class);
        previews.confirm(owner, previews.prepare(owner, snack).previewId(), true);
        assertThat(previews.prepare(owner, snack).previewId()).isNotNull();
    }

    @Test void rejectedAndPurgedExpirationsCannotBecomeMealsAndUnexpiredDraftsSurviveCleanup() throws Exception {
        var owner = user();
        var expired = previews.prepare(owner, draft()).previewId();
        var fresh = previews.prepare(owner, draft()).previewId();
        var expiredAt = Instant.now().minusSeconds(1).truncatedTo(ChronoUnit.SECONDS);
        jdbc.update("update coach_meal_drafts set expires_at = from_unixtime(?) where id = ?", expiredAt.getEpochSecond(), expired.toString());
        assertThat(drafts.findById(expired.toString()).orElseThrow().getExpiresAt()).isEqualTo(expiredAt);
        assertThat(assertThrows(ResponseStatusException.class, () -> previews.confirm(owner, expired, true)).getStatusCode().value()).isEqualTo(410);
        previews.purgeExpired();
        assertThrows(NotFoundException.class, () -> previews.confirm(owner, expired, true));
        assertThat(count("meals", owner)).isZero();
        assertThat(previews.confirm(owner, fresh, true).created()).isTrue();
        assertThat(count("coach_meal_drafts", owner)).isZero();
    }

    @Test void rollbackRestoresTheDraftAndConcurrentConfirmationsReturnOneMealAndOneReceipt() throws Exception {
        var owner = user();
        var previewId = previews.prepare(owner, draft()).previewId();
        transactions.executeWithoutResult(status -> {
            assertThat(previews.confirm(owner, previewId, true).created()).isTrue();
            status.setRollbackOnly();
        });
        assertThat(count("meals", owner)).isZero();
        assertThat(count("coach_meal_create_receipts", owner)).isZero();
        assertThat(count("coach_meal_drafts", owner)).isEqualTo(1);
        var gate = new CyclicBarrier(2);
        Callable<GptActionNotificationService.CreatedResult<com.jllado.weightcontrol.api.dto.MealDtos.MealResponse>> call = () -> {
            gate.await(5, TimeUnit.SECONDS);
            return previews.confirm(owner, previewId, true);
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(call);
            var second = pool.submit(call);
            var a = first.get(20, TimeUnit.SECONDS);
            var b = second.get(20, TimeUnit.SECONDS);
            assertThat(a.result().id()).isEqualTo(b.result().id());
            assertThat(a.created()).isNotEqualTo(b.created());
            assertThat(previews.discard(owner, previewId)).isFalse();
            assertThrows(BadRequestException.class, () -> previews.confirm(owner, previewId, false));
            assertThat(previews.confirm(owner, previewId, true).result().id()).isEqualTo(a.result().id());
            meals.delete(owner, a.result().id());
        }
        assertThat(count("meals", owner)).isZero();
        assertThat(count("coach_meal_create_receipts", owner)).isEqualTo(1);
        assertThat(count("coach_meal_drafts", owner)).isZero();
        assertThat(assertThrows(ResponseStatusException.class, () -> previews.confirm(owner, previewId, true)).getStatusCode().value()).isEqualTo(410);
    }

    @Test void legacyCreateCannotClaimAPendingPreviewOrMakeAnUnissuedIdConfirmable() throws Exception {
        var owner = user();
        var preview = previews.prepare(owner, draft());
        var body = (ObjectNode) mapper.readTree(new ClassPathResource("coach/corrected-dinner.json").getInputStream());
        body.put("requestKey", preview.previewId().toString());
        assertThat(assertThrows(ResponseStatusException.class, () -> creates.create(owner, mapper.treeToValue(body, CoachMealRequest.class))).getStatusCode().value()).isEqualTo(409);
        assertThat(count("meals", owner)).isZero();
        var legacyKey = UUID.randomUUID();
        body.put("requestKey", legacyKey.toString());
        creates.create(owner, mapper.treeToValue(body, CoachMealRequest.class));
        assertThrows(NotFoundException.class, () -> previews.confirm(owner, legacyKey, true));
        assertThat(count("meals", owner)).isEqualTo(1);
    }

    private User user() {
        var owner = new User();
        owner.setEmail("preview-" + UUID.randomUUID() + "@example.com");
        return users.save(owner);
    }

    private int count(String table, User owner) {
        return jdbc.queryForObject("select count(*) from " + table + " where user_id = ?", Integer.class, owner.getId());
    }

    private Draft draft() throws Exception {
        var first = (ObjectNode) mapper.readTree(new ClassPathResource("coach/corrected-dinner.json").getInputStream()).get("dishes").get(0);
        first.retain("name", "quantity", "unit", "reference", "fruit", "nutrientSource", "nutrientsEstimated", "epaDhaSource", "epaDhaEstimated",
            "alaSource", "alaEstimated", "fiberSource", "fiberEstimated", "saltSource", "saltEstimated", "saturatedFatSource", "saturatedFatEstimated");
        first.put("addToCatalog", true);
        var draft = mapper.createObjectNode().put("date", "2026-11-27").put("mealType", "DINNER").put("mealTime", "23:30")
            .put("source", "MANUAL").put("durationMinutes", 30);
        draft.putArray("assumptions").add("Synthetic portion estimate.");
        draft.putArray("foods").add(first);
        return mapper.treeToValue(draft, Draft.class);
    }
}
