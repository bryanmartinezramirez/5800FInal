package edu.cpp.game.sync;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class ImportersTest {
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void translatesSteamMinutesAndDeduplicatesApps() throws Exception {
    var data =
        json.readTree(
            "{\"response\":{\"game_count\":2,\"games\":[{\"appid\":620,\"name\":\"Portal"
                + " 2\",\"playtime_forever\":180},{\"appid\":620,\"name\":\"Portal"
                + " 2\",\"playtime_forever\":180}]}}");
    var items = Importers.convert(data);
    assertEquals(1, items.size());
    assertEquals("steam-620", items.get(0).game().id());
    assertEquals(180, items.get(0).minutes());
  }

  @Test
  void distinguishesEmptyFromInaccessibleLibrary() throws Exception {
    assertTrue(Importers.convert(json.readTree("{\"response\":{\"game_count\":0}}")).isEmpty());
    assertThrows(
        IllegalArgumentException.class,
        () -> Importers.convert(json.readTree("{\"response\":{}}")));
  }

  @Test
  void factoryChoosesADeterministicDemoStrategy() {
    var factory = new Importers.DemoCreator();
    assertEquals("DEMO", factory.mode());
    assertEquals(2, factory.run("").size());
  }
}
