package com.jllado.weightcontrol.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.function.Function;

/** An inclusive 30-calendar-day dashboard trend window. */
record TrendWindow(LocalDate end) {
    int weight(LocalDate date) {
        long age = end.toEpochDay() - date.toEpochDay();
        if (age < 0 || age >= 30) return 0;
        if (age < 7) return 15;
        return age < 25 ? 10 : 5;
    }

    <T> BigDecimal average(Iterable<T> observations, Function<T, LocalDate> date, Function<T, BigDecimal> value) {
        BigDecimal sum = BigDecimal.ZERO;
        int totalWeight = 0;
        for (T observation : observations) {
            int weight = weight(date.apply(observation));
            if (weight == 0) continue;
            sum = sum.add(value.apply(observation).multiply(BigDecimal.valueOf(weight)));
            totalWeight += weight;
        }
        return totalWeight == 0 ? null : sum.divide(BigDecimal.valueOf(totalWeight), MathContext.DECIMAL128);
    }
}
