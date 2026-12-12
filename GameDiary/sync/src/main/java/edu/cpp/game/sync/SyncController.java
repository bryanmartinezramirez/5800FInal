package edu.cpp.game.sync;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/{player}")
public class SyncController {
  private final ImportJobs jobs;

  public SyncController(ImportJobs jobs) {
    this.jobs = jobs;
  }

  @GetMapping("/account")
  public Map<String, Object> account(@PathVariable String player) {
    return Map.of(
        "steamId", jobs.account(player).orElse(""), "liveImportEnabled", jobs.liveEnabled());
  }

  @PutMapping("/account")
  public void link(@PathVariable String player, @RequestBody Map<String, String> data) {
    jobs.link(player, data.get("steamId"));
  }

  @PostMapping("/jobs")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public ImportJobs.Job start(@PathVariable String player, @RequestBody Map<String, String> data) {
    return jobs.request(player, data.get("mode"));
  }

  @GetMapping("/jobs/{id}")
  public ImportJobs.Job get(@PathVariable String player, @PathVariable String id) {
    return jobs.get(player, id);
  }
}
