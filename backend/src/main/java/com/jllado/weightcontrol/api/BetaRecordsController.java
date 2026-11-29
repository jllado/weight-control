package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.api.dto.BetaRecordsDtos.*;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.security.SessionCookieService;
import com.jllado.weightcontrol.service.BetaRecordsService;
import com.jllado.weightcontrol.util.DateTimes;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/beta")
public class BetaRecordsController {
    private final BetaRecordsService records;
    private final SessionCookieService cookies;

    public BetaRecordsController(BetaRecordsService records, SessionCookieService cookies) {
        this.records = records;
        this.cookies = cookies;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(required = false) LocalDate date) {
        return records.dashboard(user, date == null ? LocalDate.now(DateTimes.USER_ZONE) : date);
    }

    @PutMapping("/routines")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRoutines(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody RoutineSelection request) {
        records.saveRoutines(user, request);
    }

    @PutMapping("/routines/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRoutine(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String key, @RequestParam(required = false) LocalDate effectiveDate, @Valid @RequestBody RoutineChoice request) {
        records.saveRoutine(user, key, effectiveDate, request);
    }

    @PutMapping("/routines/{key}/check-ins/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void checkIn(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String key, @PathVariable LocalDate date,
                        @Valid @RequestBody CheckInRequest request) {
        records.checkIn(user, key, date, request.completed());
    }

    @PutMapping("/weight/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveWeight(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable LocalDate date, @Valid @RequestBody WeightRequest request) {
        records.saveWeight(user, date, request);
    }

    @DeleteMapping("/weight/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWeight(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable LocalDate date) {
        records.deleteWeight(user, date);
    }

    @PutMapping("/reflections/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveReflection(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable LocalDate date, @Valid @RequestBody JournalRequest request) {
        records.saveReflection(user, date, request);
    }

    @DeleteMapping("/reflections/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReflection(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable LocalDate date) {
        records.deleteReflection(user, date);
    }

    @GetMapping("/export")
    public Export export(@AuthenticationPrincipal AuthenticatedUser user) {
        return records.export(user);
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@AuthenticationPrincipal AuthenticatedUser user, HttpServletRequest browser, HttpServletResponse response) {
        records.close(user);
        cookies.endLogin(response, browser.getCookies());
    }
}
