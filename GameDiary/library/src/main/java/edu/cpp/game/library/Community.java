package edu.cpp.game.library;

import edu.cpp.game.contracts.Models;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public member directory. Browser credential IDs never leave the server. */
@Service
public class Community {
  private final JdbcTemplate db;
  private final LibraryService library;
  public Community(JdbcTemplate db, LibraryService library) {
    this.db = db; this.library = library;
    db.execute("create table if not exists members(player varchar primary key, handle varchar(24) unique not null, bio varchar(240) not null, avatar varchar(400) not null, steam_id varchar(17) not null, public_profile boolean not null)");
    db.execute("create table if not exists favorites(player varchar, gid varchar, pos int, primary key(player,gid))");
    db.execute("create table if not exists follows(follower varchar, followed varchar, primary key(follower,followed))");
  }
  public record Edit(String handle, String bio, Boolean visible, List<String> favorites, Boolean showSteam) {}
  public record Member(String handle, String name, String bio, String avatar, String steamId, boolean visible, boolean own, boolean following, int followers, int followingCount, int games, int reviews, List<LibraryService.Shelf> favorites) {}
  public record Page(Member member, List<LibraryService.Shelf> collection) {}
  static String handle(String value) {
    String h = Models.required(value,24,"Username").toLowerCase(Locale.ROOT);
    if (!h.matches("[a-z0-9_]{3,24}")) throw new IllegalArgumentException("Use 3–24 letters, numbers or underscores for your username.");
    return h;
  }
  private String player(String h) {
    return db.query("select player from members where handle=? and public_profile=true",(r,i)->r.getString(1),handle(h)).stream().findFirst().orElseThrow(()->new NoSuchElementException("Public member not found."));
  }
  public Member mine(String p) { return member(p,p).orElse(null); }
  private int count(String sql, Object... args) { return db.queryForObject(sql,Integer.class,args); }
  private Optional<Member> member(String p,String viewer) {
    var rows = db.query("select m.handle,p.name,m.bio,m.avatar,m.steam_id,m.public_profile from members m join profiles p on m.player=p.id where m.player=?", (r,i)->new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),Boolean.toString(r.getBoolean(6))},p);
    if(rows.isEmpty()) return Optional.empty();
    var row=rows.get(0); boolean own=p.equals(viewer), visible=Boolean.parseBoolean(row[5]);
    if(!own && !visible) return Optional.empty();
    var shelf=library.shelf(p); var ids=db.query("select gid from favorites where player=? order by pos",(r,i)->r.getString(1),p);
    var fav=ids.stream().flatMap(id->shelf.stream().filter(g->g.id().equals(id))).toList();
    return Optional.of(new Member(row[0],row[1],row[2],row[3],row[4],visible,own,
      count("select count(*) from follows where follower=? and followed=?",viewer,p)>0,
      count("select count(*) from follows f join members m on m.player=f.follower where f.followed=? and m.public_profile=true",p),
      count("select count(*) from follows f join members m on m.player=f.followed where f.follower=? and m.public_profile=true",p),
      shelf.size(),(int)shelf.stream().filter(g->g.review()!=null).count(),fav));
  }
  @Transactional
  public void save(String p, Edit e, String steamId, String avatar) {
    String h=handle(e.handle()); String bio=Objects.toString(e.bio(),"").strip();
    if(bio.length()>240) throw new IllegalArgumentException("Bio must be at most 240 characters.");
    var ids=e.favorites()==null?List.<String>of():e.favorites();
    if(ids.size()>4 || new HashSet<>(ids).size()!=ids.size()) throw new IllegalArgumentException("Choose up to four different favorite games.");
    var allowed=library.shelf(p).stream().map(LibraryService.Shelf::id).toList();
    if(!allowed.containsAll(ids)) throw new IllegalArgumentException("Favorites must be in your collection.");
    if(!Boolean.TRUE.equals(e.showSteam())) {steamId="";avatar="";}
    if(!steamId.matches("[0-9]{17}")) {steamId="";avatar="";}
    if(avatar.length()>400 || !avatar.matches("https://[A-Za-z0-9.-]+/[^\\s]*")) avatar="";
    try {
      db.update("merge into members(player,handle,bio,avatar,steam_id,public_profile) key(player) values(?,?,?,?,?,?)",p,h,bio,avatar,steamId,Boolean.TRUE.equals(e.visible()));
    } catch(DuplicateKeyException ex) { throw new IllegalStateException("That username is already taken."); }
    db.update("delete from favorites where player=?",p);
    for(int i=0;i<ids.size();i++) db.update("insert into favorites values(?,?,?)",p,ids.get(i),i);
  }
  public List<Member> search(String viewer,String q) {
    String term=Objects.toString(q,"").strip().toLowerCase(Locale.ROOT);
    if(term.length()>80) throw new IllegalArgumentException("Search is too long.");
    return db.query("select m.player from members m join profiles p on p.id=m.player where m.public_profile=true and (locate(?,m.handle)>0 or locate(?,lower(p.name))>0 or ?='') order by m.handle limit 50",(r,i)->r.getString(1),term,term,term).stream().flatMap(p->member(p,viewer).stream()).toList();
  }
  public Page page(String viewer,String h) { String p=player(h); return new Page(member(p,viewer).orElseThrow(),library.shelf(p)); }
  @Transactional
  public void follow(String viewer,String h,boolean value) {
    String p=player(h);
    if(p.equals(viewer)) throw new IllegalArgumentException("You cannot follow yourself.");
    if(value) {
      if(mine(viewer)==null || !mine(viewer).visible()) throw new IllegalArgumentException("Publish your own member profile before following someone.");
      db.update("merge into follows(follower,followed) key(follower,followed) values(?,?)",viewer,p);
    } else db.update("delete from follows where follower=? and followed=?",viewer,p);
  }
  public List<LibraryService.Review> followingFeed(String viewer) {
    return db.query("select p.name,s.title,s.rating,s.review,s.gid,s.cover from shelf s join profiles p on s.player=p.id join members m on m.player=p.id join follows f on f.followed=p.id where f.follower=? and m.public_profile=true and s.review is not null order by s.reviewed_at desc limit 50",(r,i)->new LibraryService.Review(r.getString(1),r.getString(2),r.getDouble(3),r.getString(4),r.getString(5),edu.cpp.game.contracts.GameArt.cover(r.getString(5),r.getString(6))),viewer);
  }
}
