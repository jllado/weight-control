package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutMilestoneRequest;
import com.jllado.weightcontrol.api.dto.WorkoutDtos.WorkoutPlanProgress;
import com.jllado.weightcontrol.security.CurrentUserService;
import com.jllado.weightcontrol.service.WorkoutPlanProgressService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workout-plans")
@RequiredArgsConstructor
public class WorkoutPlanProgressController {
    private final WorkoutPlanProgressService progress;
    private final CurrentUserService currentUser;

    @GetMapping("/current/progress")
    public ResponseEntity<WorkoutPlanProgress> current() {
        return progress.current(currentUser.requireUser()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}/progress")
    public WorkoutPlanProgress get(@PathVariable Long id) {
        return progress.get(currentUser.requireUser(), id);
    }

    @PutMapping("/{id}/milestone")
    public WorkoutPlanProgress save(@PathVariable Long id, @Valid @RequestBody WorkoutMilestoneRequest request) {
        return progress.save(currentUser.requireUser(), id, request);
    }
}
