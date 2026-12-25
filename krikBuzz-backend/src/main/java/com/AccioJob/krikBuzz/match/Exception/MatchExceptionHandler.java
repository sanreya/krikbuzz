package com.AccioJob.krikBuzz.match.Exception;

import org.springframework.dao.DataAccessException;
import com.AccioJob.krikBuzz.Admin.Controller.MatchController;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestControllerAdvice(assignableTypes = MatchController.class)
public class MatchExceptionHandler {
    @ExceptionHandler(MatchSetupException.class)
    public ResponseEntity<Map<String, String>> setupFailure(MatchSetupException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of("message", ex.getMessage()));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> persistenceFailure(DataAccessException ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Match data could not be saved"));
    }
}
