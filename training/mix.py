"""Songs made of features: speech sung, stretched and mixed under music, all as mel power."""
import numpy as np, numba as nb, glob
from feat import bank,K
T=2000
def rows(name):
    U=np.load(f'd/{name}.u.npy'); X=np.memmap(f'd/{name}.x',np.float16,'r').reshape(-1,K); Y=np.memmap(f'd/{name}.y',np.int8,'r')
    o=np.concatenate([[0],np.cumsum(U[:,1])]); return X,Y,U,o
VOW=np.zeros(41,bool); VOW[[1,2,3,4,5,6,10,12,13,17,18,25,26,33,34]]=True
VOICED=VOW.copy(); VOICED[[7,9,10,14,19,21,22,23,24,28,35,36,37,38,39]]=True
# how a sung note's harmonics show in the bands
_B=bank(16000,512); _f=np.arange(257)*16000/512
F0=np.geomspace(90,900,160)
def comb(f0):
    P=np.zeros(257)
    for h in np.arange(1,int(7900/f0)+1): P+=np.exp(-0.5*((_f-h*f0)/38)**2)
    m=_B@P; s=np.convolve(np.pad(m,4,'edge'),np.ones(9)/9,'valid'); return np.clip(m/(s+1e-9),0.03,8)
COMB=np.stack([comb(f) for f in F0]).astype(np.float32)
def smooth9(p): # envelope without its own pitch
    l=np.log(p+1e-10); q=np.pad(l,((0,0),(2,2)),'edge'); return np.exp((q[:,:-4]+q[:,1:-3]*2+q[:,2:-2]*3+q[:,3:-1]*2+q[:,4:])/9)
@nb.njit(cache=True,fastmath=True)
def reverb(e,g,a,d,eg):
    n,k=e.shape; out=e.copy()
    for b in range(k):
        s=0.
        for t in range(n):
            s=s*a[b]+(e[t-2,b] if t>=2 else 0.); out[t,b]+=g*(1-a[b])*s*6
            if d>0 and t>=d: out[t,b]+=eg*out[t-d,b]
    return out
def shift(e,s):
    x=np.clip(np.arange(K)-s,0,K-1.001); i=x.astype(int); f=(x-i).astype(np.float32); return e[:,i]*(1-f)+e[:,i+1]*f
