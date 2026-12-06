package com.jllado.weightcontrol.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class WorkoutPlanMilestone {
    @Column(name = "milestone_goal") private String goal;
    @Column(name = "milestone_goal_start") private LocalDate goalStartDate;
    @Column(name = "milestone_plan_start") private LocalDate planStartDate;
    @Column(name = "milestone_planned_finish") private LocalDate plannedFinishDate;
    @Column(name = "milestone_target_weeks") private Integer targetWeeks;

    public boolean appliesTo(CoachingPlan coaching, WorkoutPlan workout) {
        return coaching != null && goal.equals(coaching.getGoal()) && goalStartDate.equals(coaching.getStartDate())
            && planStartDate.equals(workout.getStartDate());
    }
}
