package com.jllado.weightcontrol.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;

@Entity
@Table(name = "coach_meal_drafts")
@Getter
public class CoachMealDraft {
    @Id @Column(length = 36)
    private String id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;
    @Column(nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(nullable = false, updatable = false, columnDefinition = "longtext")
    private String payload;

    protected CoachMealDraft() { }

    public CoachMealDraft(String id, User user, Instant expiresAt, String payload) {
        this.id = id;
        this.user = user;
        this.expiresAt = expiresAt;
        this.payload = payload;
    }
}
