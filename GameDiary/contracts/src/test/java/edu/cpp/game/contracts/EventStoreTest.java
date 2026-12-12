package edu.cpp.game.contracts;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;

class EventStoreTest {
  private final DriverManagerDataSource source =
      new DriverManagerDataSource(
          "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
  private final JdbcTemplate db = new JdbcTemplate(source);
  private final RabbitTemplate broker = mock(RabbitTemplate.class);
  private final EventStore events = new EventStore(db, new ObjectMapper(), broker);
  private final TransactionTemplate transaction =
      new TransactionTemplate(new DataSourceTransactionManager(source));

  @Test
  void failedBusinessTransactionRollsBackItsEvent() {
    assertThrows(
        IllegalStateException.class,
        () ->
            transaction.execute(
                status -> {
                  events.append(Events.SESSION, "player", Map.of("minutes", 45));
                  throw new IllegalStateException("Business write failed");
                }));
    assertEquals(0, db.queryForObject("select count(*) from outbox", Integer.class));
  }

  @Test
  void negativeConfirmationRetainsSameEventUntilBrokerAccepts() {
    AtomicBoolean accepted = new AtomicBoolean(false);
    doAnswer(
            call -> {
              CorrelationData data = call.getArgument(3);
              data.getFuture().complete(new CorrelationData.Confirm(accepted.get(), "test"));
              return null;
            })
        .when(broker)
        .convertAndSend(
            eq(Events.EXCHANGE), anyString(), any(Object.class), any(CorrelationData.class));
    events.append(Events.STATUS, "player", Map.of("status", "PLAYING"));
    String original = db.queryForObject("select eid from outbox", String.class);
    events.publishPending();
    assertEquals(original, db.queryForObject("select eid from outbox", String.class));
    accepted.set(true);
    events.publishPending();
    assertEquals(0, db.queryForObject("select count(*) from outbox", Integer.class));
    verify(broker, times(2))
        .convertAndSend(
            eq(Events.EXCHANGE), eq(Events.STATUS), any(Object.class), any(CorrelationData.class));
  }

  @Test
  void inboxAllowsRetryAfterRollbackAndRejectsCommittedDuplicate() {
    assertThrows(
        IllegalStateException.class,
        () ->
            transaction.execute(
                status -> {
                  assertTrue(events.first("event-1"));
                  throw new IllegalStateException("Projection write failed");
                }));
    assertTrue(Boolean.TRUE.equals(transaction.execute(status -> events.first("event-1"))));
    assertFalse(Boolean.TRUE.equals(transaction.execute(status -> events.first("event-1"))));
  }
}
