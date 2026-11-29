package com.jllado.weightcontrol.domain;

import jakarta.persistence.*;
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
@Table(name = "workouts")
@Getter
@Setter
public class Workout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "workout_date", nullable = false)
    private LocalDate workoutDate;

    @Column(nullable = false, unique = true, updatable = false, length = 36)
    private String sessionReference = java.util.UUID.randomUUID().toString();

    @Column(name = "recording_key", length = 36)
    private String recordingKey;

    @Column(name = "revision", nullable = false)
    private long revision;

    @Column(name = "coach_request_fingerprint", length = 64)
    private String coachRequestFingerprint;

    @Column(name = "app_request_fingerprint", length = 64, updatable = false)
    private String appRequestFingerprint;

    private LocalTime startTime;

    private Instant endTime;

    private Integer durationMinutes;

    private Integer warmUpMinutes;

    private Integer trainingMinutes;

    private Integer stretchingMinutes;
    private Integer cardioMinutes;

    @Column(length = 500)
    private String note;

    @Column(name = "planned_session_name", length = 100)
    private String plannedSessionName;

    @Convert(converter = WorkoutPlanTargetSnapshotConverter.class)
    @Column(name = "planned_targets_json", columnDefinition = "longtext")
    private List<WorkoutPlanTargetSnapshot> plannedTargets;

    @Column(name = "sauna_session", nullable = false)
    private boolean saunaSession;

    @Convert(converter = SaunaRoundsJsonConverter.class)
    @Column(name = "sauna_rounds_json", columnDefinition = "longtext")
    private List<Integer> saunaRoundsMinutes;

    @Convert(converter = SaunaRoundsJsonConverter.class)
    @Column(name = "planned_sauna_rounds_json", columnDefinition = "longtext")
    private List<Integer> plannedSaunaRoundsMinutes;

    @OneToMany(mappedBy = "workout", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position asc")
    private List<WorkoutLine> lines = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
