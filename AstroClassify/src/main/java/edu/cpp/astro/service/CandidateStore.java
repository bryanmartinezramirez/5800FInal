package edu.cpp.astro.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.astro.review.ReviewState;
import edu.cpp.astro.service.ClassificationFacade.Result;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CandidateStore {
  public record Item(
      String id,
      String filename,
      String type,
      String algorithm,
      boolean candidate,
      ReviewState status,
      int version,
      Integer hdu) {}

  public record Detail(Result result, ReviewState status, int version, Set<ReviewState> allowed) {}

  private final JdbcTemplate db;
  private final ObjectMapper json;

  public CandidateStore(JdbcTemplate db, ObjectMapper json) {
    this.db = db;
    this.json = json;
    db.execute(
        "create table if not exists spectra(id text primary key, filename text, type text,"
            + " algorithm text, candidate integer, status text, version integer, payload text)");
  }

  public void save(Result result, ReviewState state) {
    try {
      db.update(
          "insert into spectra values(?,?,?,?,?,?,0,?)",
          result.id(),
          result.filename(),
          result.type(),
          result.algorithm(),
          result.candidate() ? 1 : 0,
          state.name(),
          json.writeValueAsString(result));
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException("Cannot encode spectrum.", e);
    }
  }

  public List<Item> list() {
    return db.query(
        "select id,filename,type,algorithm,candidate,status,version,json_extract(payload,'$.hdu')"
            + " from spectra order by rowid desc",
        (r, n) ->
            new Item(
                r.getString(1),
                r.getString(2),
                r.getString(3),
                r.getString(4),
                r.getInt(5) != 0,
                ReviewState.valueOf(r.getString(6)),
                r.getInt(7),
                (Integer) r.getObject(8)));
  }

  public Detail detail(String id) {
    var rows =
        db.query(
            "select payload,status,version from spectra where id=?",
            (r, n) -> {
              try {
                var state = ReviewState.valueOf(r.getString(2));
                return new Detail(
                    json.readValue(r.getString(1), Result.class),
                    state,
                    r.getInt(3),
                    state.allowed());
              } catch (java.io.IOException e) {
                throw new IllegalStateException("Stored spectrum could not be decoded.", e);
              }
            },
            id);
    return rows.stream()
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("Unknown analysis."));
  }

  public Detail review(String id, ReviewState state, int version) {
    Detail current = detail(id);
    if (current.version() != version)
      throw new IllegalStateException("This review changed. Reload the record.");
    current.status().require(state);
    if (db.update(
            "update spectra set status=?,version=version+1 where id=? and version=?",
            state.name(),
            id,
            version)
        != 1) throw new IllegalStateException("Concurrent review. Reload the record.");
    return detail(id);
  }

  private static String csv(String v) {
    String safe = v.matches("^[=+@\\-].*") ? "'" + v : v;
    return "\"" + safe.replace("\"", "\"\"") + "\"";
  }

  public String export(boolean acceptedOnly) {
    var out =
        new StringBuilder(
            "id,filename,nearest_label,algorithm,within_cutoff,review_state,fits_hdu\r\n");
    for (Item i : list())
      if (!acceptedOnly || i.status() == ReviewState.ACCEPTED)
        out.append(csv(i.id()))
            .append(',')
            .append(csv(i.filename()))
            .append(',')
            .append(csv(i.type()))
            .append(',')
            .append(i.algorithm())
            .append(',')
            .append(i.candidate())
            .append(',')
            .append(i.status())
            .append(',')
            .append(i.hdu() == null ? "" : i.hdu())
            .append("\r\n");
    return out.toString();
  }
}
