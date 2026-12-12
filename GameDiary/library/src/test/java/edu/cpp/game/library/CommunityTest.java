package edu.cpp.game.library;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.*;
import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class CommunityTest {
  LibraryService library; Community community;
  @BeforeEach void setup(){
    var db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa",""));
    new Profiles(db); db.update("insert into profiles(id,name) values('secret-a','Alice'),('secret-b','Bob')");
    var json=new ObjectMapper(); library=new LibraryService(db,new EventStore(db,json,new RabbitTemplate()),json);community=new Community(db,library);
    library.add("secret-a",new Game("steam-620","Portal 2","Puzzle","","Demo"),0);
  }
  Community.Edit edit(String handle,boolean visible,List<String> fav){return new Community.Edit(handle,"My bio",visible,fav,false);}
  @Test void directoryAndPublicCollection(){
    community.save("secret-a",edit("Alice_1",true,List.of("steam-620")),"","");
    var m=community.search("secret-b","ALI").get(0);assertEquals("alice_1",m.handle());assertEquals("Portal 2",m.favorites().get(0).title());assertFalse(m.own());
    assertEquals(1,community.page("secret-b","alice_1").collection().size());
    assertFalse(m.toString().contains("secret-a"));
    community.save("secret-a",edit("alice_1",false,List.of()),"","");assertTrue(community.search("secret-b","").isEmpty());assertThrows(NoSuchElementException.class,()->community.page("secret-b","alice_1"));
  }
  @Test void uniqueHandlesAndFavoriteValidation(){
    community.save("secret-a",edit("alice",true,List.of()),"","");
    assertThrows(IllegalStateException.class,()->community.save("secret-b",edit("ALICE",true,List.of()),"",""));
    assertThrows(IllegalArgumentException.class,()->community.save("secret-b",edit("bob",true,List.of("steam-620")),"",""));
    assertThrows(IllegalArgumentException.class,()->Community.handle("a b"));
  }
  @Test void followingAndReviews(){
    community.save("secret-a",edit("alice",true,List.of()),"","");community.save("secret-b",edit("bob",true,List.of()),"","");
    library.review("secret-a","steam-620",5.0,"Excellent");
    community.follow("secret-b","alice",true);community.follow("secret-b","alice",true);
    var m=community.page("secret-b","alice").member();assertTrue(m.following());assertEquals(1,m.followers());assertEquals("Excellent",community.followingFeed("secret-b").get(0).text());
    community.follow("secret-b","alice",false);assertTrue(community.followingFeed("secret-b").isEmpty());
    assertThrows(IllegalArgumentException.class,()->community.follow("secret-a","alice",true));
  }
  @Test void steamIdentityOnlySharedWhenSelected(){
    community.save("secret-a",edit("alice",true,List.of()),"76561198000000000","https://avatars.steamstatic.com/a.jpg");assertEquals("",community.mine("secret-a").steamId());
    community.save("secret-a",new Community.Edit("alice","",true,List.of(),true),"76561198000000000","https://avatars.steamstatic.com/a.jpg");assertEquals("76561198000000000",community.mine("secret-a").steamId());
  }
}
