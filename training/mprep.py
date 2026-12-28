import glob,soundfile as sf,numpy as np,os
import re
from concurrent.futures import ProcessPoolExecutor
from feat import power
def f(p):
    x,sr=sf.read(p,dtype='float32'); x=x if x.ndim==1 else x.mean(1); return np.log(power(x,sr)+1e-10).astype(np.float16)
if __name__=='__main__':
    voc=set()
    for a in glob.glob('musan/music/*/ANNOTATIONS'):
        for l in open(a,errors='ignore'):
            w=l.split()
            if len(w)>2 and 'Y' in w[1:]: voc.add(w[0])
    P=[p for p in sorted(glob.glob('musan/music/*/*.wav')) if os.path.basename(p)[:-4] not in voc]; print(len(P),'songs without singing,',len(voc),'with')
    with ProcessPoolExecutor(4) as ex: X=list(ex.map(f,P,chunksize=4))
    np.save('d/music.npy',np.concatenate(X)); np.save('d/music.o.npy',np.concatenate([[0],np.cumsum([len(x) for x in X])])); print(sum(map(len,X))/360000,'h')
