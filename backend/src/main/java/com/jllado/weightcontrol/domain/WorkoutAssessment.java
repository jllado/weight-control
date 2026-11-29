package com.jllado.weightcontrol.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import com.jllado.weightcontrol.domain.User;
import jakarta.persistence.ManyToOne;
import java.time.LocalDate;

@Entity
@Table(
    name = "workout_assessments",
    uniqueConstraints = @UniqueConstraint(name = "uq_workout_assessments_day", columnNames = {"user_id", "workout_date"})
)
@Getter
@Setter
public class WorkoutAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "workout_date", nullable = false)
    private LocalDate workoutDate;

    @Column(nullable = false)
    private boolean automatic;

    @Column(name = "weekly_alignment", nullable = false)
    private boolean weeklyAlignment;

    @Column(name = "alignment_version", nullable = false)
    private int alignmentVersion;

    @Column(name = "generated_goal", nullable = false)
    private boolean generatedGoal;

    @Column(name = "goal_alignment_score", nullable = false)
    private int goalAlignmentScore;

    @Column(name = "estimated_training_demand_score", nullable = false)
    private int estimatedTrainingDemandScore;

    @Column(nullable = false, columnDefinition = "text")
    private String rationale;

    @Column(nullable = false, columnDefinition = "text")
    private String strength;

    @Column(nullable = false, columnDefinition = "text")
    private String improvement;

    @Column(name = "next_workout_action", nullable = false, columnDefinition = "text")
    private String nextWorkoutAction;

    @Column(name = "goal_snapshot", nullable = false)
    private String goalSnapshot;

    @Column(name = "plan_updated_at")
    private Instant planUpdatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
