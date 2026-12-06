package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.CoachDtos.RecoveryContext;
import com.jllado.weightcontrol.domain.Sleep;
import java.time.Duration;
import java.util.List;
import java.util.function.ToIntFunction;

/** Established four-criterion score; weekly classification requires seven complete dated nights. */
public final class SleepStatusCalculator {
    private SleepStatusCalculator() { }
    static List<Sleep> completeSleeps(List<Sleep> sleeps) {
        return sleeps.stream().filter(s -> s.getBedtimeStart() != null && s.getBedtimeEnd() != null && s.getTotalSleepDuration() != null).toList();
    }
    static Integer weeklyScore(List<Sleep> sleeps) {
        var complete = completeSleeps(sleeps);
        return complete.stream().map(Sleep::getSleepDate).distinct().count() < 7 ? null : score(complete);
    }

    static int score(List<Sleep> sleeps) {
        return score(sleeps, night -> 1);
    }

    static int score(List<Sleep> sleeps, ToIntFunction<Sleep> weight) {
        return durationAndEfficiencyScore(sleeps, weight) + regularityScore(sleeps, weight);
    }

    static int durationAndEfficiencyScore(List<Sleep> sleeps) {
        return durationAndEfficiencyScore(sleeps, night -> 1);
    }

    private static int durationAndEfficiencyScore(List<Sleep> sleeps, ToIntFunction<Sleep> weight) {
        double inBed = 0, asleep = 0, efficiency = 0;
        int totalWeight = 0;
        for (var night : sleeps) {
            int w = weight.applyAsInt(night);
            long bedSeconds = Duration.between(night.getBedtimeStart(), night.getBedtimeEnd()).getSeconds();
            inBed += w * bedSeconds;
            asleep += (double) w * night.getTotalSleepDuration();
            efficiency += w * (night.getTotalSleepDuration() * 100d / bedSeconds);
            totalWeight += w;
        }
        return (inBed / totalWeight >= RecoveryContext.MINIMUM_TIME_IN_BED_SECONDS ? 1 : 0)
            + (asleep / totalWeight >= RecoveryContext.MINIMUM_TOTAL_SLEEP_SECONDS ? 1 : 0)
            + (efficiency / totalWeight >= 85 ? 1 : 0);
    }

    static int regularityScore(List<Sleep> sleeps) {
        return regularityScore(sleeps, night -> 1);
    }

    private static int regularityScore(List<Sleep> sleeps, ToIntFunction<Sleep> weight) {
        double sin = 0, cos = 0;
        for (var night : sleeps) {
            double angle = midpointMinutes(night) * 2 * Math.PI / 1440;
            int w = weight.applyAsInt(night);
            sin += w * Math.sin(angle);
            cos += w * Math.cos(angle);
        }
        double midpoint = (Math.atan2(sin, cos) * 1440 / (2 * Math.PI) + 1440) % 1440;
        double squaredDeviations = 0;
        int totalWeight = 0;
        for (var night : sleeps) {
            double difference = ((midpointMinutes(night) - midpoint + 720) % 1440 + 1440) % 1440 - 720;
            int w = weight.applyAsInt(night);
            squaredDeviations += w * difference * difference;
            totalWeight += w;
        }
        return Math.sqrt(squaredDeviations / totalWeight) < 60 ? 1 : 0;
    }

    private static double midpointMinutes(Sleep night) {
        var start = night.getBedtimeStart().toLocalDateTime();
        var end = night.getBedtimeEnd().toLocalDateTime();
        // Both local endpoint clocks retain their recorded offset, including travel and DST.
        double localMinutes = Duration.between(start, end).toNanos() / 60_000_000_000d;
        return ((start.toLocalTime().toNanoOfDay() / 60_000_000_000d + localMinutes / 2) % 1440 + 1440) % 1440;
    }
}
