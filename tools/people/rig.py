"""人體套到遊戲的骨架（render/Human.java 的 Rig）：35 根骨頭、綁定姿勢、權重、比例。"""
from .source import *
import io,base64
from PIL import Image
UP,LO,LEG=.28,.27,.44; HIP=.965; SHX,SHY=.192,.412; K=1.035
CAU={'macrodetails/caucasian-male-young':1,'macrodetails/universal-male-young-averagemuscle-averageweight':1}
P0=shape(CAU)/10; J=joints(P0); H0=J['pelvis.L____tail'][1]
B={b['name']:b for b in BM['bones']}; hd=lambda n:J[B[n]['head']]; tl=lambda n:J[B[n]['tail']]
g=lambda p:np.array(p)*K+np.array([0,HIP-H0*K,0])   # 公尺、臀部放在骨架的高度
# ---------- 骨頭 ----------
BN=['hips','spH','torso','nkH','head']+[a+s for s in 'LR' for a in ('shH','sh','elH','el','tw','tw2','hd','f1','f2','th','hpH','hp','knH','kn','ft')]
BI={n:i for i,n in enumerate(BN)}; NB=len(BN)
def nrm(v): return v/np.linalg.norm(v)
def qmul(a,b): x,y,z,w=a; X,Y,Z,W=b; return np.array([w*X+x*W+y*Z-z*Y,w*Y+y*W+z*X-x*Z,w*Z+z*W+x*Y-y*X,w*W-x*X-y*Y-z*Z])
def qinv(q): return np.array([-q[0],-q[1],-q[2],q[3]])
def qmat(q):
    x,y,z,w=q; return np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
def matq(m):
    w=np.sqrt(max(0,1+m[0,0]+m[1,1]+m[2,2]))/2; x=np.sqrt(max(0,1+m[0,0]-m[1,1]-m[2,2]))/2; y=np.sqrt(max(0,1-m[0,0]+m[1,1]-m[2,2]))/2; z=np.sqrt(max(0,1-m[0,0]-m[1,1]+m[2,2]))/2
    return np.array([np.copysign(x,m[2,1]-m[1,2]),np.copysign(y,m[0,2]-m[2,0]),np.copysign(z,m[1,0]-m[0,1]),w])
def half(q): q=q if q[3]>=0 else -q; h=q+np.array([0,0,0,1.]); return h/np.linalg.norm(h)
def twist(q,k=.5): a=np.arctan2(q[1],q[3]); a=(a+np.pi/2)%np.pi-np.pi/2; return np.array([0,np.sin(a*k),0,np.cos(a*k)])
def down(d): q=np.array([-d[2],0,d[0],1-d[1]]); return q/np.linalg.norm(q)
def arc(a,b): q=np.append(np.cross(a,b),1+a@b); return q/np.linalg.norm(q)
def armq(d,k):   # 上臂方向 d → 轉動：經過斜前外側的方向，和 render/Human.java 的 Ik.upper 一樣
    r=nrm(np.array([k*.7,-.5,.5])); return qmul(arc(r,d),arc(np.array([0,-1.,0]),r))
