package com.jllado.weightcontrol.service;

import java.time.LocalDate;
import java.util.Set;

public record ActionProgress(int streak, int bestStreak, int percentage, LocalDate completedDate, boolean checked, String status) {
    public static ActionProgress calculate(LocalDate start, int target, Set<LocalDate> checks, LocalDate stopped,
        LocalDate selected, LocalDate today, LocalDate dashboardAnchor, LocalDate lastCompletedDashboardDate) {
        boolean stoppedBySelectedDate = stopped != null && !stopped.isAfter(selected);
        LocalDate end = stoppedBySelectedDate ? stopped : selected;
        int run = 0;
        int best = 0;
        LocalDate previous = null;
        LocalDate completion = null;
        for (LocalDate date : checks.stream().filter(date -> !date.isBefore(start) && !date.isAfter(end)).sorted().toList()) {
            run = previous != null && previous.plusDays(1).equals(date) ? run + 1 : 1;
            best = Math.max(best, run);
            if (run >= target && completion == null) completion = date;
            previous = date;
        }
        boolean checked = checks.contains(selected);
        boolean pending = stoppedBySelectedDate ? end.equals(today)
            : (selected.equals(today) || selected.equals(dashboardAnchor))
                && (lastCompletedDashboardDate == null || selected.isAfter(lastCompletedDashboardDate));
        LocalDate streakEnd = pending && !checks.contains(end) ? end.minusDays(1) : end;
        int streak = streakEnd.equals(previous) ? run : 0;
        String status = stoppedBySelectedDate ? "STOPPED"
            : start.isAfter(selected) ? "SCHEDULED"
            : completion != null ? "COMPLETED" : "ACTIVE";
        if (completion != null && !status.equals("STOPPED")) streak = target;
        int percentage = streak >= target ? 100 : Math.min(99, (int) Math.round(100.0 * streak / target));
        return new ActionProgress(streak, best, percentage, completion, checked, status);
    }
}
