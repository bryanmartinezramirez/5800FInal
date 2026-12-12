package edu.cpp.game.library;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LibraryService {
  public record Shelf(
      String id,
      String title,
      String genre,
      String cover,
      PlayState status,
      int version,
      int importedMinutes,
      Double rating,
      String review,
      Set<PlayState> allowed) {}

  public record Review(
      String player, String game, double rating, String text, String gameId, String cover) {}

  private final JdbcTemplate db;
  private final EventStore events;
  private final ObjectMapper json;

  public LibraryService(JdbcTemplate db, EventStore events, ObjectMapper json) {
    this.db = db;
    this.events = events;
    this.json = json;
    db.execute(
        "create table if not exists shelf(player varchar,gid varchar,title varchar,genre"
            + " varchar,cover varchar,status varchar,version int,imported int,rating double"
            + " precision,review varchar(1600),reviewed_at timestamp,primary key(player,gid))");
    db.execute(
        "create table if not exists diary(id varchar primary key,player varchar,gid varchar,title"
            + " varchar,played date,minutes int)");
  }

  public List<Shelf> shelf(String player) {
    return db.query(
        "select gid,title,genre,cover,status,version,imported,rating,review from shelf where"
            + " player=? order by title",
        (r, i) -> {
          var state = PlayState.valueOf(r.getString(5));
          return new Shelf(
              r.getString(1),
              r.getString(2),
              r.getString(3),
              GameArt.cover(r.getString(1), r.getString(4)),
              state,
              r.getInt(6),
              r.getInt(7),
              (Double) r.getObject(8),
              r.getString(9),
              state.next());
        },
        player);
  }

  private String title(String player, String gid) {
    return db
        .query(
            "select title from shelf where player=? and gid=?",
            (r, i) -> r.getString(1),
            player,
            gid)
        .stream()
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("Add the game to your library first."));
  }

  @Transactional
  public void add(String player, Game g, int imported) {
    try {
      db.update(
          "insert into shelf(player,gid,title,genre,cover,status,version,imported)"
              + " values(?,?,?,?,?,'BACKLOG',0,?)",
          player,
          g.id(),
          g.title(),
          g.genre(),
          g.cover(),
          imported);
      events.append(Events.STATUS, player, new GameStatus(g.id(), g.title(), "BACKLOG", 0));
    } catch (DuplicateKeyException e) {
      db.update(
          "update shelf set imported=greatest(imported,?) where player=? and gid=?",
          imported,
          player,
          g.id());
    }
  }

  @Transactional
  public void change(String player, String gid, PlayState target, int version) {
    String title = title(player, gid);
    var current =
        PlayState.valueOf(
            db.queryForObject(
                "select status from shelf where player=? and gid=?", String.class, player, gid));
    current.require(target);
    if (db.update(
            "update shelf set status=?,version=version+1 where player=? and gid=? and version=?",
            target.name(),
            player,
            gid,
            version)
        != 1) throw new IllegalStateException("This game changed. Refresh its state.");
    events.append(Events.STATUS, player, new GameStatus(gid, title, target.name(), version + 1));
  }

  static double rating(Double n) {
    if (n == null || !Double.isFinite(n) || n < .5 || n > 5 || n * 2 != Math.rint(n * 2))
      throw new IllegalArgumentException("Use half-stars from 0.5 to 5.");
    return n;
  }

  public void review(String player, String id, Double stars, String text) {
    title(player, id);
    db.update(
        "update shelf set rating=?,review=?,reviewed_at=current_timestamp where player=? and gid=?",
        rating(stars),
        Models.required(text, 1500, "Review"),
        player,
        id);
  }

  public List<Review> feed() {
    return db.query(
        "select p.name,s.title,s.rating,s.review,s.gid,s.cover from shelf s join profiles p on"
            + " s.player=p.id where s.review is not null order by s.reviewed_at desc limit 50",
        (r, i) ->
            new Review(
                r.getString(1),
                r.getString(2),
                r.getDouble(3),
                r.getString(4),
                r.getString(5),
                GameArt.cover(r.getString(5), r.getString(6))));
  }

  static void validateSession(LocalDate date, int minutes) {
    if (date == null || date.isAfter(LocalDate.now()) || minutes < 1 || minutes > 1440)
      throw new IllegalArgumentException(
          "Use a date through today and a duration of 1–1440 minutes.");
  }

  @Transactional
  public Session log(String player, String gid, LocalDate day, int minutes) {
    validateSession(day, minutes);
    String name = title(player, gid);
    var event = new Session(UUID.randomUUID().toString(), gid, name, day.toString(), minutes);
    db.update("insert into diary values(?,?,?,?,?,?)", event.id(), player, gid, name, day, minutes);
    events.append(Events.SESSION, player, event);
    return event;
  }

  public List<Session> sessions(String player) {
    return db.query(
        "select id,gid,title,played,minutes from diary where player=? order by played desc,id",
        (r, i) ->
            new Session(
                r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getInt(5)),
        player);
  }

  @RabbitListener(queues = "library.imports")
  @Transactional
  public void imported(String payload) {
    var env = events.decode(payload);
    if (!events.first(env.id())) return;
    var result = json.convertValue(env.body(), Imported.class);
    for (var game : result.games()) add(env.player(), game.game(), game.minutes());
    events.append(
        Events.APPLIED, env.player(), Map.of("job", result.job(), "count", result.games().size()));
  }
}