class Maker:
    def __init__(s,name,music,seed):
        s.X,s.Y,s.U,s.o=rows(name); s.r=np.random.default_rng(seed); s.M=music
        s.by={}
        for i,u in enumerate(s.U[:,0]): s.by.setdefault(u,[]).append(i)
        s.who=list(s.by)
    def voice(s,rest=True):
        r=s.r; who=s.by[s.who[r.integers(len(s.who))]]; E=np.zeros((T,K),np.float32); Y=np.zeros(T,np.int8); t=int(r.integers(0,300)) if rest else 0
        rate=np.exp(r.normal(0.1,.28)); hold=r.choice([0,.04,.12,.3]); vs=np.exp(r.uniform(0,.9)) if hold>0 else 1
        sung=r.random()<.45; base=r.integers(20,120); auto=r.random()<.5
        while t<T:
            i=who[r.integers(len(who))]; a,b=s.o[i],s.o[i+1]; x=s.X[a:b].astype(np.float32); y=np.array(s.Y[a:b])
            if r.random()<.6: # a line, not a whole sentence
                q=np.flatnonzero(y==0); c=int(r.integers(0,max(1,len(y)-150))); z=c+int(r.integers(150,500)); x=x[c:z]; y=y[c:z]
            if len(y)<20: continue
            ed=np.flatnonzero(np.diff(y))+1; ss=np.concatenate([[0],ed]); ee=np.concatenate([ed,[len(y)]]); idx=[]; pit=[]; p=base
            for u,v in zip(ss,ee):
                L=(v-u)/rate; ph=y[u]
                if VOW[ph] if ph>=0 else False:
                    L*=vs*np.exp(r.normal(0,.2)); p=int(np.clip(base+r.choice([-14,-7,-5,-2,0,0,2,5,7,14])*1.5,0,159))
                    if r.random()<hold: L*=r.uniform(2,10)
                elif ph==0: L=min(L*r.uniform(.3,1.5),60)
                n=max(1,int(L+r.random())); idx.append(u+(np.arange(n)+.5)*(v-u)/n); w=np.zeros(n) if auto else r.normal(0,.5)+2*np.sin(np.arange(n)*.35+r.uniform(0,6))*(n>25); pit.append(np.clip(p+w,0,159))
            idx=np.concatenate(idx).astype(int); pit=np.concatenate(pit).astype(int); n=min(len(idx),T-t); idx=idx[:n]; pit=pit[:n]
            e=np.exp(x[idx]); yy=y[idx]
            if sung:
                v=VOICED[np.maximum(yy,0)]; e[v]=smooth9(e[v])*COMB[pit[v]]
            e*=10**(r.normal(0,3)/10); E[t:t+n]=e; Y[t:t+n]=yy; t+=n
            if rest: t+=int(r.choice([5,20,50,120,300,600],p=[.3,.25,.2,.12,.08,.05])*r.uniform(.7,1.3))
        E=shift(E,r.uniform(-2.2,3)); return E,Y
    def drums(s):
        r=s.r; E=np.zeros((T,K),np.float32); beat=r.uniform(33,75)/2; k=np.arange(K)
        kick=np.exp(-k/2.2); sn=np.exp(-((k-6)/5)**2)+.35*(k>10); hat=np.clip((k-18)/10,0,1)**2; pat=[r.random(16)<p for p in(.3,.2,.6)]; pat[1][[4,12]]=True; pat[0][0]=True
        for m,(sp,dec) in enumerate(((kick,r.uniform(6,18)),(sn,r.uniform(5,14)),(hat,r.uniform(2,6)))):
            env=np.exp(-np.arange(60)/dec)*r.uniform(.2,1)**2
            for j in range(int(T/beat)):
                if pat[m][j%16]:
                    a=int(j*beat); n=min(60,T-a); E[a:a+n]+=env[:n,None]*sp
        return E*np.exp(r.normal(0,.5,(T,K)))
    def music(s):
        r=s.r; E=np.zeros((T,K),np.float32)
        for _ in range(r.choice([1,1,2])):
            X,o=s.M; i=r.integers(len(o)-1); a=int(r.integers(o[i],max(o[i]+1,o[i+1]-T))); m=np.exp(X[a:a+T].astype(np.float32))
            if len(m)<T: m=np.concatenate([m,m,m,m])[:T]
            if len(m)<T: continue
            if r.random()<.4: n=int(r.integers(120,500)); m=np.tile(m[:n],(T//n+1,1))[:T]
            m=shift(m,r.uniform(-3,3)); E+=m/(m.mean()+1e-9)*r.uniform(.3,1)
        if r.random()<.65: d=s.drums(); E=E/(E.mean()+1e-9)+d/d.mean()*r.uniform(.1,1.5)
        return E*np.exp(np.interp(np.arange(K),[0,8,16,24,31],r.normal(0,.8,5)))
    def make(s):
        r=s.r; E,Y=s.voice(); lev=E.mean(1); lo=np.convolve(lev,np.ones(9)/9,'same')+1e-9; E*=(lo**(r.uniform(.5,1)-1))[:,None]
        E*=np.exp(np.interp(np.arange(K),[0,8,16,24,31],r.normal(0,.7,5))+np.arange(K)/31*r.uniform(-.5,1.5))
        q=Y>0
        if q.sum()<200: return s.make()
        if r.random()<.75:
            rt=r.uniform(15,150); d=int(r.integers(12,55)) if r.random()<.35 else 0
            E=reverb(E,10**(r.uniform(-26,-9)/10),np.exp(-13.8/np.full(K,rt)*np.linspace(.8,1.6,K)).astype(np.float32),d,10**(r.uniform(-18,-6)/10))
        pw=E[q].mean()
        if r.random()<.3:
            B,_=s.voice(); E=E+B*(pw/(B.mean()+1e-9)*10**(r.uniform(-20,-7)/10))
        if r.random()<.93:
            M=s.music(); M*=pw/(M.mean()+1e-9)*10**(-r.uniform(-7,16)/10); E=E+M+2*np.sqrt(E*M)*np.clip(r.normal(0,.35,E.shape),-.9,.9)
        return norm(E.astype(np.float32)),Y.astype(np.int64)
def norm(E):
    m=E.mean(0)+1e-12; l=np.log(E/m+.003); return ((l-l.mean(0))/(l.std(0)+1e-3)).astype(np.float32)
