package edu.cpp.game.analytics;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ProjectionTest {
  private final ObjectMapper json = new ObjectMapper();
  private final JdbcTemplate db =
      new JdbcTemplate(
          new DriverManagerDataSource(
              "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", ""));
  private final EventStore inbox = new EventStore(db, json, mock(RabbitTemplate.class));
  private final AnalyticsProjection projection = new AnalyticsProjection(db, inbox, json);

  private void send(String id, String type, Object data) throws Exception {
    projection.consume(
        json.writeValueAsString(new Envelope(id, type, "player", json.valueToTree(data))));
  }

  @Test
  void redeliveredSessionCountsOnce() throws Exception {
    var session = new Session("s", "game", "Portal 2", "2026-05-02", 45);
    send("event", Events.SESSION, session);
    send("event", Events.SESSION, session);
    var recap = projection.recap("player", 2026);
    assertEquals(1, recap.sessions());
    assertEquals(45, recap.diaryMinutes());
  }

  @Test
  void lateOlderStatusCannotUndoCompletion() throws Exception {
    send("new", Events.STATUS, new GameStatus("game", "Portal 2", "COMPLETED", 2));
    send("old", Events.STATUS, new GameStatus("game", "Portal 2", "PLAYING", 1));
    assertEquals(1, projection.recap("player", 2026).completed());
  }
}
