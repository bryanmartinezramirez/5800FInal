package edu.cpp.astro.review;

import java.util.Set;

public enum ReviewState {
  PENDING {
    protected Set<ReviewState> next() {
      return Set.of(ACCEPTED, REJECTED, FLAGGED);
    }
  },
  FLAGGED {
    protected Set<ReviewState> next() {
      return Set.of(PENDING, ACCEPTED, REJECTED);
    }
  },
  ACCEPTED {
    protected Set<ReviewState> next() {
      return Set.of(PENDING);
    }
  },
  REJECTED {
    protected Set<ReviewState> next() {
      return Set.of(PENDING);
    }
  };

  protected abstract Set<ReviewState> next();

  public void require(ReviewState target) {
    if (!next().contains(target))
      throw new IllegalStateException("From " + this + " choose " + next() + ".");
  }

  public Set<ReviewState> allowed() {
    return next();
  }
}
