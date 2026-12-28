import pyarrow.parquet as pq,glob,io,sys,numpy as np,soundfile as sf,os,re
from concurrent.futures import ProcessPoolExecutor
from feat import power
PH="AA AE AH AO AW AY B CH D DH EH ER EY F G HH IH IY JH K L M N NG OW OY P R S SH T TH UH UW V W Y Z ZH".split()
ID={p:i+1 for i,p in enumerate(PH)}  # 0 rest
def shard(a):
    f,g=a; t=pq.ParquetFile(f).read_row_group(g,columns=['id','audio','phonemes']).to_pylist()
    X=[];Y=[];U=[]
    for r in t:
        x,sr=sf.read(io.BytesIO(r['audio']['bytes']),dtype='float32'); assert sr==16000
        p=power(x,sr); y=np.zeros(len(p),np.int8)
        for q in r['phonemes'] or []:
            s=re.sub(r'\d','',q['phoneme']).upper(); i=ID.get(s, 0 if s in('SIL','SP','') else -1)
            y[round(q['start']*100):round(q['end']*100)]=i
        X.append(np.log(p+1e-10).astype(np.float16)); Y.append(y); U.append((int(r['id'].split('-')[0]),len(p)))
    return np.concatenate(X),np.concatenate(Y),U
if __name__=='__main__':
    os.makedirs('d',exist_ok=True)
    with ProcessPoolExecutor(4) as ex:
        for name,files in (('dev',['ls/dev_clean-00000-of-00001.parquet']),('train',sorted(glob.glob('ls/train*')))):
            jobs=[(f,g) for f in files for g in range(pq.ParquetFile(f).metadata.num_row_groups)]
            fx=open(f'd/{name}.x','wb');fy=open(f'd/{name}.y','wb');U=[]
            for x,y,u in ex.map(shard,jobs): x.tofile(fx); y.tofile(fy); U+=u
            np.save(f'd/{name}.u.npy',np.array(U)); print(name,sum(u[1] for u in U)/360000,'h',len({u[0] for u in U}),'people',flush=True)
