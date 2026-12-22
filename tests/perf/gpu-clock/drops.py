# drops.py NAME PKL CSV STARTED OFF : share of late frames tied to sudden GPU clock drops, and the order of events
import sys,pickle,csv,statistics as S
n=sys.argv[1]; D=pickle.load(open(sys.argv[2],'rb')); D['gf']=D['gf'] or [(D['sw'][0][0],903000)]; base=float(sys.argv[4])*1e9-D['off']+float(sys.argv[5])*1e9
G=D['gf']; t0=max(G[0][0],D['sw'][0][0]); t1=D['sw'][-1][0]; lv=[231,310,366,422,500,578,629,680,720,770,834,903]
F=[(base+float(r['t_s'])*1e9,float(r['frame_ms']),float(r['tick_wait_ms']),float(r['kernel_ms'])) for r in csv.DictReader(open(sys.argv[3]))]
F=[f for f in F if t0+5e7<f[0]<t1]
dr=[(t,G[i-1][1]//1000,f//1000) for i,(t,f) in enumerate(G) if i and lv.index(G[i-1][1]//1000)-lv.index(f//1000)>=2]
single=sum(1 for i in range(1,len(G)) if abs(lv.index(G[i-1][1]//1000)-lv.index(G[i][1]//1000))==1)
win=lambda t:any(d-80e6<=t<=d+320e6 for d,_,_ in dr)
L=[f for f in F if f[1]>=38]; W=[f for f in L if f[2]>15]; O=[f for f in L if f[2]<=15]
nW=sum(win(f[0]) for f in W); cov=sum(win(f[0]) for f in F)/len(F)
print(f"{n}: {len(F)} frames, GPU clock steps of one level {single}, sudden drops {len(dr)}: "+', '.join(f"{(t-t0)/1e9:.1f}s {a}->{b}" for t,a,b in dr))
print(f"  late >=38 ms: {len(L)} | GPU-wait late {len(W)}, of them in a drop window {nW} (window covers {cov:.1%} of frames) | other late {len(O)}, in window {sum(win(f[0]) for f in O)}")
print(f"  >=50 ms: {sum(f[1]>=50 for f in F)}, in a drop window {sum(f[1]>=50 and win(f[0]) for f in F)}")
order=[];rec=[]
for d,a,b in dr:
    w=[f for f in F if d-150e6<f[0]<d+400e6 and f[2]>15]
    if w: order.append(round((w[0][0]-w[0][1]*1e6-d)/1e6)); 
    up=next((t for t,f in G if t>d and f//1000>=a),None); rec.append(round((up-d)/1e6) if up else None)
print('  start of the first GPU-wait frame relative to the drop, ms:',order,'| ms to climb back to the old clock:',rec)
# GPU-wait clusters without a drop
cl=[]
for f in F:
    if f[1]>=38 and f[2]>15:
        if not cl or f[0]-cl[-1][-1][0]>5e8: cl.append([])
        cl[-1].append(f)
for has in(True,False):
    c=[x for x in cl if any(win(f[0]) for f in x)==has]
    if c: print(f"  GPU-wait clusters {'with' if has else 'without'} a drop: {len(c)}, late frames each {[len(x) for x in c]}")
