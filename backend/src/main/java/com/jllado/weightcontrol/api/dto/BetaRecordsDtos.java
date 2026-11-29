package com.jllado.weightcontrol.api.dto;

import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.RoutineCadence;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class BetaRecordsDtos {
    private BetaRecordsDtos() {}

    public record RoutineChoice(String key, @NotBlank @Size(max = 100) String name,
                                @NotNull RoutineCadence frequency, @NotNull Boolean selected) {}
    public record RoutineSelection(@NotNull List<@NotNull @Valid RoutineChoice> routines, boolean completeOnboarding, LocalDate effectiveDate) {}
    public record CheckInRequest(@NotNull Boolean completed) {}
    public record WeightRequest(@NotNull @Positive @Digits(integer = 4, fraction = 2) BigDecimal weight,
                                @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal bodyFat,
                                @Positive @Digits(integer = 4, fraction = 2) BigDecimal muscleMass) {}
    public record JournalRequest(@NotBlank @Size(max = 4000) String text) {}

    public record RoutinePeriod(LocalDate startDate, LocalDate endDate, RoutineCadence frequency) {}
    public record RoutineChange(String key, LocalDate effectiveDate, RoutineCadence frequency, boolean selected) {}
    public record RoutineView(String key, String name, RoutineCadence frequency, boolean selected, boolean completed, List<RoutinePeriod> periods) {}
    public record CheckIn(String key, LocalDate date, RoutineCadence frequency) {}
    public record WeightReading(LocalDate date, BigDecimal weight, BigDecimal bodyFat, BigDecimal muscleMass) {}
    public record JournalEntry(LocalDate date, String text) {}
    public record WeightStats(WeightReading latest, WeightReading previous, BigDecimal changeFromPrevious,
                              BigDecimal changeFromFirst, BigDecimal average7Days, int count7Days) {}

    public record Dashboard(LocalDate date, LocalDate weekStart, List<RoutineView> routines, List<CheckIn> checkIns,
                            List<WeightReading> weightHistory, WeightStats weightStats, List<JournalEntry> reflections) {}
    public record Profile(long id, String email, String googleSub, String displayName, AccessRole accessRole,
                          String language, boolean onboardingComplete, Instant createdAt, Instant updatedAt) {}
    public record Export(Profile profile, List<RoutineChoice> routines, List<RoutineChange> routineChanges, List<CheckIn> checkIns,
                         List<WeightReading> weightHistory, List<JournalEntry> reflections) {}
}
