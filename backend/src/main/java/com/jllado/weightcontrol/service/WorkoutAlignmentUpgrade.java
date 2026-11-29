package com.jllado.weightcontrol.service;

import com.jllado.weightcontrol.config.NormalStartup;
import com.jllado.weightcontrol.repository.WorkoutAssessmentRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@NormalStartup
record WorkoutAlignmentUpgrade(WorkoutAssessmentRepository repository, WorkoutAssessmentService assessments) implements ApplicationRunner {
    @Override
    public void run(ApplicationArguments arguments) {
        repository.findOwnersNeedingAlignment(WorkoutAssessmentService.ALIGNMENT_VERSION).forEach(assessments::upgradeWeeklyAlignment);
    }
}
