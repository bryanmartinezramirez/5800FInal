package edu.cpp.game.library;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.Game;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ReviewArtworkTest {
  @Test
  void earlierReviewsAndImportedGamesAcquireArtworkWithoutLosingPlayerEdits() {
    var db =
        new JdbcTemplate(
            new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", ""));
    var shelf =
        new LibraryService(
            db,
            new EventStore(
                db, new com.fasterxml.jackson.databind.ObjectMapper(), new RabbitTemplate()),
            new ObjectMapper());
    new Profiles(db);
    db.update("insert into profiles(id,name) values('a','Player A')");
    shelf.add(
        "a", new Game("steam-3240220", "Grand Theft Auto V Enhanced", "", "", "Steam Store"), 0);
    db.update("update shelf set cover='' where player='a'"); // Row written by an earlier release.
    shelf.review("a", "steam-3240220", 5.0, "Best game ever");
    assertEquals("/artwork/3240220.jpg", shelf.shelf("a").get(0).cover());
    var review = shelf.feed().get(0);
    assertEquals("/artwork/3240220.jpg", review.cover());
    assertEquals("Best game ever", review.text());
    assertEquals("steam-3240220", review.gameId());
  }

  @Test
  void igdbOnlyTitlesKeepTheirProviderCoverAndOtherSteamGamesGetHeaders() {
    assertEquals(
        "https://images.igdb.com/cover.jpg",
        GameArt.cover("igdb-5", "https://images.igdb.com/cover.jpg"));
    assertTrue(GameArt.cover("steam-440", "").endsWith("/440/header.jpg"));
  }
}
