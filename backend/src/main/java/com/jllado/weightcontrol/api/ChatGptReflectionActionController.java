package com.jllado.weightcontrol.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.databind.deser.std.StdDelegatingDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.util.StdConverter;
import com.jllado.weightcontrol.api.dto.ReflectionTarget;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionDraftResult;
import com.jllado.weightcontrol.domain.WarningMetric;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionOverviewResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionResponse;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.SaveReflectionRequest;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionValidationError;
import com.jllado.weightcontrol.api.dto.ReflectionDtos.ReflectionValidationResponse;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.ConfirmedWeeklySave;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.SaveWeeklyReflectionRequest;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionContextResponse;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionOverviewResponse;
import com.jllado.weightcontrol.api.dto.WeeklyReflectionDtos.WeeklyReflectionResponse;
import com.jllado.weightcontrol.security.CurrentUserService;
import com.jllado.weightcontrol.service.BadRequestException;
import com.jllado.weightcontrol.service.GptActionNotificationService;
import com.jllado.weightcontrol.service.DashboardReflectionService;
import com.jllado.weightcontrol.service.WeeklyReflectionService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/api/chatgpt-actions/reflections")
public class ChatGptReflectionActionController {

    // An absent coverage count must not become zero through primitive DTO deserialization.
    private interface DraftMetric {
        @JsonProperty(required = true) int coveredDays();
    }

    private final ObjectMapper draftMapper;
    private final DashboardReflectionService reflectionService;
    private final CurrentUserService currentUserService;
    private final GptActionNotificationService actionNotifications;
    private final WeeklyReflectionService weeklyReflectionService;

