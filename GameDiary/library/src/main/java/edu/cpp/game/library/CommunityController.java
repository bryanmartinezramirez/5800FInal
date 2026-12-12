package edu.cpp.game.library;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
@RequestMapping("/api/community")
public class CommunityController {
  private final Community community; private final Profiles profiles; private final OtherServices other;
  public CommunityController(Community community, Profiles profiles, OtherServices other) {this.community=community;this.profiles=profiles;this.other=other;}
  @ModelAttribute("player") String player(HttpServletRequest req,HttpServletResponse res) {return profiles.resolve(req,res);}
  @GetMapping("/me") public Community.Member mine(@ModelAttribute("player") String p){return community.mine(p);}
  @PutMapping("/me") public Community.Member save(@ModelAttribute("player") String p,@RequestBody Community.Edit e){
    String id="",avatar="";
    if(Boolean.TRUE.equals(e.showSteam())) {
      var a=other.account(p); id=a.path("steamId").asText("");
      if(!id.matches("[0-9]{17}")) throw new IllegalArgumentException("Connect your Steam account first.");
      try {avatar=other.playerSearch(id).path("profile").path("avatar").asText("");} catch(RestClientException | edu.cpp.game.contracts.ServiceWeb.InternalError unavailable) { /* initials remain available */ }
    }
    community.save(p,e,id,avatar);return community.mine(p);
  }
  @GetMapping("/members") public List<Community.Member> search(@ModelAttribute("player") String p,@RequestParam(defaultValue="") String q){return community.search(p,q);}
  @GetMapping("/members/{handle}") public Community.Page page(@ModelAttribute("player") String p,@PathVariable String handle){return community.page(p,handle);}
  @PutMapping("/members/{handle}/follow") public void follow(@ModelAttribute("player") String p,@PathVariable String handle){community.follow(p,handle,true);}
  @DeleteMapping("/members/{handle}/follow") public void unfollow(@ModelAttribute("player") String p,@PathVariable String handle){community.follow(p,handle,false);}
  @GetMapping("/following/reviews") public List<LibraryService.Review> reviews(@ModelAttribute("player") String p){return community.followingFeed(p);}
}
