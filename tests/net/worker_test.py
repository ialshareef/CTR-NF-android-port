"""worker_test.py EDGE_OR_CHROME : relay/src/worker.js in a browser's JavaScript engine, with stand-ins for Cloudflare's own classes.
It checks our logic (places, passing on, refusals), not Cloudflare."""
import os, re, subprocess, sys, tempfile
here = os.path.dirname(os.path.abspath(__file__))
code = open(here + '/../../relay/src/worker.js', encoding='utf-8').read().replace('export default', 'const worker =').replace('export class', 'class')  # Room and List
test = r'''
class Sock { constructor(){this.readyState=1;this.log=[]} serializeAttachment(a){this.a=structuredClone(a)} deserializeAttachment(){return this.a&&structuredClone(this.a)}
  send(d){ if(this.readyState!==1) throw Error('closed'); this.log.push(typeof d==='string'?d:[...new Uint8Array(d)]) } close(c){this.readyState=3;this.code=c} }
globalThis.WebSocketPair=function(){return [new Sock(),new Sock()]};
globalThis.Response=class{constructor(b,o={}){this.status=o.status||200;this.body=b;this.webSocket=o.webSocket}};
let made=[]; class Ctx{constructor(){this.ws=[];const m=new Map();this.m=m;this.storage={get:async k=>structuredClone(m.get(k)),put:async(k,v)=>void m.set(k,structuredClone(v)),setAlarm:async t=>{this.alarm=t},deleteAll:async()=>m.clear()}} acceptWebSocket(w){this.ws.push(w);made.push(w)} getWebSockets(){return this.ws.filter(w=>w.readyState===1)}}
const out=[],ok=(n,c,x)=>out.push((c?'PASS ':'FAIL ')+n+(c?'':'  '+JSON.stringify(x)));
(async()=>{ try{
 const ctx=new Ctx(); let room=new Room(ctx); const env={ROOMS:{idFromName:n=>n,get:()=>room}}, id='ab'.repeat(16), T=n=>String(n).repeat(32).slice(0,32);
 const go=async(tok,role,path='/r/'+id,up='websocket')=>{const before=made.length;const h=new Map([['Upgrade',up],['X-Room-Token',tok],['X-Room-Role',role]]);const r=await worker.fetch({url:'https://x'+path,method:'GET',headers:{get:k=>h.get(k)}},env);return [r.status,made[before]]};
 let lctx=new Ctx(), lister=new List(lctx); const jobs=[]; ctx.waitUntil=p=>jobs.push(p); ctx.id={toString:()=>'room1'}; env.LIST={idFromName:n=>n,get:()=>({fetch:(u,o={})=>lister.fetch({method:o.method||'GET',json:async()=>JSON.parse(o.body)})})}; room=new Room(ctx,env);
 const shown=async()=>{await Promise.all(jobs); const r=await worker.fetch({url:'https://x/public',method:'GET',headers:new Map()},env); return JSON.parse(r.body).rooms}, card=(o={})=>'public '+JSON.stringify({code:'CTRNF2:'+'a'.repeat(67),edition:'CUSA13795',build:'net-1',state:'open',players:['one'],...o});
 ok('another path: 404',(await go(T(1),'host','/x'))[0]===404); ok('no WebSocket: 426',(await go(T(1),'host',undefined,'')) [0]===426); ok('a wrong token: 400',(await go('zz','host'))[0]===400);
 env.JOINS={limit:async()=>({success:false})}; ok('too many joins: 429',(await go(T(1),'host'))[0]===429); env.JOINS={limit:async()=>({success:true})};
 ok('a guest before the host: 404',(await go(T(2),'guest'))[0]===404);
 const [s1,h]=await go(T(1),'host'); ok('the host is player 1',s1===101&&h.log[0]==='me 1',h&&h.log); ok('a second host: 409',(await go(T(9),'host'))[0]===409);
 const [,g]=await go(T(2),'guest'); const [,g3]=await go(T(3),'guest'); ok('guests get 2 and 3',g.log[0]==='me 2'&&g3.log[0]==='me 3',[g.log,g3.log]); ok('all are told who is there',h.log.includes('in 2')&&h.log.includes('in 3')&&g.log.includes('in 1')&&g.log.includes('in 3')&&g3.log.includes('in 2'),h.log);
 ok('no public room at first',(await shown()).length===0); room.webSocketMessage(g,card()); ok('a guest cannot list the room',(await shown()).length===0); room.webSocketMessage(h,card({players:['<b>x']})); room.webSocketMessage(h,card({code:'http://x'})); room.webSocketMessage(h,'public {'); ok('a wrong card is not taken',(await shown()).length===0);
 room.webSocketMessage(h,card()); room.webSocketMessage(h,card({state:'playing',players:['one','two'],more:1})); { const l=await shown(); ok('the host lists its room, and how it is now',l.length===1&&l[0].state==='playing'&&l[0].players.length===2&&!('more' in l[0])&&l[0].since>0&&!('seen' in l[0]),l); }
 lister=new List(lctx); ok('the list outlives a sleep',(await shown()).length===1); lister.rooms.get('room1').seen-=200e3; ok('a silent room falls out',(await shown()).length===0); room.webSocketMessage(h,card());
 for(const w of [h,g,g3]) w.log=[];
 room.webSocketMessage(h,new Uint8Array([2,0,2,7,8, 3,0,1,9, 1,0,1,5, 6,0,1,5]).buffer); ok('each part goes to its player, with the sender\'s number',JSON.stringify([g.log,g3.log,h.log])==='[[[1,0,2,7,8]],[[1,0,1,9]],[]]',[g.log,g3.log,h.log]);
 room=new Room(ctx,env); room.webSocketMessage(g,new Uint8Array([1,0,1,4]).buffer); ok('places are known after a sleep',JSON.stringify(h.log)==='[[2,0,1,4]]',h.log);
 const [,g2]=await go(T(2),'guest'); ok('the same phone again: its old place, the old line closed',g2.log[0]==='me 2'&&g.readyState===3,g2.log); h.log=[]; room.webSocketClose(g); ok('the old line\'s end puts nobody out',h.log.length===0,h.log);
 room.webSocketClose(g3); ok('who leaves is told',h.log.includes('out 3'),h.log);
 for(let i=4;i<=9;i++) await go(T(i),'guest'); ok('eight at most: 409',(await go('a'.repeat(32),'guest'))[0]===409);
 room.webSocketMessage(g2,new Uint8Array([1,0,9,4]).buffer); ok('a wrong message ends its line',g2.readyState===3);
 const [,f]=await go(T(2),'guest'); ok('and it may come back',f&&f.log[0]==='me 2',f&&f.log); for(let i=0;i<=PER_SECOND*2+1;i++) room.webSocketMessage(f,new Uint8Array([1,0,1,4]).buffer); ok('a flood ends its line',f.readyState===3);
 ok('listed until the host goes',(await shown()).length===1); room.webSocketClose(h); ok('and gone with the host',(await shown()).length===0); const [hs]=await go(T(1),'host'); ok('the host may come back',hs===101,hs);
 await room.alarm(); ok('the room ends and nothing stays',ctx.m.size===0&&ctx.getWebSockets().length===0);
 }catch(e){out.push('FAIL '+e+' '+e.stack)} document.body.textContent='BEGIN\n'+out.join('\n')+'\nEND'; })();
'''
with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
    open(t + '/t.html', 'w', encoding='utf-8').write('<!doctype html><meta charset=utf-8><body></body><script>' + code + test + '</script>')
    r = subprocess.run([sys.argv[1], '--headless=new', '--disable-gpu', '--no-first-run', '--user-data-dir=' + t + '/p', '--virtual-time-budget=5000', '--dump-dom', 'file:///' + t.replace('\\', '/') + '/t.html'], capture_output=True, timeout=50).stdout.decode('utf-8', 'replace').replace('\r', '')
m = re.search(r'BEGIN\n(.*)\nEND', r, re.S); print(m.group(1) if m else 'FAIL no answer: ' + r[-300:])
sys.exit(not m or 'FAIL' in m.group(1))
