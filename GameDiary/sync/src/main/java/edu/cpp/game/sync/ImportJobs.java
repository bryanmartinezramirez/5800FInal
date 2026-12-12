package edu.cpp.game.sync;

import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.*;
import java.util.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

@Service
public class ImportJobs {
  public record Job(String id, String mode, String status, String message) {}

  private final JdbcTemplate db;
  private final EventStore events;
  private final Map<String, Importers.Creator> creators = new HashMap<>();

  public ImportJobs(JdbcTemplate db, EventStore events, List<Importers.Creator> sources) {
    this.db = db;
    this.events = events;
    sources.forEach(c -> creators.put(c.mode(), c));
    db.execute(
        "create table if not exists accounts(player varchar primary key, steamid varchar unique)");
    db.execute(
        "create table if not exists jobs(id varchar primary key,player varchar,mode varchar,account"
            + " varchar,status varchar,detail varchar)");
  }

  public Optional<String> account(String player) {
    return db
        .query("select steamid from accounts where player=?", (r, i) -> r.getString(1), player)
        .stream()
        .findFirst();
  }

  public void link(String player, String id) {
    if (id == null || !id.matches("[0-9]{17}"))
      throw new IllegalArgumentException("Invalid Steam ID.");
    try {
      db.update("merge into accounts key(player) values(?,?)", player, id);
    } catch (org.springframework.dao.DuplicateKeyException e) {
      throw new IllegalStateException("This Steam account is already linked.");
    }
  }

  public boolean liveEnabled() {
    return creators.get("STEAM").available();
  }

  @Transactional
  public Job request(String player, String mode) {
    if (mode == null || !creators.containsKey(mode))
      throw new IllegalArgumentException("Choose DEMO or STEAM import.");
    if (!creators.get(mode).available())
      throw new IllegalStateException(
          "Live Steam import needs STEAM_API_KEY. Add it in GameDiary/.env and restart Playmark."
              + " Demo import is available now.");
    String account =
        mode.equals("STEAM")
            ? account(player)
                .orElseThrow(() -> new IllegalStateException("Link a Steam account first."))
            : "";
    String job = UUID.randomUUID().toString();
    db.update(
        "insert into jobs values(?,?,?,?,?,?)",
        job,
        player,
        mode,
        account,
        "QUEUED",
        "Waiting for worker");
    events.append(Events.REQUEST, player, new ImportRequest(job, player, mode));
    return get(player, job);
  }

  public Job get(String player, String id) {
    return db
        .query(
            "select id,mode,status,detail from jobs where player=? and id=?",
            (r, i) -> new Job(r.getString(1), r.getString(2), r.getString(3), r.getString(4)),
            player,
            id)
        .stream()
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("Unknown import job."));
  }

  // Runs inside the worker transaction so fetch results and their event commit together.
  public void fetchAndStage(String job, String player) {
    var current = get(player, job);
    if (!current.status().equals("QUEUED")) return;
    var account = db.queryForObject("select account from jobs where id=?", String.class, job);
    List<Owned> games;
    try {
      games = creators.get(current.mode()).run(account);
    } catch (IllegalArgumentException e) {
      fail(job, e.getMessage());
      return;
    } catch (RestClientException e) {
      fail(job, "Steam request failed. Check the API key and connection, then retry the import.");
      return;
    }
    events.append(Events.RESULT, player, new Imported(job, games));
    db.update(
        "update jobs set status='APPLYING',detail=? where id=?",
        games.size() + " titles fetched",
        job);
  }

  private void fail(String job, String reason) {
    db.update("update jobs set status='FAILED',detail=? where id=?", reason, job);
  }

  @RabbitListener(queues = "sync.applied")
  @Transactional
  public void applied(String payload) {
    var env = events.decode(payload);
    if (!events.first(env.id())) return;
    db.update(
        "update jobs set status='COMPLETE',detail=? where id=? and player=?",
        env.body().path("count").asInt() + " titles applied",
        env.body().path("job").asText(),
        env.player());
  }
}
