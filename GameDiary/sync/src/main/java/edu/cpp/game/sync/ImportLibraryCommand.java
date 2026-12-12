package edu.cpp.game.sync;

import edu.cpp.game.contracts.Models.ImportRequest;

// Broker data becomes an executable request only after the worker receives it.
public record ImportLibraryCommand(String job, String player) {
  public static ImportLibraryCommand from(ImportRequest request) {
    return new ImportLibraryCommand(request.job(), request.player());
  }

  public void execute(ImportJobs receiver) {
    receiver.fetchAndStage(job, player);
  }
}
