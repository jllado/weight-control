package com.jllado.weightcontrol.domain;

public enum CoachWarningType {
    RECOVERY_STRAIN, SLEEP_DISRUPTION, MOOD_DECLINE, ROUTINE_DISRUPTION,
    NUTRITION_IMBALANCE, TRAINING_STRAIN, PAIN_INCREASE, HEALTH_CHANGE, BLOOD_PRESSURE_TREND, WEIGHT_TREND;

    public boolean reflectionManaged() {
        return this == BLOOD_PRESSURE_TREND || this == WEIGHT_TREND;
    }
}
