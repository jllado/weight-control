package com.jllado.weightcontrol.repository;

import com.jllado.weightcontrol.domain.CoachMealCreateReceipt;
import com.jllado.weightcontrol.domain.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoachMealCreateReceiptRepository extends JpaRepository<CoachMealCreateReceipt, Long> {
    Optional<CoachMealCreateReceipt> findByUserAndRequestKey(User user, String requestKey);
}
