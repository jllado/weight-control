package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.domain.UrgePause;
import com.jllado.weightcontrol.domain.DecisionOutcome;
import com.jllado.weightcontrol.domain.User;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UrgePauseRepository extends JpaRepository<UrgePause, Long> {
    Optional<UrgePause> findFirstByUserAndStatusInOrderByStartedAtDesc(User user, List<UrgePause.Status> statuses);
    Optional<UrgePause> findByIdAndUser(Long id, User user);
    Optional<UrgePause> findByUserAndDecisionOutcome(User user, DecisionOutcome decisionOutcome);
    @Query("""
        select p from UrgePause p where p.user.accessRole = OWNER and p.status = :status
        and p.notifiedAt is null and p.endsAt <= :now
        """)
    List<UrgePause> findDueOwnerPauses(UrgePause.Status status, OffsetDateTime now);
    long countByUser(User user);
    Optional<UrgePause> findFirstByUserOrderByStartedAtAsc(User user);
    Optional<UrgePause> findFirstByUserOrderByStartedAtDesc(User user);
    @Query("select p from UrgePause p where p.user = :user and p.startedAt < :until and (p.status = :pausedStatus or coalesce(p.closedAt, p.endsAt) >= :from) order by p.startedAt, p.id")
    List<UrgePause> findOverlapping(User user, OffsetDateTime from, OffsetDateTime until, UrgePause.Status pausedStatus);
}
