package edu.cpp.game.contracts;

import static org.springframework.amqp.core.BindingBuilder.bind;

import java.util.*;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class Events {
  public static final String EXCHANGE = "gamediary.events.v1",
      REQUEST = "import.request",
      RESULT = "import.result",
      APPLIED = "import.applied",
      SESSION = "diary.logged",
      STATUS = "library.status";

  @Bean
  public Declarables routes() {
    var ex = new DirectExchange(EXCHANGE, true, false);
    var work = new QueueSpec("sync.requests", REQUEST);
    var results = new QueueSpec("library.imports", RESULT);
    var ack = new QueueSpec("sync.applied", APPLIED);
    var stats = new QueueSpec("analytics.events", SESSION, STATUS);
    var items = new ArrayList<Declarable>();
    items.add(ex);
    for (var spec : List.of(work, results, ack, stats)) {
      var queue = QueueBuilder.durable(spec.name()).build();
      items.add(queue);
      for (String key : spec.keys()) items.add(bind(queue).to(ex).with(key));
    }
    return new Declarables(items);
  }

  private record QueueSpec(String name, String... keys) {}
}
