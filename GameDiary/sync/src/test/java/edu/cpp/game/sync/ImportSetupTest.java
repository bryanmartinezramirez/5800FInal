package edu.cpp.game.sync;

import static org.junit.jupiter.api.Assertions.*;

import edu.cpp.game.contracts.EventStore;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.client.RestClient;

class ImportSetupTest {
  @Test
  void aLinkedPlayerCanUseDemoWhenLiveImportHasNoServerKey() {
    var db =
        new JdbcTemplate(
            new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", ""));
    var jobs =
        new ImportJobs(
            db,
            new EventStore(
                db, new com.fasterxml.jackson.databind.ObjectMapper(), new RabbitTemplate()),
            List.of(
                new Importers.DemoCreator(),
                new Importers.SteamCreator(RestClient.create(), "https://test.invalid/", "")));
    jobs.link("student", "76561198000000000");
    assertFalse(jobs.liveEnabled());
    var e = assertThrows(IllegalStateException.class, () -> jobs.request("student", "STEAM"));
    assertTrue(e.getMessage().contains("STEAM_API_KEY"));
    assertEquals(0, db.queryForObject("select count(*) from jobs", Integer.class));
    assertEquals("QUEUED", jobs.request("student", "DEMO").status());
    assertEquals(1, db.queryForObject("select count(*) from outbox", Integer.class));
  }
}
