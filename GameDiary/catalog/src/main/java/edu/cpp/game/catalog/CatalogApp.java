package edu.cpp.game.catalog;

import edu.cpp.game.contracts.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({ServiceWeb.class, ServiceWeb.Health.class, ServiceWeb.Errors.class})
public class CatalogApp {
  public static void main(String[] args) {
    SpringApplication.run(CatalogApp.class, args);
  }
}
