package com.jllado.weightcontrol.domain;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Table(name = "coach_meal_create_receipts")
@Getter
public class CoachMealCreateReceipt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false, length = 36)
    private String requestKey;
    @Column(nullable = false, length = 64)
    private String requestFingerprint;
    @Column(nullable = false)
    private boolean previewConfirmation;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meal_id")
    private Meal meal;

    protected CoachMealCreateReceipt() { }

    public CoachMealCreateReceipt(User user, String requestKey, String requestFingerprint, Meal meal, boolean previewConfirmation) {
        this.user = user;
        this.requestKey = requestKey;
        this.requestFingerprint = requestFingerprint;
        this.meal = meal;
        this.previewConfirmation = previewConfirmation;
    }
}
