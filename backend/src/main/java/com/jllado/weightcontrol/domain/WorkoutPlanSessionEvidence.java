package com.jllado.weightcontrol.domain;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.util.DigestUtils;

/** Public recording identity and internal equivalence for scoring dated plan targets. */
public final class WorkoutPlanSessionEvidence {
    private WorkoutPlanSessionEvidence() {}

    public static String key(String name, List<WorkoutPlanTargetSnapshot> targets, List<Integer> saunaRounds) {
        return key(name, targets, saunaRounds, target -> targetSignature(target, false));
    }

    /** Recording snapshots retain their original set order, even when the public snapshot key does not. */
    public static String orderedKey(String name, List<WorkoutPlanTargetSnapshot> targets, List<Integer> saunaRounds) {
        return key(name, targets, saunaRounds, target -> targetSignature(target, true));
    }

    /** Two dated commitments are interchangeable only if the same catalog exercises and ordered sets are prescribed. */
    public static String prescriptionKey(String name, List<WorkoutPlanTargetSnapshot> targets, List<Integer> saunaRounds) {
        return key(name, targets, saunaRounds, target -> field(target.exerciseId()) + targetSignature(target, true));
    }

    private static String key(String name, List<WorkoutPlanTargetSnapshot> targets, List<Integer> saunaRounds,
                              Function<WorkoutPlanTargetSnapshot, String> signature) {
        var lines = targets.stream().map(target -> {
            var group = target.supersetGroupId() == null ? "" : targets.stream()
                .filter(other -> Objects.equals(target.supersetGroupId(), other.supersetGroupId()))
                .map(signature).sorted().map(WorkoutPlanSessionEvidence::field).collect(Collectors.joining());
            return field(signature.apply(target)) + field(group);
        }).sorted().map(WorkoutPlanSessionEvidence::field).collect(Collectors.joining());
        return DigestUtils.md5DigestAsHex((field(name) + field(lines) + field(saunaRounds.toString())).getBytes(StandardCharsets.UTF_8));
    }

    public static WorkoutPlanTargetSnapshot snapshot(WorkoutPlanDay.Target target) {
        return new WorkoutPlanTargetSnapshot(target.exerciseName(), target.exerciseDescription(), target.trackingMode(),
            target.exerciseType(), target.cardioMetric(), target.stretchingUnit(), target.segments(), target.supersetGroupId(), target.exerciseId());
    }

    private static String targetSignature(WorkoutPlanTargetSnapshot target, boolean ordered) {
        var segments = target.segments().stream().map(segment ->
            field(segment.repetitions()) + field(segment.durationSeconds()) + field(segment.weight()) + field(segment.speedKph())
                + field(segment.cadenceRpm()) + field(segment.distanceKm()) + field(segment.inclinePercent())
                + field(segment.resistanceLevel()) + field(segment.breaths()));
        return field(target.exerciseName()) + field(target.trackingMode()) + field(target.exerciseType())
            + field(target.cardioMetric()) + field(target.stretchingUnit() == null ? StretchingUnit.SECONDS : target.stretchingUnit())
            + field((ordered ? segments : segments.sorted()).map(WorkoutPlanSessionEvidence::field).collect(Collectors.joining()));
    }

    private static String field(Object value) {
        if (value == null) return "-1:";
        String text = value instanceof BigDecimal number ? number.stripTrailingZeros().toPlainString() : value.toString();
        return text.length() + ":" + text;
    }
}
