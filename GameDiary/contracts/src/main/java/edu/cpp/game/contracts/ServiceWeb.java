package edu.cpp.game.contracts;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;

@Configuration
public class ServiceWeb {
  @Bean
  public RestClient client() {
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    var factory = new JdkClientHttpRequestFactory(http);
    factory.setReadTimeout(Duration.ofSeconds(12));
    return RestClient.builder().requestFactory(factory).build();
  }

  @RestController
  public static class Health {
    @GetMapping("/health")
    public Map<String, String> health() {
      return Map.of("status", "up");
    }
  }

  public static class InternalError extends RuntimeException {
    final int status;

    public InternalError(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  @RestControllerAdvice
  public static class Errors {
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> invalid(RuntimeException e) {
      return Map.of("message", Objects.toString(e.getMessage(), "Invalid request."));
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> absent(RuntimeException e) {
      return Map.of("message", Objects.toString(e.getMessage(), "Missing item."));
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> conflict(RuntimeException e) {
      return Map.of("message", Objects.toString(e.getMessage(), "Conflicting action."));
    }

    @ExceptionHandler(InternalError.class)
    public ResponseEntity<?> internal(InternalError e) {
      return ResponseEntity.status(e.status).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<?> upstream(RestClientException error) {
      if (error instanceof RestClientResponseException r && r.getStatusCode().is4xxClientError()) {
        return ResponseEntity.status(r.getStatusCode())
            .body(
                Map.of(
                    "message",
                    "The other service rejected the request. Check the provider, link and"
                        + " inputs."));
      }
      return ResponseEntity.status(502)
          .body(Map.of("message", "A required service is unavailable. Try again."));
    }
  }
}
