# late.py PKL FRAME_CSV STARTED OFFSET_S : clocks and scheduling per frame, late vs normal
import sys,pickle,csv,bisect,collections,statistics as S
D=pickle.load(open(sys.argv[1],'rb')); D['gf']=D['gf'] or [(D['sw'][0][0],903000)]; base=float(sys.argv[3])*1e9-D['off']+float(sys.argv[4])*1e9
pid=[p[1] for p,v in D['names'].items() if isinstance(p,tuple) and v and 'octr' in v[0]][-1]
R=list(csv.DictReader(open(sys.argv[2]))); t0=max(D['gf'][0][0],D['sw'][0][0]); t1=D['sw'][-1][0]
FR=[(base+float(r['t_s'])*1e9,float(r['frame_ms']),r) for r in R]
FR=[f for f in FR if f[0]-f[1]*1e6>t0+5e7 and f[0]<t1]
starts=[f[0]-f[1]*1e6 for f in FR]; N=len(FR)
def step(ev): return [e[0] for e in ev],[e[1] for e in ev]
G=step(D['gf']); C={}
for t,c,f in D['cf']: C.setdefault(c,([],[])); C[c][0].append(t); C[c][1].append(f)
def mean(s,a,b):
    i=bisect.bisect_right(s[0],a)-1; tot=0;x=a;lo=9e9
    if i<0:i=0
    while x<b:
        e=min(b,s[0][i+1]) if i+1<len(s[0]) else b
        e=max(e,x); tot+=s[1][i]*(e-x); lo=min(lo,s[1][i]); x=e;i+=1
    return tot/(b-a),lo
run=[collections.Counter() for _ in FR]; cyc=[0]*N; rt=[0]*N; oth=[collections.Counter() for _ in FR]; pre=[0]*N
def add(a,b,fn):
    i=max(0,bisect.bisect_right(starts,a)-1)
    while i<N and starts[i]<b:
        x,y=max(a,starts[i]),min(b,FR[i][0])
        if y>x: fn(i,x,y)
        i+=1
last={};off={}
for t,c,pp,st,n in D['sw']:
    if c in last and last[c][1]==pp and pp:
        a=last[c][0]; g=D['tg'].get(pp)==pid
        def fn(i,x,y):
            d=(y-x)/1e6
            if g: run[i][pp]+=d; rt[i]+=d; cyc[i]+=d*mean(C[c],x,y)[0] if c in C else 0
            else: oth[i][D['names'].get(pp,pp)]+=d
        add(a,t,fn)
    last[c]=(t,n)
    if D['tg'].get(pp)==pid and st in(0,256): off[pp]=t
    if n in off:
        a=off.pop(n)
        def fp(i,x,y): pre[i]+=(y-x)/1e6
        add(a,t,fp)
rows=[]
for i,(t,m,r) in enumerate(FR):
    a=starts[i]; g,gl=mean(G,a,t); ch=bisect.bisect(G[0],t)-bisect.bisect(G[0],a)
    pg=mean(G,a-1e8,a)[0]
    rows.append(dict(ms=m,gpu=g/1e3,gmin=gl/1e3,chg=ch,dg=(g-pg)/1e3,cpu=cyc[i]/max(rt[i],1e-9)/1e3,run=rt[i]/m,wait=pre[i]/m,oth=sum(oth[i].values())/m,
      tick=float(r['tick_wait_ms']),pres=float(r['present_wait_ms']),sta=float(r['stage_a_cpu_ms']),ker=float(r['kernel_ms']),dr=float(r['draws']),t=(t-t0)/1e9))
norm=[x for x in rows if x['ms']<35]; late=[x for x in rows if x['ms']>=38]; mid=[x for x in rows if 35<=x['ms']<38]
print(f"{N} frames; normal {len(norm)}, 35-38 ms {len(mid)}, late >=38 ms {len(late)}, >=50 ms {sum(x['ms']>=50 for x in rows)}")
K=['ms','gpu','gmin','chg','dg','cpu','run','wait','oth','tick','pres','sta','ker','dr']
print('mean      '+' '.join(f'{k:>7}' for k in K))
for n,g in(('normal',norm),('35-38',mid),('late',late)):
    if g: print(f'{n:10}'+' '.join(f"{S.mean(x[k] for x in g):7.2f}" for k in K))
print('late rate by GPU clock:')
b=collections.defaultdict(lambda:[0,0])
for x in rows: q=b[round(x['gpu']/50)*50]; q[0]+=1; q[1]+=x['ms']>=38
print('  '+', '.join(f"{k}: {v[1]}/{v[0]}" for k,v in sorted(b.items())))
c=[x for x in rows if x['chg']]; n=[x for x in rows if not x['chg']]
for l,g in(('clock changed in frame',c),('no change',n)): print(f"  {l}: {sum(x['ms']>=38 for x in g)}/{len(g)} late")
print('each late frame:'); 
for x in sorted(late,key=lambda x:-x['ms'])[:24]: print('  '+f"t={x['t']:6.1f} "+' '.join(f"{k}={x[k]:.1f}" for k in K))
def top(sel):
    z=collections.Counter()
    for i in sel: z.update({k:v/FR[i][1] for k,v in oth[i].items()})
    return ', '.join(f"{k} {v/max(len(sel),1):.3f}" for k,v in z.most_common(9))
print('other processes (cores), late :',top([i for i,x in enumerate(rows) if x['ms']>=38])); print('other processes (cores), normal:',top([i for i,x in enumerate(rows) if x['ms']<35]))
print('CPU max limits seen:',sorted({(c,hi//1000) for _,c,lo,hi in D['lim']} if D['lim'] else []))