def rx(a): return np.array([np.sin(a/2),0,0,np.cos(a/2)])
def rz(a): return np.array([0,0,np.sin(a/2),np.cos(a/2)])
def skeleton(pose):
    """pose: 每個關節的四元數（和 Java 的骨架同一套父子關係） → 每根骨頭的 (R, t)"""
    I=np.array([0,0,0,1.]); q=lambda n:pose.get(n,I); W={}
    def add(n,par,loc,quat):
        R,t=W[par] if par else (np.eye(3),np.zeros(3)); W[n]=(R@qmat(quat),t+R@np.array(loc,float))
    add('hips',None,pose.get('pos',(0,HIP,0)),q('hips')); add('spH','hips',(0,.05,0),half(q('torso'))); add('torso','hips',(0,.05,0),q('torso'))
    add('nkH','torso',(0,.52,0),half(q('head'))); add('head','torso',(0,.52,0),q('head'))
    for s,k in (('L',1),('R',-1)):
        add('shH'+s,'torso',(k*SHX,SHY,0),half(q('sh'+s))); add('sh'+s,'torso',(k*SHX,SHY,0),q('sh'+s))
        add('elH'+s,'sh'+s,(0,-UP,0),half(q('el'+s))); add('el'+s,'sh'+s,(0,-UP,0),q('el'+s))
        add('tw'+s,'el'+s,(0,0,0),twist(q('hd'+s),.4)); add('tw2'+s,'el'+s,(0,0,0),twist(q('hd'+s),.8)); add('hd'+s,'el'+s,(0,-LO,0),q('hd'+s))
        add('f1'+s,'hd'+s,F1[s],q('f1'+s)); add('f2'+s,'f1'+s,F2[s],q('f2'+s)); add('th'+s,'hd'+s,TH[s],q('th'+s))
        add('hpH'+s,'hips',(k*.1,0,0),half(q('hp'+s))); add('hp'+s,'hips',(k*.1,0,0),q('hp'+s))
        add('knH'+s,'hp'+s,(0,-LEG,0),half(q('kn'+s))); add('kn'+s,'hp'+s,(0,-LEG,0),q('kn'+s)); add('ft'+s,'kn'+s,(0,-LEG,0),q('ft'+s))
    return W
# 綁定姿勢：方向照 MakeHuman（手臂斜放），長度照遊戲的骨架
F1,F2,TH={},{},{}; bind={}
SRC={}
for s,k in (('L',1),('R',-1)):
    sh,el,wr=hd('upperarm01.'+s),hd('lowerarm01.'+s),hd('wrist.'+s); hp,kn,an=hd('upperleg01.'+s),hd('lowerleg01.'+s),hd('foot.'+s)
    qs=armq(nrm(el-sh),k); qe=qmul(arc(nrm(el-sh),nrm(wr-el)),qs); bind['sh'+s]=qs; bind['el'+s]=qmul(qinv(qs),qe)
    kj={i:hd(f'finger{i}-1.'+s) for i in (2,3,4,5)}; y=-nrm((kj[3]+kj[4])/2-wr); z=kj[2]-kj[5]; z=nrm(z-y*(z@y)); x=np.cross(y,z); R=np.stack([x,y,z],1)
    bind['hd'+s]=qmul(qinv(qe),matq(R)); 
    loc=lambda p:R.T@(p-wr)*K
    F1[s]=loc(sum(kj.values())/4); f2=sum(hd(f'finger{i}-2.'+s) for i in (2,3,4,5))/4; F2[s]=loc(f2)-F1[s]; TH[s]=loc(hd('finger1-2.'+s))
    d=nrm(kn-hp); lz=np.arcsin(d[0]); a=np.arctan2(-d[2],-d[1]); a=-np.arctan2(d[2],-d[1]); q1=qmul(rx(a),rz(lz)); bind['hp'+s]=q1
    d2=nrm(an-kn); v=qmat(q1).T@d2; kk=np.arctan2(-v[2],-v[1]); bind['kn'+s]=rx(kk); bind['ft'+s]=qinv(qmul(q1,rx(kk)))
    SRC.update({'sh'+s:(sh,el,UP),'el'+s:(el,wr,LO),'hp'+s:(hp,kn,LEG),'kn'+s:(kn,an,LEG),'hd'+s:(wr,None,0),'ft'+s:(an,None,0)})
