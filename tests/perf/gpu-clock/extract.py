# extract.py TRACE OUT.pkl : sched switches, cpu/gpu frequency changes, thread table, boot->realtime offset
import sys,pickle
from pf import vi,fields,packets
sw=[];cf=[];gf=[];names={};tg={};lim=[];off=None
for p in packets(sys.argv[1]):
    for f,v in fields(p):
        if f==1:
            cpu=0;evs=[]
            for a,b in fields(v):
                if a==1:cpu=b
                elif a==2:evs.append(b)
            for b in evs:
                t=0
                for h,x in fields(b):
                    if h==1:t=x
                    elif h==4:
                        d=dict(fields(x)); sw.append((t,cpu,d.get(2,0),d.get(4,0),d.get(6,0)))
                        n=d.get(6,0)
                        if n not in names: names[n]=bytes(d.get(5,b'')).decode('latin1')
                    elif h==11: d=dict(fields(x)); cf.append((t,d.get(2,0),d.get(1,0)))
                    elif h==12: d=dict(fields(x)); lim.append((t,d.get(3,0),d.get(1,0),d.get(2,0)))
                    elif h==332: gf.append((t,dict(fields(x)).get(2,0)))
        elif f==2:
            for a,b in fields(v):
                if a not in (1,2): continue
                d=dict(fields(b))
                if a==2: tg[d[1]]=d.get(3)
                elif a==1: tg.setdefault(d.get(1),d.get(1)); names.setdefault(('p',d.get(1)),[bytes(y).decode('latin1') for z,y in fields(b) if z==3][:1])
        elif f==6 and off is None:
            c={}
            for a,b in fields(v):
                if a==1: d=dict(fields(b)); c[d[1]]=d[2]
            off=c[1]-c[6]
for l in(sw,cf,gf,lim): l.sort()
pickle.dump(dict(sw=sw,cf=cf,gf=gf,lim=lim,names=names,tg=tg,off=off),open(sys.argv[2],'wb'),-1)
print(len(sw),len(cf),len(gf),len(lim),'span s',(sw[-1][0]-sw[0][0])/1e9)
