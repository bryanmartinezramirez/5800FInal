package edu.cpp.game.analytics;

import edu.cpp.game.contracts.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({
  ServiceWeb.class,
  ServiceWeb.Health.class,
  ServiceWeb.Errors.class,
  Events.class,
  EventStore.class
})
public class AnalyticsApp {
  public static void main(String[] args) {
    SpringApplication.run(AnalyticsApp.class, args);
  }
}
