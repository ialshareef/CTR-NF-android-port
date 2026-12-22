# minimal Perfetto protobuf reader (no dependencies)
def vi(b,i):
    r=s=0
    while True:
        c=b[i]; i+=1; r|=(c&127)<<s
        if c<128: return r,i
        s+=7
def fields(b):
    i=0;n=len(b)
    while i<n:
        k,i=vi(b,i); w=k&7
        if w==0: v,i=vi(b,i)
        elif w==2: l,i=vi(b,i); v=b[i:i+l]; i+=l
        elif w==1: v=b[i:i+8]; i+=8
        elif w==5: v=b[i:i+4]; i+=4
        else: raise ValueError(w)
        yield k>>3,v
def packets(path):
    b=open(path,'rb').read()
    for f,v in fields(b):
        if f==1: yield v
