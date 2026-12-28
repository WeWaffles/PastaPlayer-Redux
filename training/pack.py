"""cmudict -> words.bin: sorted, each word's shared start with the last, the rest of it, its sounds. Deflated."""
import re,zlib
from prep import PH
ID={p:i+1 for i,p in enumerate(PH)}
D={}
for l in open('cmudict.dict'):
    l=l.split('#')[0].split()
    if not l: continue
    w=l[0]; 
    if '(' in w: continue
    k=re.sub(r"[^a-z]","",w)
    if not k or k!=re.sub(r"['.\-]","",w): continue
    ph=[ID[re.sub(r'\d','',p)] for p in l[1:]]
    if k in D and "'" in w: # "we'll" and "well": the plain word wins
        continue
    D[k]=ph
print(len(D),'words')
out=bytearray(); prev=b''
for q,w in enumerate(x for x in sorted(D) if len(x)<40):
    if q%64==0: prev=b''
    b=w.encode(); n=0
    while n<min(len(b),len(prev),31) and b[n]==prev[n]: n+=1
    s=b[n:]; out+=bytes([n,len(s)])+s+bytes([len(D[w])])+bytes(D[w]); prev=b
import os; R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/src/main/resources/carbonara')
c=zlib.compress(bytes(out),9); print(len(out),len(c))
open(R+'/words','wb').write(c)
