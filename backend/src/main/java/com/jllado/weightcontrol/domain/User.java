package com.jllado.weightcontrol.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "users")
@Getter
@Setter
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_role", length = 10)
    private AccessRole accessRole;

    @Column(name = "access_revoked", nullable = false)
    private boolean accessRevoked;

    @Column(name = "session_version", nullable = false)
    private long sessionVersion;

    @Column(name = "language", nullable = false, length = 2)
    private String language = "en";

    @Column(name = "onboarding_complete", nullable = false)
    private boolean onboardingComplete;

    @Column(name = "google_sub", unique = true, length = 255)
    private String googleSub;

    @Column(name = "display_name", length = 255)
    private String displayName;

    @Column(name = "dashboard_anchor_date")
    private LocalDate dashboardAnchorDate;

    @Column(name = "last_completed_dashboard_date")
    private LocalDate lastCompletedDashboardDate;

    @Column(name = "morning_check_in_reminder_time", nullable = false)
    private LocalTime morningCheckInReminderTime = LocalTime.of(7, 30);

    @Column(name = "midday_check_in_reminder_time", nullable = false)
    private LocalTime middayCheckInReminderTime = LocalTime.of(13, 30);

    @Column(name = "evening_check_in_reminder_time", nullable = false)
    private LocalTime eveningCheckInReminderTime = LocalTime.of(20, 30);

    @Column(name = "weight_reminder_time", nullable = false)
    private LocalTime weightReminderTime = LocalTime.of(5, 0);

    @Column(name = "blood_pressure_reminder_time", nullable = false)
    private LocalTime bloodPressureReminderTime = LocalTime.of(5, 15);

    @Enumerated(EnumType.STRING)
    @Column(name = "weight_reminder_day", nullable = false, length = 9)
    private DayOfWeek weightReminderDay = DayOfWeek.SATURDAY;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_pressure_reminder_day", nullable = false, length = 9)
    private DayOfWeek bloodPressureReminderDay = DayOfWeek.SATURDAY;

    @Enumerated(EnumType.STRING)
    @Column(name = "weekly_summary_delivery_day", nullable = false, length = 9)
    private DayOfWeek weeklySummaryDeliveryDay = DayOfWeek.MONDAY;

    @Column(name = "weekly_summary_delivery_time", nullable = false)
    private LocalTime weeklySummaryDeliveryTime = LocalTime.of(8, 0);

    @Column(name = "weekly_summary_reminder_enabled", nullable = false)
    private boolean weeklySummaryReminderEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "weekly_summary_reminder_day", nullable = false, length = 9)
    private DayOfWeek weeklySummaryReminderDay = DayOfWeek.MONDAY;

    @Column(name = "weekly_summary_reminder_time", nullable = false)
    private LocalTime weeklySummaryReminderTime = LocalTime.of(8, 0);

    @OneToMany(mappedBy = "user", fetch = FetchType.EAGER)
    @OrderBy("effectiveDate asc")
    @org.hibernate.annotations.Fetch(org.hibernate.annotations.FetchMode.SELECT)
    @org.hibernate.annotations.BatchSize(size = 50)
    private List<PlanningWeekChange> planningWeekChanges = new ArrayList<>();

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "height_cm")
    private Integer heightCm;

    @Column(name = "in_shape_body_fat_limit", nullable = false, precision = 5, scale = 2)
    private BigDecimal inShapeBodyFatLimit = new BigDecimal("17.00");

    @Column(name = "nutrient_vitamin_d_target_micrograms", precision = 10, scale = 2)
    private BigDecimal nutrientVitaminDTargetMicrograms;

    @Column(name = "nutrient_omega3_target_milligrams", precision = 10, scale = 2)
    private BigDecimal nutrientOmega3TargetMilligrams;

    @Column(name = "nutrient_magnesium_target_milligrams", precision = 10, scale = 2)
    private BigDecimal nutrientMagnesiumTargetMilligrams;

    @Column(name = "nutrient_epa_dha_target_milligrams", precision = 10, scale = 2)
    private BigDecimal nutrientEpaDhaTargetMilligrams;

    @Column(name = "nutrient_ala_target_milligrams", precision = 10, scale = 2)
    private BigDecimal nutrientAlaTargetMilligrams;

    @Column(name = "nutrient_fiber_target_grams", precision = 10, scale = 2)
    private BigDecimal nutrientFiberTargetGrams;

    @Column(name = "nutrient_salt_target_grams", precision = 10, scale = 2)
    private BigDecimal nutrientSaltTargetGrams;

    @Column(name = "macro_protein_target_grams", precision = 10, scale = 2)
    private BigDecimal macroProteinTargetGrams;

    @Column(name = "macro_fat_target_percentage", precision = 5, scale = 2)
    private BigDecimal macroFatTargetPercentage;

    @Enumerated(EnumType.STRING)
    @Column(name = "sex")
    private UserSex sex;

    @Enumerated(EnumType.STRING)
    @Column(name = "fitness_level")
    private UserFitnessLevel fitnessLevel;

    @Column(name = "takes_medication", nullable = false)
    private boolean takesMedication;

    @Column(name = "weekly_average_calorie_maximum", nullable = false)
    private int weeklyAverageCalorieMaximum;

    @Column(name = "typical_calories_saturday", nullable = false)
    private int typicalCaloriesSaturday;

    @Column(name = "typical_calories_sunday", nullable = false)
    private int typicalCaloriesSunday;

    @Column(name = "typical_calories_monday", nullable = false)
    private int typicalCaloriesMonday;

    @Column(name = "typical_calories_tuesday", nullable = false)
    private int typicalCaloriesTuesday;

    @Column(name = "typical_calories_wednesday", nullable = false)
    private int typicalCaloriesWednesday;

    @Column(name = "typical_calories_thursday", nullable = false)
    private int typicalCaloriesThursday;

    @Column(name = "typical_calories_friday", nullable = false)
    private int typicalCaloriesFriday;

    @Column(name = "calorie_shortcut_on_plan", nullable = false)
    private int calorieShortcutOnPlan;

    @Column(name = "calorie_shortcut_flexible", nullable = false)
    private int calorieShortcutFlexible;

    @Column(name = "calorie_shortcut_off_plan", nullable = false)
    private int calorieShortcutOffPlan;

    @Column(name = "calorie_shortcut_binge", nullable = false)
    private int calorieShortcutBinge;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
