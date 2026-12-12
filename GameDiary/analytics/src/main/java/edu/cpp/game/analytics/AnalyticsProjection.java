package edu.cpp.game.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsProjection {
  private final JdbcTemplate db;
  private final EventStore events;
  private final ObjectMapper json;

  public AnalyticsProjection(JdbcTemplate db, EventStore events, ObjectMapper json) {
    this.db = db;
    this.events = events;
    this.json = json;
    db.execute(
        "create table if not exists sessions(id varchar primary key,player varchar,gid"
            + " varchar,title varchar,played date,minutes int)");
    db.execute(
        "create table if not exists states(player varchar,gid varchar,status varchar,version"
            + " int,primary key(player,gid))");
  }

  @RabbitListener(queues = "analytics.events")
  @Transactional
  public void consume(String payload) {
    var env = events.decode(payload);
    if (!events.first(env.id())) return;
    if (env.type().equals(Events.SESSION)) {
      var s = json.convertValue(env.body(), Session.class);
      db.update(
          "merge into sessions key(id) values(?,?,?,?,?,?)",
          s.id(),
          env.player(),
          s.gameId(),
          s.title(),
          LocalDate.parse(s.day()),
          s.minutes());
    } else if (env.type().equals(Events.STATUS)) {
      var state = json.convertValue(env.body(), GameStatus.class);
      db.update(
          """
          merge into states t using (values(cast(? as varchar),cast(? as varchar),cast(? as varchar),cast(? as int))) s(player,gid,status,version)
          on t.player=s.player and t.gid=s.gid
          when matched and t.version<s.version then update set status=s.status,version=s.version
          when not matched then insert(player,gid,status,version) values(s.player,s.gid,s.status,s.version)
          """,
          env.player(),
          state.gameId(),
          state.status(),
          state.version());
    }
  }

  public RecapBuilder.Recap recap(String player, int year) {
    var b = new RecapBuilder(year);
    var start = LocalDate.of(year, 1, 1);
    var end = start.plusYears(1);
    db.query(
        "select count(*),coalesce(sum(minutes),0) from sessions where player=? and played>=? and"
            + " played<?",
        r -> {
          b.sessions(r.getLong(1), r.getLong(2));
        },
        player,
        start,
        end);
    db.query(
        "select min(title),sum(minutes) as duration from sessions where player=? and played>=? and"
            + " played<? group by gid order by duration desc,min(title),gid limit 1",
        r -> {
          b.mostPlayed(r.getString(1), r.getLong(2));
        },
        player,
        start,
        end);
    db.query(
        "select count(*),sum(case when status='COMPLETED' then 1 else 0 end) from states where"
            + " player=?",
        r -> {
          b.shelf(r.getInt(1), r.getInt(2));
        },
        player);
    return b.build();
  }
}
