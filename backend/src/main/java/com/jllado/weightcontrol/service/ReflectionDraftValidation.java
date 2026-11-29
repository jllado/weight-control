package com.jllado.weightcontrol.service;

import jakarta.validation.Validator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class ReflectionDraftValidation {
    private static final Pattern WORD = Pattern.compile("\\S+", Pattern.UNICODE_CHARACTER_CLASS);

    private ReflectionDraftValidation() {}

    static void validate(Validator validator, Object request, Class<?>... groups) {
        var violations = validator.validate(request, groups);
        if (!violations.isEmpty()) throw new BadRequestException(violations.stream()
            .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
            .sorted().collect(Collectors.joining("; ")));
    }

    static void words(String field, String value, int maximum) {
        if (WORD.matcher(value).results().count() > maximum)
            throw new BadRequestException(field + " must fit " + maximum + " words in the Coach draft");
    }
}
