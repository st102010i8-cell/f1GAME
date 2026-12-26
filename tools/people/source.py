"""讀 MakeHuman 的資料（npm 套件 ara3d-data 的 assets 資料夾，CC0）：人體、體型變化、衣物。"""
import gzip,struct,json,numpy as np
import sys
A=sys.argv[1].rstrip('/')+'/'     # assets 資料夾
def load(f):
    b=gzip.decompress(open(A+f+'.pack','rb').read()); n=struct.unpack('<I',b[4:8])[0]
    h=json.loads(b[8:8+n]); o=8+n; r={}
    T={'Uint32Array':'<u4','Float32Array':'<f4','Uint8Array':'u1','Uint16Array':'<u2','Int16Array':'<i2','Int32Array':'<i4','Int8Array':'i1'}
    for a in h['arrays']:
        r[a['name']]=np.frombuffer(b,T[a['type']],a['length'],o+a['offset'])
    return h['meta'],r
BM,BA=load('base'); TM,TA=load('targets'); T=TM['targets']
def tgt(name):
    o,n,s=T[name]; i=TA['idx'][o:o+n].astype(np.int64)
    # 位移是逐點差分後存成兩個位元組
    v=lambda lo,hi:(np.cumsum(TA[lo][o:o+n].astype(np.int64)|(TA[hi][o:o+n].astype(np.int64)<<8))&65535).astype(np.uint16).astype(np.int16)*s
    return i,np.stack([v('xlo','xhi'),v('ylo','yhi'),v('zlo','zhi')],1)
def shape(ws):
    P=BA['positions'].reshape(-1,3).astype(float).copy()
    for n,w in ws.items():
        i,d=tgt(n); i=np.cumsum(i)
        P[i]+=d*w
    return P
def joints(P): return {k:P[v].mean(0) for k,v in BM['joints'].items()}
def fit(name,P):
    """衣物貼到體型 P 上（每個頂點記著身體的三個點與偏移）"""
    m,a=load('proxies/'+name); r=a['refs'].reshape(-1,3); w=a['weights'].reshape(-1,3); o=a['offsets'].reshape(-1,3)
    s=np.array([abs(P[x[0]][k]-P[x[1]][k])/x[2] for k,x in enumerate(m['scale'])])
    return (P[r]*w[:,:,None]).sum(1)+o*s,a,m
