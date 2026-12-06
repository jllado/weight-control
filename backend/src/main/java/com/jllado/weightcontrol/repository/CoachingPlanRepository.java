package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.domain.CoachingPlan;
import com.jllado.weightcontrol.domain.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CoachingPlanRepository extends JpaRepository<CoachingPlan, Long> {
    Optional<CoachingPlan> findByUser(User user);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from CoachingPlan plan where plan.user = :user")
    Optional<CoachingPlan> findForMilestoneConfirmation(User user);
}
