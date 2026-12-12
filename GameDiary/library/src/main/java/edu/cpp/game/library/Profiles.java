package edu.cpp.game.library;

import edu.cpp.game.contracts.Models;
import jakarta.servlet.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class Profiles {
  private final JdbcTemplate db;

  public Profiles(JdbcTemplate db) {
    this.db = db;
    db.execute(
        "create table if not exists profiles(id varchar primary key, name varchar not null)");
  }

  public String resolve(HttpServletRequest request, HttpServletResponse response) {
    if (request.getCookies() != null)
      for (var cookie : request.getCookies()) {
        if (!cookie.getName().equals("gamediary_profile")
            || !cookie.getValue().matches("[0-9a-f-]{36}")) continue;
        if (db.queryForObject(
                "select count(*) from profiles where id=?", Integer.class, cookie.getValue())
            > 0) return cookie.getValue();
      }
    String id = UUID.randomUUID().toString();
    db.update("insert into profiles values(?,?)", id, "Player " + id.substring(0, 4));
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from("gamediary_profile", id)
            .httpOnly(true)
            .secure(request.isSecure())
            .sameSite("Lax")
            .path("/")
            .maxAge(Duration.ofDays(180))
            .build()
            .toString());
    return id;
  }

  public Map<String, String> get(String player) {
    return Map.of(
        "name", db.queryForObject("select name from profiles where id=?", String.class, player));
  }

  public void rename(String player, String name) {
    db.update(
        "update profiles set name=? where id=?", Models.required(name, 40, "Display name"), player);
  }
}
