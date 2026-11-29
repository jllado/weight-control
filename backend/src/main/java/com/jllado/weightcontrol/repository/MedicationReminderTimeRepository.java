package com.jllado.weightcontrol.repository;

import org.springframework.data.jpa.repository.Query;
import com.jllado.weightcontrol.domain.MedicationReminderTime;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicationReminderTimeRepository extends JpaRepository<MedicationReminderTime, Long> {
    @Query("""
        select r from MedicationReminderTime r where r.medication.user.accessRole = OWNER and r.reminderTime = :reminderTime
        """)
    List<MedicationReminderTime> findOwnerReminders(LocalTime reminderTime);
}
