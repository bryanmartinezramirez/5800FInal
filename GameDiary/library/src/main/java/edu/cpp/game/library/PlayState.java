package edu.cpp.game.library;

import java.util.Set;

public enum PlayState {
  BACKLOG {
    public Set<PlayState> next() {
      return Set.of(PLAYING, DROPPED);
    }
  },
  PLAYING {
    public Set<PlayState> next() {
      return Set.of(COMPLETED, ON_HOLD, DROPPED);
    }
  },
  ON_HOLD {
    public Set<PlayState> next() {
      return Set.of(PLAYING, DROPPED);
    }
  },
  DROPPED {
    public Set<PlayState> next() {
      return Set.of(BACKLOG, PLAYING);
    }
  },
  COMPLETED {
    public Set<PlayState> next() {
      return Set.of(PLAYING);
    }
  };

  public abstract Set<PlayState> next();

  public void require(PlayState target) {
    if (!next().contains(target))
      throw new IllegalStateException("Allowed from " + this + ": " + next());
  }
}
