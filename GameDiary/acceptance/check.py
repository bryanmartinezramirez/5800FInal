"""Black-box acceptance tests. Targets a fresh browser profile on the running four-service deployment."""
from datetime import date
import http.cookiejar
import json
import os
from pathlib import Path
import sys
import time
import urllib.error
import urllib.request

BASE = os.environ.get("GAME_BASE", "http://localhost:8080")
STATE = Path(os.environ.get("RECOVERY_STATE","/tmp/gamediary-recovery.json"))
jar = http.cookiejar.CookieJar()
client = urllib.request.build_opener(urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(jar))
cookie = None

def request(path, method="GET", data=None, expect=200):
    global cookie
    headers = {"Content-Type":"application/json"}
    if cookie:
        headers["Cookie"] = cookie
    req = urllib.request.Request(BASE+"/api/"+path, data=None if data is None else json.dumps(data).encode(), headers=headers, method=method)
    try:
        res = client.open(req, timeout=22)
    except urllib.error.HTTPError as exc:
        res = exc
    with res:
        raw = res.read()
        assert res.status == expect, (method,path,res.status,expect,raw[:300])
        if not cookie:
            cookie = "; ".join(c.name+"="+c.value for c in jar)
        return json.loads(raw) if raw else None

def eventually(read, predicate):
    end = time.monotonic()+55
    while True:
        v = read()
        if predicate(v):
            return v
        if time.monotonic()>end:
            raise AssertionError("Timeout waiting for state: "+str(v)[:400])
        time.sleep(.4)

def start():
    request("profile")
    request("profile","PATCH",{"name":"Acceptance player"})

def library_game():
    hits=request("games/search?q=Portal&provider=demo")
    assert hits[0]["title"]=="Portal 2"
    request("library","POST",{"id":hits[0]["id"]},201)
    return hits[0]["id"]

def import_demo():
    job = request("accounts/steam/sync","POST",{"mode":"DEMO"},202)
    eventually(lambda:request("jobs/"+job["id"]), lambda v:v["status"]=="COMPLETE")

def normal():
    start()
    providers=request("games/providers")
    assert providers["steam"] and providers["demo"]
    if not providers["igdb"]:
        blocked=request("games/search?q=Portal&provider=igdb",expect=409)
        assert "IGDB_CLIENT_ID" in blocked["message"] and "IGDB_CLIENT_SECRET" in blocked["message"]
    account=request("accounts/steam")
    assert isinstance(account["liveImportEnabled"],bool)
    if not account["liveImportEnabled"]:
        assert "STEAM_API_KEY" in request("accounts/steam/sync","POST",{"mode":"STEAM"},409)["message"]
    people=request("players/steam?q=Example%20Display%20Name")
    assert people["status"]=="SEARCH" and "steamcommunity.com/search/users/" in people["searchUrl"]
    print("PASS  Unconfigured providers, actionable errors and Steam display-name discovery",flush=True)
    gid=library_game()
    print("PASS  Search catalog and add a game", flush=True)
    request("library/"+gid+"/status","PATCH",{"status":"COMPLETED","version":0},409)
    request("library/"+gid+"/status","PATCH",{"status":"PLAYING","version":0})
    request("reviews","POST",{"id":gid,"rating":5.25,"text":"Invalid"},400)
    request("reviews","POST",{"id":gid,"rating":4.5,"text":"Co-op puzzles worth replaying."})
    assert any(r["game"]=="Portal 2" and r["rating"]==4.5 for r in request("feed"))
    from urllib.parse import urljoin
    review=next(r for r in request("feed") if r["game"]=="Portal 2" and r["rating"]==4.5)
    assert review["gameId"]==gid and review["cover"]=="/artwork/620.jpg"
    with client.open(urljoin(BASE,review["cover"]),timeout=5) as picture:
        assert picture.headers.get_content_type()=="image/jpeg" and picture.read(2)==b"\xff\xd8"
    print("PASS  Enforce rating rules and publish a review with real game artwork",flush=True)
    today=date.today()
    request("diary","POST",{"id":gid,"day":str(today),"minutes":45},201)
    last=f"{today.year-1}-06-01"
    request("diary","POST",{"id":gid,"day":last,"minutes":15},201)
    r=eventually(lambda:request("statistics?year="+str(today.year)),lambda v:v["diaryMinutes"]==45)
    assert r["topGame"]=="Portal 2" and r["sessions"]==1
    eventually(lambda:request("statistics?year="+str(today.year-1)),lambda v:v["diaryMinutes"]==15)
    print("PASS  Deliver a diary event and build year-specific statistics",flush=True)
    import_demo();import_demo()
    rows=request("library")
    portal=next(x for x in rows if x["id"]==gid)
    assert len(rows)==2 and portal["status"]=="PLAYING" and portal["rating"]==4.5 and portal["importedMinutes"]==180
    assert request("statistics?year="+str(today.year))["diaryMinutes"]==45
    print("PASS  Import twice through RabbitMQ; preserve user edits and separate Steam minutes",flush=True)
    global cookie
    jar.clear();cookie=None;request("profile")
    assert request("library")==[] and request("diary")==[]
    assert any(r["game"]=="Portal 2" for r in request("feed"))
    print("PASS  Second profile has an independent shelf and can see the public review",flush=True)

def pause():
    start();gid=library_game()
    request("diary","POST",{"id":gid,"day":str(date.today()),"minutes":37},201)
    assert len(request("diary"))==1
    STATE.write_text(json.dumps({"cookie":cookie,"year":date.today().year}))
    print("PASS  Library acknowledged the session while analytics was stopped",flush=True)

def resume():
    global cookie
    saved=json.loads(STATE.read_text());cookie=saved["cookie"]
    r=eventually(lambda:request("statistics?year="+str(saved["year"])),lambda v:v["diaryMinutes"]==37)
    assert r["sessions"]==1 and r["topGame"]=="Portal 2"
    STATE.unlink()
    print("PASS  Restarted consumer projected one queued 37-minute session",flush=True)

if __name__=="__main__":
    actions={"normal":normal,"pause":pause,"resume":resume}
    if len(sys.argv)!=2 or sys.argv[1] not in actions:
        sys.exit("Usage: python3 acceptance/check.py normal|pause|resume")
    actions[sys.argv[1]]()
