package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.service.BadRequestException;
import com.jllado.weightcontrol.service.NotFoundException;
import com.jllado.weightcontrol.util.DeliveryLanguage;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Browser requests send the language selected in the account. The Coach contract retains its own response format. */
@RestControllerAdvice
public class BrowserValidationAdvice {
    @ExceptionHandler({BadRequestException.class, NotFoundException.class, MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> validation(Exception exception, Locale locale, HttpServletRequest request) throws Exception {
        if (!"es".equals(locale.getLanguage()) || request.getRequestURI().startsWith("/api/chatgpt-")) throw exception;
        var copy = DeliveryLanguage.ES;
        var status = exception instanceof NotFoundException ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        String message;
        if (exception instanceof MethodArgumentNotValidException invalid) {
            List<String> reasons = invalid.getBindingResult().getFieldErrors().stream()
                .map(error -> copy.text(error.getField()) + ": " + error.getDefaultMessage()).distinct().toList();
            message = reasons.isEmpty() ? copy.text("The request is not valid. Review the entered values.") : String.join(". ", reasons);
        } else if (exception instanceof BadRequestException || exception instanceof NotFoundException) {
            message = copy.text(exception.getMessage());
        } else {
            message = copy.text("The request is not valid. Review the entered values.");
        }
        return ResponseEntity.status(status).body(Map.of("status", status.value(), "error", copy.text(status.getReasonPhrase()),
            "message", message, "path", request.getRequestURI()));
    }
}
