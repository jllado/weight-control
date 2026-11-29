package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.service.WorkoutTargetCompletion.ExerciseEvidence;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

final class WorkoutAlignmentExplanation {
    private WorkoutAlignmentExplanation() {}

    static String describe(String headline, List<ExerciseEvidence> exercises) {
        var text = new StringBuilder();
        append(text, headline);
        var credited = exercises.stream().filter(exercise -> !exercise.omitted())
            .sorted(Comparator.comparing(ExerciseEvidence::intensityUnconfirmed).reversed()
                .thenComparing(ExerciseEvidence::partial, Comparator.reverseOrder()))
            .limit(2).toList();
        var missingIntensity = new LinkedHashSet<String>();
        boolean belowTarget = false;
        for (var exercise : credited) {
            if (append(text, quantity(exercise))) {
                missingIntensity.addAll(exercise.missingIntensity());
                belowTarget |= exercise.partial() && exercise.achieved() == exercise.prescribed();
            }
        }
        if (!missingIntensity.isEmpty()) {
            var labels = List.copyOf(missingIntensity);
            String subject = labels.size() <= 2 ? String.join(" and ", labels) : "Intensity";
            append(text, Character.toUpperCase(subject.charAt(0)) + subject.substring(1) + " unverified.");
        } else if (belowTarget) {
            append(text, "Intensity below target.");
        }
        var missed = exercises.stream().filter(ExerciseEvidence::omitted).map(ExerciseEvidence::name).distinct().toList();
        if (!missed.isEmpty()) {
            String first = "Missed " + missed.getFirst();
            if (missed.size() == 1 || !append(text, first + " and " + (missed.size() - 1) + " more.")) {
                append(text, first + ".");
            }
        }
        return text.isEmpty() ? null : text.toString();
    }

    private static String quantity(ExerciseEvidence exercise) {
        double achieved = exercise.achieved();
        double prescribed = exercise.prescribed();
        String unit = exercise.unit();
        if (unit.equals("seconds") && achieved % 60 == 0 && prescribed % 60 == 0) {
            achieved /= 60;
            prescribed /= 60;
            unit = "min";
        }
        return "%s %s/%s %s.".formatted(exercise.name(), number(achieved), number(prescribed), unit);
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static boolean append(StringBuilder text, String sentence) {
        if (sentence.isBlank()) return false;
        String result = text.isEmpty() ? sentence : text + " " + sentence;
        if (result.length() > 160 || result.split("\\s+").length > 25) return false;
        if (!text.isEmpty()) text.append(' ');
        text.append(sentence);
        return true;
    }
}
