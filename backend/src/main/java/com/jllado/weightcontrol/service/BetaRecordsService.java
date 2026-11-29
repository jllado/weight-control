package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.api.dto.BetaRecordsDtos.*;
import com.jllado.weightcontrol.domain.AccessRole;
import com.jllado.weightcontrol.domain.RoutineCadence;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.repository.BetaRecordsRepository;
import com.jllado.weightcontrol.repository.UserRepository;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.util.RoutinePeriods;
import com.jllado.weightcontrol.util.DateTimes;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BetaRecordsService {
    private static final List<RoutineChoice> EXAMPLES = List.of(
        new RoutineChoice("walk", "Go for a walk", RoutineCadence.DAILY, false),
        new RoutineChoice("stretch", "Do some stretches", RoutineCadence.DAILY, false),
        new RoutineChoice("read", "Read before bed", RoutineCadence.DAILY, false));
    private static final Pattern CUSTOM_KEY = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final LocalDate LAST_DATABASE_DATE = LocalDate.of(9999, 12, 31);
    private final BetaRecordsRepository records;
    private final UserRepository users;

    public BetaRecordsService(BetaRecordsRepository records, UserRepository users) {
        this.records = records;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(AuthenticatedUser principal, LocalDate date) {
        User user = tester(principal, false);
        long id = user.getId();
        LocalDate weekStart = RoutinePeriods.start(user, RoutineCadence.WEEKLY, date);
        var checkIns = records.checkIns(id, date);
        Set<String> daily = checkedSince(checkIns, date, RoutineCadence.DAILY);
        Set<String> weekly = checkedSince(checkIns, weekStart, RoutineCadence.WEEKLY);
        var periods = periods(records.changes(id, date));
        var choices = new LinkedHashMap<String, RoutineChoice>();
        EXAMPLES.forEach(choice -> choices.put(choice.key(), choice));
        records.routines(id, date).forEach(choice -> choices.put(choice.key(), choice));
        var routines = choices.values().stream().map(choice -> new RoutineView(choice.key(), choice.name(), choice.frequency(),
            choice.selected(), (choice.frequency() == RoutineCadence.WEEKLY ? weekly : daily).contains(choice.key()), periods.getOrDefault(choice.key(), List.of()))).toList();
        var weights = records.weights(id, date);
        return new Dashboard(date, weekStart, routines, checkIns, weights, stats(weights, date), records.reflections(id, date));
    }

    private static Set<String> checkedSince(List<CheckIn> checkIns, LocalDate start, RoutineCadence cadence) {
        return checkIns.stream().filter(checkIn -> checkIn.frequency() == cadence && !checkIn.date().isBefore(start)).map(CheckIn::key).collect(Collectors.toSet());
    }

    private static Map<String, List<RoutinePeriod>> periods(List<RoutineChange> changes) {
        Map<String, List<RoutinePeriod>> result = new HashMap<>();
        for (RoutineChange change : changes) {
            var intervals = result.computeIfAbsent(change.key(), key -> new ArrayList<>());
            if (!intervals.isEmpty() && intervals.getLast().endDate() == null) {
                var open = intervals.getLast();
                if (change.selected() && change.frequency() == open.frequency()) continue;
                intervals.set(intervals.size() - 1, new RoutinePeriod(open.startDate(), change.effectiveDate().minusDays(1), open.frequency()));
            }
            if (change.selected()) intervals.add(new RoutinePeriod(change.effectiveDate(), null, change.frequency()));
        }
        return result;
    }

    private static WeightStats stats(List<WeightReading> weights, LocalDate date) {
        if (weights.isEmpty()) return new WeightStats(null, null, null, null, null, 0);
        WeightReading latest = weights.getLast();
        WeightReading previous = weights.size() > 1 ? weights.get(weights.size() - 2) : null;
        LocalDate firstDate = date.minusDays(6);
        List<BigDecimal> window = weights.stream().filter(reading -> !reading.date().isBefore(firstDate)).map(WeightReading::weight).toList();
        BigDecimal average = window.size() < 2 ? null : window.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(window.size()), 2, RoundingMode.HALF_UP);
        return new WeightStats(latest, previous, previous == null ? null : latest.weight().subtract(previous.weight()),
            previous == null ? null : latest.weight().subtract(weights.getFirst().weight()), average, window.size());
    }

    public void saveRoutines(AuthenticatedUser principal, RoutineSelection selection) {
        User user = tester(principal, true);
        LocalDate date = selectionDate(selection.effectiveDate());
        for (RoutineChoice choice : selection.routines()) saveChoice(user.getId(), choice.key(), date, choice);
        if (selection.completeOnboarding()) user.setOnboardingComplete(true);
    }

    public void saveRoutine(AuthenticatedUser principal, String key, LocalDate effectiveDate, RoutineChoice choice) {
        saveChoice(tester(principal, true).getId(), key, selectionDate(effectiveDate), choice);
    }

    private static LocalDate selectionDate(LocalDate date) {
        LocalDate today = LocalDate.now(DateTimes.USER_ZONE);
        if (date != null && date.isAfter(today)) throw new BadRequestException("Routine selection cannot start in the future");
        return date == null ? today : date;
    }

    private void saveChoice(long id, String key, LocalDate date, RoutineChoice choice) {
        if (key == null || (!CUSTOM_KEY.matcher(key).matches() && EXAMPLES.stream().noneMatch(example -> example.key().equals(key)))) {
            throw new BadRequestException("Invalid routine key");
        }
        records.saveRoutine(id, key, date, choice);
    }

    public void checkIn(AuthenticatedUser principal, String key, LocalDate date, boolean completed) {
        User user = tester(principal, true);
        long id = user.getId();
        RoutineChoice choice = records.routine(id, key, date).filter(RoutineChoice::selected)
            .orElseThrow(() -> new NotFoundException("Selected routine not found"));
        LocalDate start = RoutinePeriods.start(user, choice.frequency(), date);
        if (!completed) {
            records.removeCheckIns(id, key, choice.frequency(), start, date);
            return;
        }
        var existing = records.firstCheckIn(id, key, choice.frequency(), start, RoutinePeriods.end(user, choice.frequency(), date));
        if (existing.isPresent()) {
            if (!existing.get().isAfter(date)) return;
            records.removeCheckIns(id, key, choice.frequency(), existing.get(), existing.get());
        }
        records.addCheckIn(id, key, choice.frequency(), date);
    }

    public void saveWeight(AuthenticatedUser principal, LocalDate date, WeightRequest weight) {
        records.saveWeight(tester(principal, true).getId(), date, weight);
    }

    public void deleteWeight(AuthenticatedUser principal, LocalDate date) {
        records.removeWeight(tester(principal, true).getId(), date);
    }

    public void saveReflection(AuthenticatedUser principal, LocalDate date, JournalRequest request) {
        records.saveReflection(tester(principal, true).getId(), date, request.text());
    }

    public void deleteReflection(AuthenticatedUser principal, LocalDate date) {
        records.removeReflection(tester(principal, true).getId(), date);
    }

    @Transactional(readOnly = true)
    public Export export(AuthenticatedUser principal) {
        User user = tester(principal, false);
        long id = user.getId();
        Profile profile = new Profile(id, user.getEmail(), user.getGoogleSub(), user.getDisplayName(), user.getAccessRole(),
            user.getLanguage(), user.isOnboardingComplete(), user.getCreatedAt(), user.getUpdatedAt());
        return new Export(profile, records.routines(id, LAST_DATABASE_DATE), records.changes(id, LAST_DATABASE_DATE), records.checkIns(id, LAST_DATABASE_DATE),
            records.weights(id, LAST_DATABASE_DATE), records.reflections(id, LAST_DATABASE_DATE));
    }

    public void close(AuthenticatedUser principal) {
        users.delete(tester(principal, true));
    }

    private User tester(AuthenticatedUser principal, boolean forUpdate) {
        long id = principal.getUserId();
        return (forUpdate ? users.findByIdForUpdate(id) : users.findById(id))
            .filter(user -> user.getAccessRole() == AccessRole.TESTER && !user.isAccessRevoked() && user.getSessionVersion() == principal.getSessionVersion())
            .orElseThrow(() -> new AccessDeniedException("Tester access required"));
    }
}
