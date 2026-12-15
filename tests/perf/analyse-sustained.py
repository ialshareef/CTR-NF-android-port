# analyse.py PERF_CSV DEVICE_CSV VOLT_uV [BIN_S]: per-bin sustained-performance table for one run (no device access)
import csv,sys,statistics as st
perf,dev,volt=sys.argv[1],sys.argv[2],float(sys.argv[3])/1e6
B=int(sys.argv[4]) if len(sys.argv)>4 else 60
P=[r for r in csv.DictReader(open(perf)) if r['fps'] not in ('','N/A')]
D=list(csv.DictReader(open(dev)))
def f(x):
    try: return float(x)
    except: return None
t0=f(P[0]['t_s'])
# race part only: from the first second at >= 25 FPS after scene load
start=next((f(r['t_s']) for r in P if f(r['fps'])>=25 and f(r['t_s'])>60), t0)
bins={}
for r in P:
    t=f(r['t_s'])
    if t<start: continue
    bins.setdefault(int((t-start)//B),[]).append(r)
d0=f(D[0]['device_ms']) if D else 0
print("min | FPS avg | FPS min | s<29fps | >50ms | little/mid/prime MHz max | GPU MHz | GPU busy% | cpu-zone C | gpu-zone C | skin C | batt C | status")
rows=[]
for k in sorted(bins):
    R=bins[k]
    fps=[f(r['fps']) for r in R]; 
    g=lambda c:[f(r[c]) for r in R if f(r[c]) is not None]
    mx=lambda c: max(g(c)) if g(c) else float('nan')
    av=lambda c: st.mean(g(c)) if g(c) else float('nan')
    little=max(mx('cpu0_mhz'),mx('cpu1_mhz')); mid=max(mx('cpu%d_mhz'%i) for i in range(2,7)); prime=mx('cpu7_mhz')
    row=(k, st.mean(fps), min(fps), sum(1 for x in fps if x<29), sum(int(f(r['over_50ms']) or 0) for r in R), little, mid, prime, av('gpu_mhz'), av('gpu_busy_pct'), mx('zones_cpu_max_c'), mx('zones_gpuss_max_c'), mx('zone_skin_c'), mx('battery_c'), max(int(f(r['thermal_status']) or 0) for r in R))
    rows.append(row)
    print("%3d | %5.2f | %4.1f | %3d | %3d | %4.0f/%4.0f/%4.0f | %4.0f | %4.1f | %5.1f | %5.1f | %4.1f | %4.1f | %d"%row)
# power from the external monitor (battery current, negative = discharge) in the same bins
pw={}
for r in D:
    ua=f(r['battery_ua']); 
    if ua is None: continue
    tt=(f(r['device_ms'])-d0)/1000.0
    pw.setdefault(int(tt//B),[]).append(-ua/1e6*volt)
allp=[x for v in pw.values() for x in v]
print("\npower (battery discharge x %.2f V): avg %.2f W, per minute of the monitor: %s"%(volt, st.mean(allp) if allp else float('nan'), " ".join("%.2f"%st.mean(pw[k]) for k in sorted(pw))))
allfps=[f(r['fps']) for k in bins for r in bins[k]]
print("race: %d s, FPS avg %.2f, seconds under 29 FPS: %d (%.1f%%)"%(len(allfps), st.mean(allfps), sum(1 for x in allfps if x<29), 100.0*sum(1 for x in allfps if x<29)/len(allfps)))
