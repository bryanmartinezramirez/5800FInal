package edu.cpp.game.library;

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
public class LibraryApp {
  public static void main(String[] args) {
    SpringApplication.run(LibraryApp.class, args);
  }
}
