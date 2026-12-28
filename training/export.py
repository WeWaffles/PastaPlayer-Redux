import torch,struct,sys,numpy as np
from train import Net,K
sd=torch.load(sys.argv[1],map_location='cpu'); C=sd['i.weight'].shape[0]; dil=(1,2,4,8,1,2,4,8)
b=bytearray(); W=lambda *x: b.extend(struct.pack('>%di'%len(x),*x)); Fl=lambda a: b.extend(np.asarray(a,'>f4').tobytes())
def q(w): # rows
    w=w.numpy(); 
    for r in w:
        s=max(abs(r).max()/127,1e-9); Fl([s]); b.extend(np.round(r/s).astype(np.int8).tobytes())
def bn(p,w,bias=None):
    g=sd[p+'.weight']/torch.sqrt(sd[p+'.running_var']+1e-5); return w*g.view(-1,*[1]*(w.dim()-1)), sd[p+'.bias']-sd[p+'.running_mean']*g
W(C); W(sd['i.weight'].shape[2]); w,z=bn('b',sd['i.weight']); q(w.reshape(C,-1)); Fl(z); W(len(dil))
for i,d in enumerate(dil):
    W(d); w,z=bn(f'bl.{i}.b1',sd[f'bl.{i}.d.weight']); q(w.reshape(C,-1)); Fl(z)
    w,z=bn(f'bl.{i}.b2',sd[f'bl.{i}.p.weight']); q(w.reshape(C,C).T); Fl(z)
q(sd['o.weight'].reshape(40,C)); Fl(sd['o.bias'])
Y=np.memmap('d/train.y',np.int8,'r')[:12000000]; n=np.bincount(Y[Y>=0],minlength=40).astype(float); n[0]=n[1:].sum()*.6; Fl(np.log(n/n.sum()))
open(sys.argv[2],'wb').write(b); print(len(b))
