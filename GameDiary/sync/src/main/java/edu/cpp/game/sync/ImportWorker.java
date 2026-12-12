package edu.cpp.game.sync;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.EventStore;
import edu.cpp.game.contracts.Models.ImportRequest;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ImportWorker {
  private final EventStore events;
  private final ObjectMapper json;
  private final ImportJobs jobs;

  public ImportWorker(EventStore events, ObjectMapper json, ImportJobs jobs) {
    this.events = events;
    this.json = json;
    this.jobs = jobs;
  }

  @RabbitListener(queues = "sync.requests")
  @Transactional
  public void onRequest(String payload) {
    var envelope = events.decode(payload);
    if (!events.first(envelope.id())) return;
    var request = json.convertValue(envelope.body(), ImportRequest.class);
    if (!envelope.player().equals(request.player()))
      throw new IllegalArgumentException("Event and command profiles differ.");
    ImportLibraryCommand.from(request).execute(jobs);
  }
}
