package com.jllado.weightcontrol.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;

/** Human-reviewed copy for application-generated text. Pass user-authored names and journal text through unchanged. */
public enum DeliveryLanguage {
    EN(Locale.ENGLISH), ES(Locale.forLanguageTag("es-ES"));

    private final Locale locale;

    DeliveryLanguage(Locale locale) { this.locale = locale; }

    public static DeliveryLanguage forLanguage(String language) { return "es".equals(language) ? ES : EN; }
    public Locale locale() { return locale; }
    public String code() { return locale.getLanguage(); }

    public String text(String english) {
        return this == ES ? SPANISH.getOrDefault(english, english) : english;
    }

    private static final Map<String, String> SPANISH = readSpanish();

    private static Map<String, String> readSpanish() {
        try (var input = new ClassPathResource("i18n/delivery-es.json").getInputStream()) {
            return new ObjectMapper().readValue(input, new TypeReference<>() {});
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the Spanish delivery catalog", e);
        }
    }
}
