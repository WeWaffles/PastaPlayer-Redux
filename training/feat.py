import numpy as np
K=32; LO,HI=80.,7600.
def mel(f): return 2595*np.log10(1+f/700)
def imel(m): return 700*(10**(m/2595)-1)
def bank(rate,N):
    c=imel(np.linspace(mel(LO),mel(HI),K+2)); f=np.arange(N//2+1)*rate/N
    B=np.zeros((K,N//2+1),np.float32)
    for k in range(K):
        a,b,d=c[k:k+3]; B[k]=np.clip(np.minimum((f-a)/(b-a),(d-f)/(d-b)),0,None)
        B[k]/=max(B[k].sum(),1e-9)
    return B
_c={}
def power(x,rate):
    """mel power every 10 ms, frame t centred at t*10+5 ms. x mono float"""
    W=int(rate*0.02); N=512 if W<=512 else 1024
    if (rate,N) not in _c: _c[rate,N]=(bank(rate,N),np.hanning(W+1)[:W].astype(np.float32))
    B,w=_c[rate,N]; hop=rate/100
    n=int(len(x)/hop); st=(np.arange(n)*hop+hop/2-W/2).astype(int)
    p=np.pad(x.astype(np.float32),(W,W)); out=np.zeros((n,K),np.float32)
    for a in range(0,n,4000):
        i=st[a:a+4000,None]+W+np.arange(W)
        F=np.fft.rfft(p[i]*w,N); out[a:a+4000]=(F.real**2+F.imag**2)@B.T
    return out/(w**2).sum()
