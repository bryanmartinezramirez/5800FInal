package edu.cpp.game.sync;

import org.springframework.web.bind.annotation.*;

@RestController
public class PlayerController {
  private final SteamPlayers players;

  public PlayerController(SteamPlayers players) {
    this.players = players;
  }

  @GetMapping("/players/steam")
  public SteamPlayers.Result find(@RequestParam String q) {
    return players.find(q);
  }
}
