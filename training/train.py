import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,sys,time,multiprocessing as mp,glob,os
from mix import *
class Block(nn.Module):
    def __init__(s,C,d,k=7):
        super().__init__(); s.d=nn.Conv1d(C,C,k,padding=d*(k//2),dilation=d,groups=C,bias=False); s.b1=nn.BatchNorm1d(C); s.p=nn.Conv1d(C,C,1,bias=False); s.b2=nn.BatchNorm1d(C)
    def forward(s,x): return x+s.b2(s.p(F.relu(s.b1(s.d(x)))))
class Net(nn.Module):
    def __init__(s,C=160,dil=(1,2,4,8,1,2,4,8)):
        super().__init__(); s.i=nn.Conv1d(K,C,5,padding=2,bias=False); s.b=nn.BatchNorm1d(C); s.bl=nn.ModuleList(Block(C,d) for d in dil); s.o=nn.Conv1d(C,40,1)
    def forward(s,x):
        x=F.relu(s.b(s.i(x)))
        for b in s.bl: x=b(x)
        return s.o(F.relu(x))
def work(q,seed,name,mus):
    torch.set_num_threads(1); m=Maker(name,mus,seed)
    while True:
        z=[m.make() for _ in range(16)]; q.put((np.stack([a[0] for a in z]),np.stack([a[1] for a in z])))
def load(): return np.load('d/music.npy',mmap_mode='r'),np.load('d/music.o.npy')
if __name__=='__main__':
    tag=sys.argv[1]; steps=int(sys.argv[2]); C=int(sys.argv[3]); init=sys.argv[4] if len(sys.argv)>4 else None
    W=1; torch.set_num_threads(4); mus=load(); q=mp.Queue(12)
    for i in range(W): mp.Process(target=work,args=(q,int(time.time())+i,'train',mus),daemon=True).start()
    dm=Maker('dev',mus,5); dv=[dm.make() for _ in range(40)]; dx=torch.tensor(np.stack([a[0] for a in dv])).transpose(1,2); dy=torch.tensor(np.stack([a[1] for a in dv]))
    net=Net(C); 
    if init: net.load_state_dict(torch.load(init))
    print('params',sum(p.numel() for p in net.parameters()),flush=True)
    peak=3e-3 if not init else 1.2e-3; opt=torch.optim.AdamW(net.parameters(),peak,weight_decay=1e-3); sch=torch.optim.lr_scheduler.OneCycleLR(opt,peak,total_steps=steps+1,pct_start=.1)
    t0=time.time(); tot=0
    for i in range(1,steps+1):
        x,y=q.get(); l=F.cross_entropy(net(torch.from_numpy(x).transpose(1,2)),torch.from_numpy(y),ignore_index=-1,label_smoothing=.03)
        opt.zero_grad(); l.backward(); nn.utils.clip_grad_norm_(net.parameters(),2.); opt.step(); sch.step(); tot+=l.item()
        if i%250==0 or i==steps:
            net.eval()
            with torch.no_grad(): o=net(dx); lp=F.cross_entropy(o,dy,ignore_index=-1).item(); g=o.argmax(1); s=dy>0; ac=((g==dy)&s).sum()/s.sum(); rs=((g==0)&(dy==0)).sum()/(dy==0).sum()
            net.train(); torch.save(net.state_dict(),f'd/{tag}.pt'); print(f'{i} train {tot/250:.3f} dev {lp:.3f} sound {ac:.3f} rest {rs:.3f} {time.time()-t0:.0f}s',flush=True); tot=0
