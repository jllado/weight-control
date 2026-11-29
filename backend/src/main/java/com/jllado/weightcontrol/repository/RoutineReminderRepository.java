package com.jllado.weightcontrol.repository;

import org.springframework.data.jpa.repository.Query;
import com.jllado.weightcontrol.domain.RoutineReminder;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoutineReminderRepository extends JpaRepository<RoutineReminder, Long> {
    @Query("""
        select r from RoutineReminder r where r.routine.user.accessRole = OWNER and r.reminderTime = :reminderTime
        """)
    List<RoutineReminder> findOwnerReminders(LocalTime reminderTime);
    @Query("""
        select r from RoutineReminder r where r.routine.user.accessRole = OWNER and r.reminderSnoozedUntil between :start and :end
        """)
    List<RoutineReminder> findSnoozedOwnerReminders(OffsetDateTime start, OffsetDateTime end);
}
