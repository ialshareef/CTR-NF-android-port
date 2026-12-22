# align.py PKL FRAME_CSV STARTED : best offset = most flips having an event of the thread in the same 0.3 ms bin (each flip once)
import sys,pickle,csv,bisect,collections
D=pickle.load(open(sys.argv[1],'rb')); st=float(sys.argv[3]); lo,hi=-4.,25.
pid=[p[1] for p,v in D['names'].items() if isinstance(p,tuple) and v and 'octr' in v[0]]
F=[(float(r['t_s']),float(r['frame_ms'])) for r in csv.DictReader(open(sys.argv[2]))]
base=st*1e9-D['off']; t0=D['sw'][0][0]; t1=D['sw'][-1][0]
fl=[t for t,m in F if t0<base+(t+lo)*1e9 and base+(t+hi)*1e9<t1 and abs(m-33.33)>.8]
print(len(fl),'irregular flips used')
ev=collections.defaultdict(lambda:([],[]))
for t,c,pp,s,n in D['sw']:
    if D['tg'].get(n) in pid: ev[n][0].append(t)
    if D['tg'].get(pp) in pid: ev[pp][1].append(t)
res=[]
for tid,two in ev.items():
  for kind,e in zip(('in','out'),two):
    r=len(e)/((t1-t0)/1e9)
    if not 25<r<700: continue
    h=collections.Counter()
    for t in fl:
        c=base+t*1e9; i=bisect.bisect_left(e,c+lo*1e9); j=bisect.bisect_left(e,c+hi*1e9)
        h.update({int((e[k]-c)//3e5) for k in range(i,j)})
    top=h.most_common(3); k,n=top[0]
    second=next((m for q,m in h.most_common(60) if abs(q-k)>4),0)
    res.append((round(n/len(fl),3),round(second/len(fl),3),round(k*.3,1),kind,tid,D['names'].get(tid),round(r)))
for x in sorted(res,key=lambda x:x[1]-x[0])[:8]: print(x)
