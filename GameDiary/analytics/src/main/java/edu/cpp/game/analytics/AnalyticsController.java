package edu.cpp.game.analytics;

import org.springframework.web.bind.annotation.*;

@RestController
public class AnalyticsController {
  private final AnalyticsProjection view;

  public AnalyticsController(AnalyticsProjection view) {
    this.view = view;
  }

  @GetMapping("/internal/{player}/statistics")
  public RecapBuilder.Recap stats(@PathVariable String player, @RequestParam int year) {
    return view.recap(player, year);
  }
}
