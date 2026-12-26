"""網格與貼圖的工具：減面、UV 光柵化、法線、雜訊、輸出格式。"""
from .rig import *
from .simplify import decimate
def tris(F): return np.concatenate([F[:,[0,1,2]],F[:,[0,2,3]]])
def normals(X,T):
    n=np.zeros_like(X); f=np.cross(X[T[:,1]]-X[T[:,0]],X[T[:,2]]-X[T[:,0]])
    for k in range(3): np.add.at(n,T[:,k],f)
    return n/np.maximum(np.linalg.norm(n,axis=1,keepdims=True),1e-12)
def nbrs(T,n):
    e=np.concatenate([T[:,[0,1]],T[:,[1,2]],T[:,[2,0]]]); e=np.unique(np.sort(e,1),axis=0); return np.concatenate([e,e[:,::-1]])
def smooth(X,T,it,w):
    e=nbrs(T,len(X)); d=np.bincount(e[:,0],minlength=len(X)); w=np.asarray(w)[:,None] if np.ndim(w) else w
    for _ in range(it):
        s=np.zeros_like(X); np.add.at(s,e[:,0],X[e[:,1]]); X=X+w*(np.where(d[:,None]>0,s/np.maximum(d,1)[:,None],X)-X)
    return X
S=lambda a,b,x: (lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a),0,1))
# ---- 雜訊 ----
LAT=np.random.default_rng(11).random((32,32,32))
def noise(p):
    i=np.floor(p).astype(int); f=p-i; f=f*f*(3-2*f); r=0
    for dx in(0,1):
        for dy in(0,1):
            for dz in(0,1): r=r+LAT[(i[...,0]+dx)&31,(i[...,1]+dy)&31,(i[...,2]+dz)&31]*(f[...,0] if dx else 1-f[...,0])*(f[...,1] if dy else 1-f[...,1])*(f[...,2] if dz else 1-f[...,2])
    return r
def limb(X,s,a,b):
    A,Bb=W0[a+s][1],W0[b+s][1]; d=Bb-A; L=np.linalg.norm(d); d/=L; r=X-A; t=r@d; return t/L,r-np.outer(t,d),L
UV=BA['uvs'].reshape(-1,2).copy(); FA=BA['faceVerts'].reshape(-1,4); FU=BA['faceUVs'].reshape(-1,4); R=BA['regions']
ok=(FA<13380).all(1); FA,FU=FA[ok],FU[ok]; X0=warp(P0,WT)[:13380]; WW=WT[:13380]
# 每面屬於哪裡
cen=X0[FA].mean(1); fr=R[FA].min(1)
wr=lambda s:limb(cen,s,'el','hd')[0]
hand=(WW[:,[BI[b+s] for s in'LR' for b in('hd','f1','f2','th')]].sum(1)[FA].mean(1)>.5)
hand|=((np.abs(cen[:,0])>.3)&(np.maximum(wr('L')*(cen[:,0]>0),wr('R')*(cen[:,0]<0))>.93))
headm=((fr<=1)|(WW[:,[BI['head'],BI['nkH']]].sum(1)[FA].mean(1)>.35))&(np.abs(cen[:,0])<.14)
headm&=cen[:,1]>1.485
def proxy(name,P=None):
    """MakeHuman 的衣物 → 遊戲綁定姿勢的頂點、權重、三角形、UV"""
    X,a,m=fit(name,shape(CAU) if P is None else P); X=X/10; r=a['refs'].reshape(-1,3); w=a['weights'].reshape(-1,3)
    W=np.clip((WT[r]*w[:,:,None]).sum(1),0,None); W/=np.maximum(W.sum(1,keepdims=True),1e-9)
    F=a['faceVerts'].reshape(-1,4); U=a['faceUVs'].reshape(-1,4); return warp(X,W),W,tris(F),tris(U),a['uvs'].reshape(-1,2).copy()
def raster(T,U,uv,size,vals):
    """UV 空間的光柵化：每個像素內插 vals（頂點屬性）→ (H,W,k), mask；y 往下"""
    k=vals.shape[1]; out=np.zeros((size,size,k),np.float32); mk=np.zeros((size,size),bool); q=uv*np.array([size,-size])+np.array([0,size])-.5
    for t,u in zip(T,U):
        a,b,c=q[u]; x0,y0=np.floor(np.minimum(np.minimum(a,b),c)).astype(int); x1,y1=np.ceil(np.maximum(np.maximum(a,b),c)).astype(int)
        x0,y0=max(x0,0),max(y0,0); x1,y1=min(x1,size-1),min(y1,size-1)
        if x1<x0 or y1<y0: continue
        d=(b[0]-a[0])*(c[1]-a[1])-(c[0]-a[0])*(b[1]-a[1])
        if abs(d)<1e-9: continue
        gx,gy=np.meshgrid(np.arange(x0,x1+1),np.arange(y0,y1+1))
        v=((gx-a[0])*(c[1]-a[1])-(c[0]-a[0])*(gy-a[1]))/d; w=((b[0]-a[0])*(gy-a[1])-(gx-a[0])*(b[1]-a[1]))/d; m=(v>=-1e-3)&(w>=-1e-3)&(v+w<=1.001)
        if m.any():
            V,Q=v[m][:,None],w[m][:,None]; out[gy[m],gx[m]]=vals[t[0]]*(1-V-Q)+vals[t[1]]*V+vals[t[2]]*Q; mk[gy[m],gx[m]]=True
    return out,mk
