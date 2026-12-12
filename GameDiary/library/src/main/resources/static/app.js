const $ = (id) => document.getElementById(id);
const names = {
  library: ["Collection", "My library"],
  discover: ["Explore", "Discover games"],
  diary: ["Play history", "Session diary"],
  recap: ["Statistics", "Yearly recap"],
  feed: ["Players & reviews", "Community"],
  account: ["Profile settings", "Account & imports"],
};
const nice = (value) =>
  String(value)
    .toLowerCase()
    .replaceAll("_", " ")
    .replace(/^./, (c) => c.toUpperCase());
const localDay = new Date();
const dayString = new Date(
  localDay.getTime() - localDay.getTimezoneOffset() * 60000,
)
  .toISOString()
  .slice(0, 10);
let shelf = [],
  selected,
  view = "discover",
  polling = false;
async function api(url, method = "GET", data) {
  const options = { method, headers: {} };
  if (data !== undefined) {
    options.headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(data);
  }
  const res = await fetch(url, options),
    raw = await res.text();
  let body;
  try {
    body = raw ? JSON.parse(raw) : null;
  } catch {
    body = null;
  }
  if (!res.ok) {
    const error = new Error(
      body?.message || "Request failed (" + res.status + ").",
    );
    error.status = res.status;
    throw error;
  }
  return body;
}
function message(s, error = false) {
  $("message").textContent = s;
  $("message").className = error ? "error" : "";
}
function safe(f) {
  return async (e) => {
    e?.preventDefault();
    try {
      await f(e);
    } catch (err) {
      message(err.message, true);
      if ($("detail").open) $("detailMessage").textContent = err.message;
    }
  };
}
function el(tag, text, cls) {
  const n = document.createElement(tag);
  if (text !== undefined) n.textContent = text;
  if (cls) n.className = cls;
  return n;
}
function button(label, fn, cls = "soft") {
  const b = el("button", label, cls);
  b.type = "button";
  b.onclick = safe(fn);
  return b;
}
function artwork(g) {
  const cover = el("div", undefined, "cover");
  const label = g.title || g.game || "Game";
  const letters = el(
    "span",
    label
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map((w) => w[0])
      .join("")
      .toUpperCase(),
  );
  letters.setAttribute("aria-hidden", "true");
  cover.append(letters);
  const candidates = [];
  const steamId = /^steam-(\d+)$/.exec(g.id || g.gameId || "");
  if (steamId && /^\/artwork\//.test(g.cover || "")) candidates.push(g.cover);

  if (
    g.cover &&
    (/^https:\/\//.test(g.cover) || /^\/artwork\/\d+\.jpg$/.test(g.cover))
  )
    candidates.push(g.cover);
  const steam = /^steam-(\d+)$/.exec(g.id || g.gameId || "");
  if (steam)
    candidates.push(
      "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/" +
        steam[1] +
        "/header.jpg",
    );
  const sources = [...new Set(candidates)];
  if (sources.length) {
    const img = el("img");
    img.alt = label + " artwork";
    img.referrerPolicy = "no-referrer";
    img.loading = "lazy";
    img.onload = () => {
      letters.hidden = true;
    };
    img.onerror = () => {
      if (sources.length) img.src = sources.shift();
      else {
        img.remove();
        letters.hidden = false;
      }
    };
    img.src = sources.shift();
    cover.append(img);
  }
  return cover;
}
function card(g, action, actLabel) {
  const article = el("article", undefined, "game"),
    cover = artwork(g);
  const body = el("div", undefined, "gamebody");
  body.append(
    el("span", g.status ? nice(g.status) : g.source, "badge"),
    el("h2", g.title),
    el("span", g.genre + (g.rating ? " · " + g.rating + " ★" : ""), "cardfoot"),
    button(actLabel, action),
  );
  article.append(cover, body);
  return article;
}
async function refreshShelf() {
  shelf = await api("/api/library");
  renderShelf();
  $("diaryGame").replaceChildren(
    ...shelf.map((g) => new Option(g.title, g.id)),
  );
}
function renderShelf() {
  const filter = $("shelfFilter").value;
  const shown = shelf.filter(g => filter === "ALL" || g.status === filter);
  $("shelfCount").textContent = `${shown.length} of ${shelf.length} games`;
  $("shelf").replaceChildren(...shown.map(g => card(g, () => openEntry(g.id), "Open entry")));
  if (!shown.length && shelf.length) $("shelf").append(el("p", "No games in this category yet.", "sub"));
  $("shelfEmpty").hidden = !!shelf.length;
}
const picks = [
  ["1174180", "Red Dead Redemption 2", "Adventure"],
  ["1145360", "Hades", "Roguelike"],
  ["1085660", "Destiny 2", "Action RPG"],
  ["413150", "Stardew Valley", "Simulation"],
  ["620", "Portal 2", "Puzzle"]
];
function renderFeatured() {
  $("featured").replaceChildren(...picks.map(([id,title,genre]) => {
    const g = {id: "steam-"+id,title,genre,cover: "/artwork/"+id+".jpg",source:"Featured"};
    return card(g, async () => {
      // Register the game in the real catalog before adding it to the shelf.
      const rows = await api("/api/games/search?" + new URLSearchParams({provider:"demo",q:title}));
      const match = rows.find(row => row.id === g.id);
      if (!match) throw new Error("Game is not available in the catalog.");
      await addGame(match);
    }, shelf.some(item => item.id === g.id) ? "In collection" : "+ Add to collection");
  }));
}
async function addGame(g) {
  if (shelf.some(item => item.id === g.id)) { openEntry(g.id); return; }
  await api("/api/library", "POST", {id:g.id});
  await refreshShelf();
  renderFeatured();
  message(g.title + " added to your collection.");
}
async function tab(key) {
  view = key;
  document.title = "Playmark · " + names[key][1];
  $("sectionTag").textContent = names[key][0];
  $("heading").textContent = names[key][1];
  document.querySelectorAll(".view").forEach((s) => (s.hidden = s.id !== key));
  document
    .querySelectorAll("nav button")
    .forEach((b) => b.classList.toggle("active", b.dataset.tab === key));
  $("find").hidden = key !== "library";
  $("pageTitle").hidden = key === "discover";
  message("");
  if (key === "library") await refreshShelf();
  if (key === "diary") {
    await refreshShelf();
    const rows = await api("/api/diary");
    $("sessions").replaceChildren();
    if (!rows.length)
      $("sessions").append(
        el("p", "Your logged sessions will appear here.", "sub"),
      );
    for (const item of rows) {
      const r = el("article", undefined, "entry");
      r.append(
        el("h2", item.title),
        el("p", item.day + " · " + item.minutes + " minutes"),
      );
      $("sessions").append(r);
    }
  }
  if (key === "recap") await recap();
  if (key === "discover") {
    renderFeatured();
    await refreshShelf();
    renderFeatured();
    const enabled = await api("/api/games/providers");
    const igdb = $("provider").querySelector('[value="igdb"]');
    igdb.disabled = !enabled.igdb;
    igdb.textContent = enabled.igdb
      ? "IGDB · live"
      : "IGDB · needs credentials";
    if (!enabled.igdb && $("provider").value === "igdb")
      $("provider").value = "steam";
    $("catalogHint").hidden = true;
    $("catalogHint").textContent =
      "Steam Store searches live without a key. To enable IGDB, set IGDB_CLIENT_ID and IGDB_CLIENT_SECRET in GameDiary/.env and restart Playmark.";
  }
  if (key === "feed") {
    await Promise.all([loadMembers(), loadReviews()]);
  }
  if (key === "account") {
    await loadMemberSettings();
    const a = await api("/api/accounts/steam");
    $("steamStatus").textContent = a.steamId
      ? "Linked Steam ID " + a.steamId
      : "No Steam account linked.";
    $("steamImport").disabled = !a.steamId || !a.liveImportEnabled || polling;
    $("steamHint").textContent = !a.liveImportEnabled
      ? "To import your owned games, set STEAM_API_KEY in GameDiary/.env and restart Playmark. The demo import works now."
      : a.steamId
        ? "Steam game details must be visible for import."
        : "Sign in with Steam to import your own games.";
    $("demoImport").disabled = polling;
    $("steamKeyLink").hidden = a.liveImportEnabled;
  }
}
async function search() {
  const results = await api(
    "/api/games/search?" +
      new URLSearchParams({
        provider: $("provider").value,
        q: $("query").value,
      }),
  );
  $("searchResults").hidden = false;
  $("featuredSection").hidden = true;
  $("hits").replaceChildren(
    ...results.map((g) =>
      card(
        g,
        () => addGame(g),
        shelf.some(item => item.id === g.id) ? "In collection" : "+ Add to collection",
      ),
    ),
  );
  if (!results.length) $("hits").append(el("p", "No matching games. Try a different title.", "sub"));
  message(
    results.length +
      " result" +
      (results.length === 1 ? "" : "s") +
      " from " +
      $("provider").selectedOptions[0].text +
      ".",
  );
}
function openEntry(id) {
  selected = shelf.find((g) => g.id === id);
  $("detailTitle").textContent = selected.title;
  $("detailArt").replaceChildren(artwork(selected));
  $("detailsMeta").textContent =
    nice(selected.status) +
    " · " +
    selected.importedMinutes +
    " imported lifetime minutes";
  $("stateTarget").replaceChildren(
    ...selected.allowed.sort().map((s) => new Option(nice(s), s)),
  );
  $("rating").value = selected.rating || 4;
  $("reviewText").value = selected.review || "";
  $("detailMessage").textContent = "";
  $("detail").showModal();
}
async function recap() {
  const s = await api("/api/statistics?year=" + $("year").value),
    grid = el("div", undefined, "statgrid"),
    top = el("div", undefined, "topgame");
  for (const [label, v] of [
    ["Diary minutes", s.diaryMinutes],
    ["Sessions", s.sessions],
    ["Games on shelf", s.shelfGames],
    ["Currently completed", s.completed],
  ]) {
    const box = el("div", undefined, "statbox");
    box.append(el("strong", v), el("span", label));
    grid.append(box);
  }
  top.append(
    el("div", "Most played · " + s.year, "kicker"),
    el("h2", s.topGame || "No sessions yet"),
    el("p", s.topMinutes + " diary minutes"),
  );
  $("stats").replaceChildren(
    grid,
    top,
    el(
      "p",
      "Diary totals use the selected year. Shelf completion is current. Steam lifetime minutes stay on each game entry.",
      "sub",
    ),
  );
}
function jobNode(mode) {
  return $(mode === "STEAM" ? "steamJob" : "job");
}
function jobMessage(mode, text, failed = false) {
  const node = jobNode(mode);
  node.textContent = text;
  node.classList.toggle("error", failed);
}
async function importGames(mode) {
  if (polling) return;
  polling = true;
  try {
    await tab("account");
    jobMessage(mode, "Requesting import…");
    const job = await api("/api/accounts/steam/sync", "POST", { mode });
    localStorage.setItem("gamediary-job", job.id);
    await watch(job.id);
  } catch (e) {
    jobMessage(mode, e.message, true);
  } finally {
    polling = false;
    if (!$("account").hidden) await tab("account");
  }
}
async function watch(id) {
  let mode;
  for (let n = 0; n < 90; n++) {
    let job;
    try {
      job = await api("/api/jobs/" + encodeURIComponent(id));
    } catch (error) {
      if (error.status !== 404) throw error;
      localStorage.removeItem("gamediary-job");
      return;
    }
    mode = job.mode;
    jobMessage(mode, job.status + " · " + job.message, job.status === "FAILED");
    if (["COMPLETE", "FAILED"].includes(job.status)) {
      localStorage.removeItem("gamediary-job");
      await refreshShelf();
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 900));
  }
  jobMessage(mode, "Still queued. Reload to check this job again.");
}
function steamLink(label, url) {
  const a = el("a", label, "textbtn");
  a.href = url;
  a.target = "_blank";
  a.rel = "noopener noreferrer";
  return a;
}
let playerRequest = 0;
async function findPlayer() {
  const request = ++playerRequest,
    target = $("playerResult");
  target.textContent = "Looking up Steam player…";
  let data;
  try {
    data = await api(
      "/api/players/steam?" +
        new URLSearchParams({ q: $("playerQuery").value.trim() }),
    );
  } catch (e) {
    if (request === playerRequest) target.textContent = e.message;
    return;
  }
  if (request !== playerRequest) return;
  const card = el("article", undefined, "entry playercard"),
    copy = el("div");
  if (data.profile) {
    const p = data.profile;
    if (p.avatar && p.avatar.startsWith("https://")) {
      const img = el("img");
      img.alt = "";
      img.referrerPolicy = "no-referrer";
      img.src = p.avatar;
      img.onerror = () => img.remove();
      card.append(img);
    }
    copy.append(
      el("div", "Steam player", "kicker"),
      el("h2", p.displayName),
      el("p", p.visibility + " · " + p.steamId),
    );
  } else copy.append(el("p", data.message));
  if (data.profileUrl)
    copy.append(steamLink("Open Steam profile ↗", data.profileUrl));
  copy.append(steamLink("Search display names on Steam ↗", data.searchUrl));
  card.append(copy);
  target.replaceChildren(card);
}
function memberAvatar(m) {
  const node=el("div",undefined,"member-avatar");
  node.append(el("span",(m.name || m.handle).split(/\s+/).slice(0,2).map(w=>w[0]).join("").toUpperCase()));
  if(m.avatar && /^https:\/\//.test(m.avatar)) {const img=el("img");img.alt="";img.referrerPolicy="no-referrer";img.src=m.avatar;img.onerror=()=>img.remove();node.append(img);}
  return node;
}
function favoriteStrip(m) {
  const strip=el("div",undefined,"favorite-strip");
  for(const g of m.favorites) {const art=artwork(g);art.title=g.title;strip.append(art);}
  if(!m.favorites.length) strip.append(el("span","No favorites selected yet","sub"));
  return strip;
}
async function loadMembers(){
  const rows=await api("/api/community/members?"+new URLSearchParams({q:$("memberQuery").value.trim()}));
  $("members").replaceChildren();
  if(!rows.length) {const empty=el("div",undefined,"member-empty");empty.append(el("h3","No matching members"),el("p","Create your own public profile or try another search.","sub"),button("Set up my profile",()=>tab("account")));$("members").append(empty);}
  for(const m of rows){const c=el("article",undefined,"member-card");const profile=button(m.name,()=>openMember(m.handle),"member-name");c.append(memberAvatar(m),profile,el("span","@"+m.handle,"sub"),el("p",`${m.games} games · ${m.reviews} reviews`,"sub"),favoriteStrip(m),button(m.own?"View my profile":"View profile",()=>openMember(m.handle)));$("members").append(c);}
}
async function openMember(handle){
  const {member:m,collection}=await api("/api/community/members/"+encodeURIComponent(handle));
  $("memberTitle").textContent=m.name; const target=$("memberBody");target.replaceChildren();
  const top=el("div",undefined,"member-top"), info=el("div");info.append(el("p","@"+m.handle,"kicker"),el("p",m.bio||"No bio yet."),el("p",`${m.followers} followers · ${m.followingCount} following · ${m.games} games`,"sub"));top.append(memberAvatar(m),info);target.append(top);
  if(m.steamId) target.append(steamLink("View linked Steam profile ↗","https://steamcommunity.com/profiles/"+m.steamId+"/"));
  if(!m.own) target.append(button(m.following?"Unfollow":"Follow",async()=>{try{await api("/api/community/members/"+encodeURIComponent(handle)+"/follow",m.following?"DELETE":"PUT");await openMember(handle);await loadMembers();await loadReviews();}catch(e){$("memberError").textContent=e.message;}},"accent"));
  const err=el("p",undefined,"error");err.id="memberError";target.append(err,el("h3","Favorites"),favoriteStrip(m),el("h3","Collection & reviews"));
  const list=el("div",undefined,"member-collection");for(const g of collection){const c=el("article",undefined,"member-game");const body=el("div");body.append(el("strong",g.title),el("p",nice(g.status)+(g.rating?" · "+g.rating+" ★":""),"sub"));if(g.review)body.append(el("p",g.review));c.append(artwork(g),body);list.append(c);}if(!collection.length)list.append(el("p","No games in this collection yet.","sub"));target.append(list);
  if(!$("memberDetail").open) $("memberDetail").showModal();
}
async function loadReviews(){
  const rows=await api($("feedFilter").value==="following"?"/api/community/following/reviews":"/api/feed");$("reviews").replaceChildren();
  if(!rows.length) $("reviews").append(el("p",$("feedFilter").value==="following"?"Reviews from members you follow will appear here.":"Publish a review from a library entry to start the feed.","sub"));
  for(const v of rows){const r=el("article",undefined,"entry reviewcard"),body=el("div",undefined,"reviewcopy");body.append(el("div",v.player+" · "+v.rating+" ★","kicker"),el("h2",v.game),el("p",v.text));r.append(artwork(v),body);$("reviews").append(r);}
}
async function loadMemberSettings(){
  const [m,items]=await Promise.all([api("/api/community/me"),api("/api/library")]);
  $("memberHandle").value=m?.handle||"";$("memberBio").value=m?.bio||"";$("publicProfile").checked=!!m?.visible;$("showSteam").checked=!!m?.steamId;
  $("favoriteChoices").replaceChildren(); const chosen=new Set(m?.favorites.map(g=>g.id)||[]);
  // Keep the original favorite ordering before displaying other games.
  items.sort((a,b)=>Number(chosen.has(b.id))-Number(chosen.has(a.id)) || (m?.favorites.findIndex(g=>g.id===a.id)??0)-(m?.favorites.findIndex(g=>g.id===b.id)??0));
  for(const g of items){const label=el("label",undefined,"checkline");const input=el("input");input.type="checkbox";input.value=g.id;input.checked=chosen.has(g.id);label.append(input,document.createTextNode(g.title));$("favoriteChoices").append(label);}
  if(!items.length) $("favoriteChoices").append(el("p","Add games to your collection first.","sub"));
}
$("memberForm").onsubmit=safe(loadMembers);
$("feedFilter").onchange=safe(loadReviews);
$("editCommunity").onclick=safe(()=>tab("account"));
$("closeMember").onclick=()=>$("memberDetail").close();
$("communityForm").onsubmit=safe(async()=>{await api("/api/community/me","PUT",{handle:$("memberHandle").value,bio:$("memberBio").value,visible:$("publicProfile").checked,showSteam:$("showSteam").checked,favorites:[...$("favoriteChoices").querySelectorAll("input:checked")].map(n=>n.value)});await tab("feed");message("Member profile saved.");});
$("playerForm").onsubmit = safe(findPlayer);
document
  .querySelectorAll("[data-tab]")
  .forEach((b) => (b.onclick = safe(() => tab(b.dataset.tab))));
$("searchForm").onsubmit = safe(search);
$("shelfFilter").onchange = renderShelf;
$("clearSearch").onclick = () => { $("query").value = ""; $("searchResults").hidden = true; $("featuredSection").hidden = false; message(""); };
$("sessionForm").onsubmit = safe(async () => {
  await api("/api/diary", "POST", {
    id: $("diaryGame").value,
    day: $("day").value,
    minutes: Number($("minutes").value),
  });
  await tab("diary");
  message("Session saved.");
});
$("yearForm").onsubmit = safe(recap);
$("close").onclick = () => $("detail").close();
$("stateForm").onsubmit = safe(async () => {
  await api("/api/library/" + selected.id + "/status", "PATCH", {
    status: $("stateTarget").value,
    version: selected.version,
  });
  $("detail").close();
  await refreshShelf();
  message("Status updated.");
});
$("reviewForm").onsubmit = safe(async () => {
  await api("/api/reviews", "POST", {
    id: selected.id,
    rating: Number($("rating").value),
    text: $("reviewText").value,
  });
  $("detail").close();
  await refreshShelf();
  message("Review published to Community.");
});
$("toDiary").onclick = safe(async () => {
  const id = selected.id;
  $("detail").close();
  await tab("diary");
  $("diaryGame").value = id;
});
$("profileForm").onsubmit = safe(async () => {
  await api("/api/profile", "PATCH", { name: $("nickname").value });
  $("handle").textContent = $("nickname").value;
  message("Display name saved.");
});
$("demoImport").onclick = $("emptyImport").onclick = safe(() =>
  importGames("DEMO"),
);
$("steamImport").onclick = safe(() => importGames("STEAM"));
$("day").value = $("day").max = dayString;
$("year").value = localDay.getFullYear();
for (let i = 1; i <= 10; i++)
  $("rating").add(new Option(i / 2 + " stars", i / 2));
(async () => {
  try {
    const profile = await api("/api/profile");
    $("nickname").value = $("handle").textContent = profile.name;
    const pending = localStorage.getItem("gamediary-job");
    await tab(
      pending || location.search.includes("steam=linked")
        ? "account"
        : "discover",
    );
    if (pending) {
      polling = true;
      try {
        await tab("account");
        await watch(pending);
      } finally {
        polling = false;
        if (!$("account").hidden) await tab("account");
      }
    }
  } catch (err) {
    message(err.message, true);
  }
})();
