package com.jllado.weightcontrol.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jllado.weightcontrol.api.dto.MealDtos.CoachMealRequest;
import com.jllado.weightcontrol.api.dto.MealDtos.MealResponse;
import com.jllado.weightcontrol.domain.CoachMealCreateReceipt;
import com.jllado.weightcontrol.domain.Meal;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.CoachMealCreateReceiptRepository;
import com.jllado.weightcontrol.repository.CoachMealDraftRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.service.GptActionNotificationService.CreatedResult;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CoachMealCreateService {
    private static final ObjectMapper FINGERPRINT_MAPPER = JsonMapper.builder()
        .addModule(new JavaTimeModule())
        .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
        .enable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
        .serializationInclusion(JsonInclude.Include.NON_NULL)
        .build();
    private final UserRepository users;
    private final CoachMealCreateReceiptRepository receipts;
    private final PersonalRecordMutationService mutations;
    private final CoachMealDraftRepository drafts;

    public CoachMealCreateService(UserRepository users, CoachMealCreateReceiptRepository receipts, PersonalRecordMutationService mutations, CoachMealDraftRepository drafts) {
        this.users = users;
        this.receipts = receipts;
        this.mutations = mutations;
        this.drafts = drafts;
    }

    public CreatedResult<MealResponse> create(User user, CoachMealRequest request) {
        if (!request.confirmed()) throw new BadRequestException("Meal write requires explicit confirmation");
        if (request.requestKey() == null) {
            return new CreatedResult<>(MealResponse.from(mutations.createConfirmedMeal(user, request)), true);
        }

        // Start with the same owner lock as app and Coach meal writes, before any repeatable-read snapshot.
        var owner = users.findByIdForUpdate(user.getId()).orElseThrow();
        if (drafts.existsByUserAndId(owner, request.requestKey().toString())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirm this prepared meal using its preview ID");
        }
        return createKeyed(owner, request, false);
    }

    CreatedResult<MealResponse> createKeyed(User owner, CoachMealRequest request, boolean previewConfirmation) {
        var key = request.requestKey().toString();
        var fingerprint = fingerprint(request);
        var existing = receipts.findByUserAndRequestKey(owner, key);
        if (existing.isPresent()) {
            var receipt = existing.get();
            if ((previewConfirmation && !receipt.isPreviewConfirmation()) || !fingerprint.equals(receipt.getRequestFingerprint())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Meal request key already used with different values");
            }
            return new CreatedResult<>(MealResponse.from(savedMeal(receipt)), false);
        }

        var meal = mutations.createConfirmedMeal(owner, request);
        receipts.save(new CoachMealCreateReceipt(owner, key, fingerprint, meal, previewConfirmation));
        return new CreatedResult<>(MealResponse.from(meal), true);
    }

    CreatedResult<MealResponse> replayPreview(User owner, UUID previewId) {
        var receipt = receipts.findByUserAndRequestKey(owner, previewId.toString()).filter(CoachMealCreateReceipt::isPreviewConfirmation)
            .orElseThrow(() -> new NotFoundException("Meal preview not found"));
        return new CreatedResult<>(MealResponse.from(savedMeal(receipt)), false);
    }

    public List<MealResponse> findByRequestKey(User user, LocalDate from, LocalDate to, UUID requestKey) {
        return receipts.findByUserAndRequestKey(user, requestKey.toString())
            .map(this::savedMeal)
            .filter(meal -> !meal.getMealDate().isBefore(from) && !meal.getMealDate().isAfter(to))
            .map(MealResponse::from).stream().toList();
    }

    private Meal savedMeal(CoachMealCreateReceipt receipt) {
        if (receipt.getMeal() == null) throw new ResponseStatusException(HttpStatus.GONE, "The meal saved with this request key was deleted");
        return receipt.getMeal();
    }

    private String fingerprint(CoachMealRequest request) {
        JsonNode values = FINGERPRINT_MAPPER.valueToTree(request);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(values.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
