"""半邊收合的減面：頂點只會留下原本的（權重、變形可以直接沿用），UV 接縫不會裂開。"""
import heapq, numpy as np
def decimate(P, T, W, target, imp=None, minq=.15):
    """P 位置, T (n,3) 頂點, W (n,3) 每個角的 UV 編號, imp 每面的重要度 → 留下的面 (T, W)"""
    P=np.asarray(P,float); n=len(P); F=[tuple(map(int,t)) for t in T]; C=[tuple(map(int,w)) for w in W]; alive=[True]*len(F)
    a,b,c=P[T[:,0]],P[T[:,1]],P[T[:,2]]; N=np.cross(b-a,c-a); A=np.linalg.norm(N,axis=1); N=N/np.maximum(A,1e-12)[:,None]
    d=-(N*a).sum(1); pl=np.c_[N,d]; w=A*(1 if imp is None else imp); K=pl[:,:,None]*pl[:,None,:]*w[:,None,None]
    Q=np.zeros((n,4,4))
    for k in range(3): np.add.at(Q,T[:,k],K)
    vf=[set() for _ in range(n)]
    for i,t in enumerate(F):
        for v in t: vf[v].add(i)
    E={}
    for i,t in enumerate(F):
        for k in range(3):
            u,v=t[k],t[(k+1)%3]; E.setdefault((min(u,v),max(u,v)),[]).append((i,k))
    border=set()
    for (u,v),l in E.items():
        seam=False
        if len(l)==2:
            (i,k),(j,m)=l; m1={F[i][x]:C[i][x] for x in range(3)}; m2={F[j][x]:C[j][x] for x in range(3)}
            seam=m1[u]!=m2[u] or m1[v]!=m2[v]
        if len(l)!=2: border.add(u); border.add(v)
        if len(l)!=2 or seam:
            for i,k in l:
                e=P[v]-P[u]; L=np.linalg.norm(e); m=np.cross(e,N[i]); m/=max(np.linalg.norm(m),1e-12); p=np.r_[m,-m@P[u]]; q=np.outer(p,p)*L*L*(8 if len(l)!=2 else 1.5)*(1 if imp is None else imp[i]); Q[u]+=q; Q[v]+=q
    def cost(v,u): p=np.r_[P[u],1]; return float(p@(Q[v]+Q[u])@p)+1e-9*float(((P[u]-P[v])**2).sum())
    h=[]; ver=[0]*n
    def push(v):
        nb={x for f in vf[v] for x in F[f] if x!=v}
        for u in nb:
            heapq.heappush(h,(cost(v,u),v,u,ver[v],ver[u])); heapq.heappush(h,(cost(u,v),u,v,ver[u],ver[v]))
    for v in range(n):
        for u in {x for f in vf[v] for x in F[f] if x!=v}: h.append((cost(v,u),v,u,0,0))
    heapq.heapify(h); cnt=len(F)
    def ok(v,u):
        sh=[f for f in vf[v] if u in F[f]]
        if not sh: return None
        nv={x for f in vf[v] for x in F[f]}-{v}; nu={x for f in vf[u] for x in F[f]}-{u}
        if len(nv&nu)!=len(sh): return None
        if v in border:
            if u not in border or len(sh)!=1: return None
        mp={}
        for f in sh:
            t=F[f]; cv=C[f][t.index(v)]; cu=C[f][t.index(u)]
            if mp.get(cv,cu)!=cu: return None
            mp[cv]=cu
        for f in vf[v]:
            if f in sh: continue
            t=F[f]; k=t.index(v)
            if C[f][k] not in mp: return None
            x,y=P[t[(k+1)%3]],P[t[(k+2)%3]]; n0=np.cross(x-P[v],y-P[v]); n1=np.cross(x-P[u],y-P[u]); l1=np.linalg.norm(n1)
            if l1<1e-10 or n0@n1<.3*np.linalg.norm(n0)*l1: return None
            e=max(((x-y)**2).sum(),((x-P[u])**2).sum(),((y-P[u])**2).sum())
            if l1/e<minq*.3: return None
        return sh,mp
    while cnt>target and h:
        c0,v,u,a0,b0=heapq.heappop(h)
        if ver[v]!=a0 or ver[u]!=b0 or not vf[v] or not vf[u]: continue
        r=ok(v,u)
        if r is None: continue
        sh,mp=r
        for f in sh:
            for x in F[f]: vf[x].discard(f)
            alive[f]=False; cnt-=1
        for f in list(vf[v]):
            t=list(F[f]); c1=list(C[f]); k=t.index(v); t[k]=u; c1[k]=mp[c1[k]]; F[f]=tuple(t); C[f]=tuple(c1); vf[u].add(f)
        vf[v]=set(); Q[u]+=Q[v]; ver[u]+=1; ver[v]+=1; push(u)
    k=[i for i in range(len(F)) if alive[i]]
    return np.array([F[i] for i in k]),np.array([C[i] for i in k]),np.array(k)