    public ChatGptReflectionActionController(
        DashboardReflectionService reflectionService,
        CurrentUserService currentUserService,
        GptActionNotificationService actionNotifications,
        WeeklyReflectionService weeklyReflectionService,
        ObjectMapper mapper
    ) {
        var dates = new SimpleModule().addDeserializer(LocalDate.class,
            new StdDelegatingDeserializer<>(new StdConverter<String, LocalDate>() {
                @Override public LocalDate convert(String input) { return LocalDate.parse(input); }
            }));
        this.draftMapper = mapper.copy().registerModule(dates).addMixIn(WarningMetric.class, DraftMetric.class)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,
                DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS, DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS,
                DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        for (var type : List.of(LogicalType.Integer, LogicalType.Float, LogicalType.Boolean))
            draftMapper.coercionConfigFor(type).setCoercion(CoercionInputShape.String, CoercionAction.Fail);
        var text = draftMapper.coercionConfigFor(LogicalType.Textual);
        for (var shape : List.of(CoercionInputShape.Integer, CoercionInputShape.Float, CoercionInputShape.Boolean))
            text.setCoercion(shape, CoercionAction.Fail);
        this.reflectionService = reflectionService;
        this.currentUserService = currentUserService;
        this.actionNotifications = actionNotifications;
        this.weeklyReflectionService = weeklyReflectionService;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ReflectionValidationResponse invalidReflection(MethodArgumentNotValidException exception) {
        var errors = exception.getBindingResult().getFieldErrors().stream()
            .map(error -> new ReflectionValidationError(error.getField(), error.getDefaultMessage()))
            .sorted(Comparator.comparing(ReflectionValidationError::field).thenComparing(ReflectionValidationError::message))
            .toList();
        return new ReflectionValidationResponse(errors.stream()
            .map(error -> error.field() + " " + error.message())
            .collect(Collectors.joining("; ")), errors);
    }

    @ExceptionHandler(BadRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ReflectionValidationResponse invalidReflection(BadRequestException exception) {
        return new ReflectionValidationResponse(exception.getMessage(), List.of());
    }

    @GetMapping(value = "/overview", params = "!target")
    public ReflectionOverviewResponse getOverview() {
        return reflectionService.getOverview(currentUserService.requireUser());
    }

    @GetMapping(value = "/overview", params = "target=DAILY")
    public ReflectionOverviewResponse getDailyOverview() {
        return reflectionService.getOverview(currentUserService.requireUser());
    }

    @GetMapping(value = "/overview", params = "target=WEEKLY")
    public WeeklyReflectionOverviewResponse getWeeklyOverview() {
        return weeklyReflectionService.getOverview(currentUserService.requireUser());
    }

    @GetMapping(value = "/{date}/context", params = "!target")
    public JsonNode getContext(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return reflectionService.getContext(currentUserService.requireUser(), date);
    }

    @GetMapping(value = "/{date}/context", params = "target=DAILY")
    public JsonNode getDailyContext(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return reflectionService.getContext(currentUserService.requireUser(), date);
    }

    @GetMapping(value = "/{date}/context", params = "target=WEEKLY")
    public WeeklyReflectionContextResponse getWeeklyContext(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return weeklyReflectionService.getContext(currentUserService.requireUser(), date);
    }

    @PostMapping("/{date}/context")
    public Object reviewContext(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestParam(defaultValue = "DAILY") ReflectionTarget target,
        @RequestBody(required = false) String request
    ) {
        JsonNode body;
        try {
            body = request == null ? draftMapper.createObjectNode() : draftMapper.readTree(request);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Invalid reflection context request");
        }
        if (body.isObject() && body.isEmpty()) {
            ObjectNode evidence = draftMapper.valueToTree(target == ReflectionTarget.WEEKLY ? getWeeklyContext(date) : getDailyContext(date));
            ObjectNode response = draftMapper.createObjectNode();
            response.putObject("draftValidation")
                .put("status", "REQUIRED_BEFORE_PROPOSAL")
                .put("instruction", "Before showing a new or replacement proposal, call getReflectionContext again for this date and target with the complete draft. Proceed only when it returns valid=true. This is a read-only check.");
            return response.setAll(evidence);
        }
        if (!body.isObject() || body.size() != 1 || !body.path("draft").isObject())
            throw new BadRequestException("Provide one draft object or omit the body to read reflection context");
        var draft = body.get("draft");
        if (draft.path("confirmed").isNull()) throw new BadRequestException("Omit confirmed when validating a draft before consent");
        var user = currentUserService.requireUser();
        if (target == ReflectionTarget.WEEKLY) {
            weeklyReflectionService.validateDraft(user, date, readDraft(draft, SaveWeeklyReflectionRequest.class));
        } else {
            for (String field : List.of("planProgressScore", "planProgressRationale")) {
                if (draft.path(field).isNull()) throw new BadRequestException("Omit " + field + " when no plan applies");
            }
            reflectionService.validateDraft(user, date, readDraft(draft, SaveReflectionRequest.class));
        }
        return new ReflectionDraftResult(true);
    }

    private <T> T readDraft(JsonNode draft, Class<T> type) {
        try {
            return draftMapper.treeToValue(draft, type);
        } catch (JsonMappingException ex) {
            var field = ex.getPath().stream().map(part -> part.getFieldName() != null
                ? part.getFieldName() : "[" + part.getIndex() + "]").collect(Collectors.joining("."));
            throw new BadRequestException("Invalid reflection draft field: " + field);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Invalid reflection draft");
        }
    }

    @PostMapping(value = "/{date}", params = "!target")
    public ReflectionResponse saveReflection(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @Valid @RequestBody SaveReflectionRequest request
    ) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Reflection saved", "/reflections",
            () -> ReflectionResponse.from(reflectionService.save(user, date, request))
        );
    }

    @PostMapping(value = "/{date}", params = "target=DAILY")
    public ReflectionResponse saveDailyReflection(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @Valid @RequestBody SaveReflectionRequest request
    ) {
        return saveReflection(date, request);
    }

    @PostMapping(value = "/{date}", params = "target=WEEKLY")
    public WeeklyReflectionResponse saveWeeklyReflection(
        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @Validated(ConfirmedWeeklySave.class) @RequestBody SaveWeeklyReflectionRequest request
    ) {
        var user = currentUserService.requireUser();
        return actionNotifications.execute(user, "Weekly reflection saved", "/weekly-summaries?date=" + date,
            () -> weeklyReflectionService.save(user, date, request)
        );
    }
}
