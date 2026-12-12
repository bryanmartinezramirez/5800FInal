"""HTTP acceptance check using two isolated browser identities. No Steam key required."""
import os, json, uuid, urllib.request, urllib.error, urllib.parse, http.cookiejar
BASE=os.getenv('GAME_BASE','http://localhost:8080')
def browser():
    client=urllib.request.build_opener(urllib.request.ProxyHandler({}),urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    def call(path,method='GET',data=None,expect=200):
        req=urllib.request.Request(BASE+'/api/'+path,method=method,headers={'Content-Type':'application/json'},data=None if data is None else json.dumps(data).encode())
        try: res=client.open(req,timeout=20)
        except urllib.error.HTTPError as e: res=e
        with res:
            raw=res.read(); assert res.status==expect,(path,res.status,raw)
            return json.loads(raw) if raw else None
    return call

a,b=browser(),browser(); suffix=uuid.uuid4().hex[:8]; alice='alice_'+suffix; bob='bob_'+suffix
for call,name in [(a,'Alice'),(b,'Bob')]:
    call('profile');call('profile','PATCH',{'name':name})
assert a('community/me') is None
# Catalog and collection still work using the offline demo provider.
game=a('games/search?q=Portal&provider=demo')[0];a('library','POST',{'id':game['id']},201)
a('reviews','POST',{'id':game['id'],'rating':5,'text':'Great puzzles!'})
def edit(handle,visible=True,favorites=[]):return {'handle':handle,'bio':'I like games','visible':visible,'favorites':favorites,'showSteam':False}
a('community/me','PUT',edit(alice,True,[game['id']]))
b('community/me','PUT',edit(bob))
assert b('community/members?q='+alice)[0]['handle']==alice
page=b('community/members/'+alice);assert page['collection'][0]['title']=='Portal 2';assert page['member']['favorites'][0]['id']==game['id']
b('community/members/'+alice+'/follow','PUT');assert b('community/members/'+alice)['member']['following'];assert b('community/following/reviews')[0]['text']=='Great puzzles!'
b('community/members/'+alice+'/follow','DELETE');assert b('community/following/reviews')==[]
a('community/me','PUT',edit(alice,False));assert b('community/members?q='+alice)==[];b('community/members/'+alice,expect=404)
q=urllib.parse.quote('https://steamcommunity.com/search/users/#text=castroirocz',safe='');result=b('players/steam?q='+q);assert result['status']=='SEARCH' and result['searchUrl'].endswith('castroirocz')
print('PASS: isolated profiles, search, favorites, collection, follow/unfollow, following feed, visibility and Steam search link')
