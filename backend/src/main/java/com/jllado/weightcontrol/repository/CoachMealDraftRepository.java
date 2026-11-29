package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.domain.CoachMealDraft;
import com.jllado.weightcontrol.domain.User;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CoachMealDraftRepository extends JpaRepository<CoachMealDraft, String> {
    boolean existsByUserAndId(User user, String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CoachMealDraft> findByUserAndId(User user, String id);

    @Modifying
    @Query("delete from CoachMealDraft d where d.user = :user and d.id = :id")
    int discard(User user, String id);

    @Modifying
    @Query("delete from CoachMealDraft d where d.expiresAt <= :now")
    void purgeExpired(Instant now);
}
