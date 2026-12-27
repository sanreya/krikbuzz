package com.AccioJob.krikBuzz.Exception;

import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String INTERNAL_ERROR = "An unexpected error occurred";

    public record ErrorResponse(int status, String message) {}

    @ExceptionHandler(MatchSetupException.class)
    public ResponseEntity<ErrorResponse> handleMatchSetup(MatchSetupException ex) {
        return response(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponse> handleDataAccess(DataAccessException ex) {
        log.error("Data access failed", ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "A data operation failed");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unhandled request exception", ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR);
    }

    // Normalize Spring MVC errors, including ResponseStatusException and invalid requests.
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
                                                           HttpStatusCode status, WebRequest request) {
        String message = status.is5xxServerError() ? INTERNAL_ERROR
                : body instanceof ProblemDetail problem && problem.getDetail() != null
                    ? problem.getDetail() : "Request could not be processed";
        return new ResponseEntity<>(new ErrorResponse(status.value(), message), headers, status);
    }

    private ResponseEntity<ErrorResponse> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message));
    }
}