W0=skeleton(bind)
# ---------- 權重 ----------
def bmap(n):
    s=n[-1] if n[-2:] in('.L','.R') else ''; b=n[:-2] if s else n
    if b in('root','pelvis'): return {'hips':1}
    if b=='spine05': return {'spH':.7,'hips':.3}
    if b=='spine04': return {'spH':.5,'torso':.5}
    if b.startswith('spine') or b=='breast' : return {'torso':1}
    if b=='clavicle': return {'torso':1}
    if b=='shoulder01': return {'torso':.55,'shH'+s:.45}
    if b=='upperarm01': return {'shH'+s:.5,'sh'+s:.5}
    if b=='upperarm02': return {'sh'+s:1}
    if b=='lowerarm01': return {'el'+s:1}
    if b=='lowerarm02': return {'tw'+s:1}
    if b=='wrist' or b.startswith('metacarpal') or b=='finger1-1': return {'hd'+s:1}
    if b.startswith('finger1'): return {'th'+s:1}
    if b.startswith('finger'): return {('f1' if b.endswith('-1') else 'f2')+s:1}
    if b=='upperleg01': return {'hpH'+s:.4,'hp'+s:.6}
    if b=='upperleg02': return {'hp'+s:1}
    if b.startswith('lowerleg'): return {'kn'+s:1}
    if b=='foot' or b.startswith('toe'): return {'ft'+s:1}
    if b=='neck01': return {'torso':.6,'nkH':.4}
    if b=='neck02': return {'nkH':.8,'head':.2}
    if b=='neck03': return {'nkH':.35,'head':.65}
    return {'head':1}
names=[b['name'] for b in BM['bones']]; MM=np.zeros((len(names),NB))
for i,n in enumerate(names):
    for k,v in bmap(n).items(): MM[i,BI[k]]=v
WT=np.zeros((len(P0),NB)); o=BA['wOff']
for v in range(len(P0)):
    for j in range(o[v],o[v+1]): WT[v]+=MM[BA['wBone'][j]]*BA['wVal'][j]
WT/=np.maximum(WT.sum(1,keepdims=True),1e-9)
def halves(W):
    W=W.copy()
    for s in 'LR':
        for a,b,h,k in (('sh','el','elH',1),('hp','kn','knH',1),('hips','hp','hpH',.9),('torso','sh','shH',.7)):
            a=a+s if a!='hips' and a!='torso' else a; A,Bb,Hh=BI[a],BI[b+s],BI[h+s]; m=np.minimum(W[:,A],W[:,Bb])*k; W[:,A]-=m; W[:,Bb]-=m; W[:,Hh]+=2*m
    return W
WT=halves(WT)
# 前臂：從手肘到手腕慢慢跟著手轉（el 不轉、tw 轉 0.4、tw2 轉 0.8）
for s in 'LR':
    e,w=hd('lowerarm01.'+s),hd('wrist.'+s); u=np.clip((P0-e)@(w-e)/((w-e)@(w-e))*2,0,2); i=[BI[a+s] for a in('el','tw','tw2')]; m=WT[:,i[0]]+WT[:,i[1]]
    WT[:,i[0]]=m*np.clip(1-u,0,1); WT[:,i[1]]=m*(1-abs(u-1)); WT[:,i[2]]=m*np.clip(u-1,0,1)
# ---------- 套到遊戲的骨架（每根骨頭平移、沿軸伸縮，沒有轉動） ----------
def warp(P,W):
    out=np.zeros_like(P); 
    for n in BN:
        i=BI[n]; w=W[:,i]
        if not w.any(): continue
        base={'shH':'sh','elH':'el','tw':'el','tw2':'el','hpH':'hp','knH':'kn','f1':'hd','f2':'hd','th':'hd'}.get(n[:-1],n[:-1])+n[-1] if n[-1] in 'LR' and n not in('hips',) else n
        if base in SRC:
            a,b,L=SRC[base]; X=(P-a)*K
            if b is not None: d=nrm(b-a); X=X+np.outer(X@d,d)*(L/(np.linalg.norm(b-a)*K)-1)
            Y=X+W0[base][1]
        else:
            Y=g(P)
            if n in('torso','nkH','spH'): Y=Y.copy(); t=np.clip((Y[:,1]-1.0)/.45,0,1); Y[:,1]+=.012*t*t*(3-2*t)
            if n=='torso': # 手臂放下時肩膀比斜舉時低：從脖子旁邊往外慢慢降到肩關節的高度
                u=np.clip((np.abs(Y[:,0])-.035)/.16,0,1); v=np.clip((Y[:,1]-1.22)/.2,0,1); Y[:,1]-=.033*u*u*(3-2*u)*v*v*(3-2*v)
            if n=='head': Y=Y+np.array([0,.012,0])
        out+=w[:,None]*Y
    return out
