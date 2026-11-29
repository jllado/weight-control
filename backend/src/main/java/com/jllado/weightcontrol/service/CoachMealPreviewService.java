package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealDishRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.MealResponse;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.Draft;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.Preview;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.PreviewFood;
import com.jllado.weightcontrol.domain.CoachMealDraft;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.CoachMealDraftRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.service.GptActionNotificationService.CreatedResult;
import jakarta.transaction.Transactional;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CoachMealPreviewService {
    private static final Duration LIFETIME = Duration.ofHours(24);
    private final UserRepository users;
    private final CoachMealDraftRepository drafts;
    private final CoachMealPreparation preparation;
    private final MealService meals;
    private final CoachMealCreateService creates;
    private final ObjectMapper payloadMapper;

    public CoachMealPreviewService(UserRepository users, CoachMealDraftRepository drafts, CoachMealPreparation preparation,
                                  CoachMealCreateService creates, MealService meals, ObjectMapper mapper) {
        this.users = users;
        this.drafts = drafts;
        this.preparation = preparation;
        this.meals = meals;
        this.creates = creates;
        // Absent optional request values must stay absent (in particular, an explicitly null rating is invalid).
        this.payloadMapper = mapper.copy().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    public Preview prepare(User user, Draft draft) {
        meals.requireAvailableSlot(user, draft.date(), draft.mealType(), null);
        var previewId = UUID.randomUUID();
        var meal = preparation.prepare(user, draft, previewId);
        try {
            drafts.save(new CoachMealDraft(previewId.toString(), user, Instant.now().plus(LIFETIME), payloadMapper.writeValueAsString(meal)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not store the prepared meal", exception);
        }
        var foods = meal.dishes().stream().map(food -> new PreviewFood(food.name(), food.quantity(), food.unit())).toList();
        var additions = meal.dishes().stream().filter(CoachMealDishRequest::addToCatalog).map(CoachMealDishRequest::name).distinct().toList();
        return new Preview(previewId, meal.date(), meal.mealTime(), meal.mealType(), meal.durationMinutes(), foods, meal.calories(), draft.assumptions(), additions);
    }

    public CreatedResult<MealResponse> confirm(User user, UUID previewId, boolean confirmed) {
        if (!confirmed) throw new BadRequestException("Meal write requires explicit confirmation");
        var owner = users.findByIdForUpdate(user.getId()).orElseThrow();
        var draft = drafts.findByUserAndId(owner, previewId.toString());
        if (draft.isEmpty()) return creates.replayPreview(owner, previewId);
        var pending = draft.get();
        if (!pending.getExpiresAt().isAfter(Instant.now())) throw new ResponseStatusException(HttpStatus.GONE, "Meal preview has expired");
        try {
            var request = payloadMapper.readValue(pending.getPayload(), CoachMealRequest.class);
            var result = creates.createKeyed(owner, request, true);
            drafts.delete(pending);
            return result;
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not read the stored meal preview", exception);
        }
    }

    public boolean discard(User user, UUID previewId) {
        return drafts.discard(user, previewId.toString()) == 1;
    }

    @Scheduled(cron = "0 */15 * * * *", zone = "UTC")
    public void purgeExpired() {
        drafts.purgeExpired(Instant.now());
    }
}
