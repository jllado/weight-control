package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealDishRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.MealResponse;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.Draft;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.PendingPreviewMatch;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.Preview;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.PreviewFood;
import com.jllado.weightcontrol.api.dto.MealPreparationDtos.RecoveredPreview;
import com.jllado.weightcontrol.domain.CoachMealDraft;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.CoachMealDraftRepository;
import com.jllado.weightcontrol.repository.MealRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.service.GptActionNotificationService.CreatedResult;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CoachMealPreviewService {
    private static final Duration LIFETIME = Duration.ofHours(24);
    private final UserRepository users;
    private final CoachMealDraftRepository drafts;
    private final CoachMealPreparation preparation;
    private final MealService meals;
    private final MealRepository savedMeals;
    private final CoachMealCreateService creates;
    private final ObjectMapper payloadMapper;

    public CoachMealPreviewService(UserRepository users, CoachMealDraftRepository drafts, CoachMealPreparation preparation,
                                  CoachMealCreateService creates, MealService meals, MealRepository savedMeals, ObjectMapper mapper) {
        this.users = users;
        this.drafts = drafts;
        this.preparation = preparation;
        this.meals = meals;
        this.savedMeals = savedMeals;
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
        return new Preview(previewId, meal.date(), meal.mealTime(), meal.mealType(), meal.durationMinutes(),
            foods(meal), meal.calories(), draft.assumptions(), catalogAdditions(meal));
    }

    @Transactional(readOnly = true)
    public RecoveredPreview recover(User user, PendingPreviewMatch match) {
        var matches = drafts.findPendingCandidates(user.getId(), Instant.now(), match.date().toString(), match.mealType().name(),
            match.estimatedCalories()).stream().map(this::readMeal).filter(meal -> meal.mealTime().equals(match.mealTime())).limit(2).toList();
        if (matches.isEmpty()) throw new NotFoundException("No matching pending meal preview");
        if (matches.size() > 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Multiple pending meal previews match these details");
        var meal = matches.getFirst();
        var foods = foods(meal);
        if (hasIndistinguishableSavedMeal(user, meal, foods)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A saved meal matches this pending preview");
        }
        return new RecoveredPreview(meal.requestKey(), meal.date(), meal.mealType(), meal.mealTime(), meal.durationMinutes(),
            foods, meal.calories(), catalogAdditions(meal));
    }

    private boolean hasIndistinguishableSavedMeal(User owner, CoachMealRequest meal, List<PreviewFood> foods) {
        var expected = portionCounts(foods.stream());
        // The saved meal's TIME column retains seconds; pending payloads retain the full requested time.
        var savedTime = meal.mealTime().withNano(0);
        return savedMeals.findByUserAndMealDateAndMealTypeOrderByMealSequenceAsc(owner, meal.date(), meal.mealType()).stream()
            .filter(saved -> savedTime.equals(saved.getMealTime()) && meal.calories().equals(saved.getCalories()))
            .anyMatch(saved -> expected.equals(portionCounts(saved.getDishes().stream()
                .map(food -> new PreviewFood(food.getName(), food.getQuantity(), food.getUnit())))));
    }

    private static Map<PreviewFood, Long> portionCounts(Stream<PreviewFood> foods) {
        return foods.collect(Collectors.groupingBy(food -> new PreviewFood(food.name(), food.quantity().stripTrailingZeros(), food.unit()),
            Collectors.counting()));
    }

    private static List<PreviewFood> foods(CoachMealRequest meal) {
        return meal.dishes().stream().map(food -> new PreviewFood(food.name(), food.quantity(), food.unit())).toList();
    }

    private static List<String> catalogAdditions(CoachMealRequest meal) {
        return meal.dishes().stream().filter(CoachMealDishRequest::addToCatalog).map(CoachMealDishRequest::name).distinct().toList();
    }

    public CreatedResult<MealResponse> confirm(User user, UUID previewId, boolean confirmed) {
        if (!confirmed) throw new BadRequestException("Meal write requires explicit confirmation");
        var owner = users.findByIdForUpdate(user.getId()).orElseThrow();
        var draft = drafts.findByUserAndId(owner, previewId.toString());
        if (draft.isEmpty()) return creates.replayPreview(owner, previewId);
        var pending = draft.get();
        if (!pending.getExpiresAt().isAfter(Instant.now())) throw new ResponseStatusException(HttpStatus.GONE, "Meal preview has expired");
        var result = creates.createKeyed(owner, readMeal(pending), true);
        drafts.delete(pending);
        return result;
    }

    private CoachMealRequest readMeal(CoachMealDraft pending) {
        try {
            return payloadMapper.readValue(pending.getPayload(), CoachMealRequest.class);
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