def dilate(img,mk,n):
    img=img.copy(); mk=mk.copy()
    for _ in range(n):
        s=np.zeros_like(img); c=np.zeros(mk.shape,np.float32)
        for dy,dx in((0,1),(0,-1),(1,0),(-1,0)):
            m=np.roll(mk,(dy,dx),(0,1)); s+=np.roll(img,(dy,dx),(0,1))*m[...,None]; c+=m
        f=~mk&(c>0); img[f]=s[f]/c[f][:,None]; mk|=f
    return img,mk
TX=A+'textures/'
lin=lambda a:np.where(a<=.04045,a/12.92,((a+.055)/1.055)**2.4); srgb=lambda a:np.where(a<=.0031308,a*12.92,1.055*np.clip(a,1e-9,None)**(1/2.4)-.055)
img=lambda f,s=None,mode='RGB':np.asarray((lambda i:i if s is None else i.resize((s,s) if np.isscalar(s) else s,Image.LANCZOS))(Image.open(TX+f).convert(mode)),np.float32)/255
def jpg(a,q): b=io.BytesIO(); Image.fromarray((np.clip(a,0,1)*255+.5).astype('u1')).save(b,'JPEG',quality=q,optimize=True); return b.getvalue()
def png(a): b=io.BytesIO(); Image.fromarray((np.clip(a,0,1)*255+.5).astype('u1')).quantize(48,dither=0).save(b,'PNG',optimize=True); return b.getvalue()
def pack4(W):
    """每點 4 個影響"""
    w=W.copy(); o=np.argsort(-w,1)[:,:4]; v=np.take_along_axis(w,o,1); v/=np.maximum(v.sum(1,keepdims=True),1e-9); q=np.round(v*255).astype(int); q[:,0]+=255-q.sum(1); return o.astype('u1'),q.astype('u1')
class Mesh:
    """一套衣服或皮膚：頂點共用，每一級精細度（0 近看、1 低畫質、2 觀眾）各有一份索引，分成幾個部位。"""
    def __init__(s): s.P=[];s.N=[];s.UV=[];s.W=[];s.A=[];s.D=[];s.n=0;s.T=[[],[],[]];s.R=[{},{},{}]
    def add(s,name,X,N,W,lods,uv,attr,D=None):
        """lods = 每級的 (頂點, UV) 三角形；不同的 (頂點, UV) 各一個輸出頂點"""
        key=np.concatenate([np.stack([T.ravel(),U.ravel()],1) for T,U in lods]); k,inv=np.unique(key,axis=0,return_inverse=True); at={tuple(q):i for i,q in enumerate(k.tolist())}
        v,u=k[:,0],k[:,1]; s.P.append(X[v]);s.N.append(N[v]);s.UV.append(uv[u]);s.W.append(W[v]);s.A.append(attr[v] if np.ndim(attr) else np.full(len(v),attr)); s.D.append(D[:,v] if D is not None else np.zeros((len(FACES),len(v),3)))
        for L,(T,U) in enumerate(lods):
            t=np.array([at[q] for q in zip(T.ravel().tolist(),U.ravel().tolist())]).reshape(-1,3)+s.n; s.R[L][name]=[sum(len(x) for x in s.T[L])*3,len(t)*3]; s.T[L].append(t)
        s.n+=len(v)
    def out(s,face=False):
        P,N,UV,W,A_=[np.concatenate(x) for x in(s.P,s.N,s.UV,s.W,s.A)]; bi,bw=pack4(W); assert len(P)<65536
        rec=np.zeros(len(P),np.dtype([('p','<i2',3),('n','i1',3),('a','u1'),('uv','<u2',2),('bi','u1',4),('bw','u1',4)])); assert rec.dtype.itemsize==22
        rec['p']=np.round(P*10000);rec['n']=np.round(N/np.maximum(np.linalg.norm(N,axis=1,keepdims=True),1e-9)*127);rec['a']=A_;rec['uv']=np.round(np.clip(UV,0,1)*65535);rec['bi']=bi;rec['bw']=bw
        r={'n':len(P),'v':b64(rec.tobytes()),'i':[b64(np.concatenate(t).astype('<u2').tobytes()) for t in s.T],'r':s.R}
        if face: D=np.concatenate(s.D,1); assert abs(D).max()<.0254; r['f']=[b64(np.round(d/.0002).astype('i1').tobytes()) for d in D]
        return r
def lods(X,T,U,targets,imp=None):
    """連續減面：每一級從上一級繼續"""
    r=[]
    for t in targets: T,U,k=decimate(X,T,U,t,imp); imp=imp if imp is None else imp[k]; r.append((T,U))
    return r
FACES=range(8)
b64=lambda b:base64.b64encode(b).decode()
def blur(a,r):
    a=np.asarray(a,np.float64)
    for ax in(0,1):
        p=np.pad(a,[(r+1,r) if i==ax else (0,0) for i in(0,1)],mode='edge'); c=np.cumsum(p,ax); a=(np.take(c,range(2*r+1,c.shape[ax]),ax)-np.take(c,range(0,c.shape[ax]-2*r-1),ax))/(2*r+1)
    return a
