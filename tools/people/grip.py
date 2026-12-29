"""第一人稱的手：左手戴手套握住方向盤的握把，連著袖子（右手在遊戲裡左右相反）。
座標同方向盤（render/Wheel.java）：x 往左、y 往上、z 往車頭；公尺。手指由 MakeHuman 的骨架逐節彎到碰到握把為止。"""
from .mesh import *
# 握把的中心線與半徑（同 Wheel.rim）、中立時的手肘
BAR=np.array([(.094,.058,-.001),(.119,.064,-.001),(.138,.046,0),(.144,.012,0),(.144,-.022,0),(.137,-.056,0),(.117,-.076,-.001),(.090,-.070,-.001)]); BR=.0165
ELB=np.array([.215,-.165,-.300]); THICK=.0014
rod=lambda a,t:(lambda K:np.eye(3)+np.sin(t)*K+(1-np.cos(t))*K@K)(np.array([[0,-a[2],a[1]],[a[2],0,-a[0]],[-a[1],a[0],0]]))
def seg(p,a,b): d=b-a; t=np.clip(((p-a)@d)/(d@d),0,1); return np.linalg.norm(p-a-np.multiply.outer(t,d),axis=-1)
def bar(p): return np.min([seg(p,a,b) for a,b in zip(BAR[:-1],BAR[1:])],0)
def aim(d,up): d=nrm(d); up=nrm(up-d*(up@d)); return d,up
# ---------- 手的骨架（公尺、手腕在原點、手的方向轉成 z、食指那側是 y、掌心朝 -x） ----------
JN={n:hd(n+'.L')*K for n in('wrist',*[f'finger{i}-{k}' for i in range(1,6) for k in(1,2,3)],'lowerarm01')}
JE={i:tl(f'finger{i}-3.L')*K for i in range(1,6)}
WR=JN['wrist'].copy(); kn=(JN['finger3-1']+JN['finger4-1'])/2
def frame(d,up): z,y=aim(d,up); return np.stack([np.cross(y,z),y,z])
A0=frame(kn-WR,JN['finger2-1']-JN['finger5-1'])
HK=.92                                                 # 手的大小（手腕到中指尖 19.5 公分，原本的人體偏大）
loc=lambda p:(np.asarray(p)-WR)@A0.T*HK
J0={k:loc(v) for k,v in JN.items()}; E0={k:loc(v) for k,v in JE.items()}
# ---------- 握住 ----------
FR={2:.0087,3:.0090,4:.0085,5:.0076,1:.0100}          # 手指的半徑
def place(dirz,upy): z,y=aim(np.array(dirz,float),np.array(upy,float)); return np.stack([np.cross(y,z),y,z],1)
def fit_(f,x,n):
    """Nelder–Mead：不需要導數的最小化 → (x, f(x))"""
    x=np.asarray(x,float); s=np.vstack([x,x+np.eye(len(x))*.25]); v=np.array([f(q) for q in s])
    for _ in range(n):
        o=np.argsort(v); s,v=s[o],v[o]
        if np.ptp(s,0).max()<1e-4: break
        c=s[:-1].mean(0); r=2*c-s[-1]; a=f(r)
        if a<v[0]: e=3*c-2*s[-1]; b=f(e); s[-1],v[-1]=(e,b) if b<a else (r,a)
        elif a<v[-2]: s[-1],v[-1]=r,a
        else:
            k=(c+r)/2 if a<v[-1] else (c+s[-1])/2; b=f(k)
            if b<min(a,v[-1]): s[-1],v[-1]=k,b
            else: s[1:]=(s[1:]+s[0])/2; v[1:]=[f(q) for q in s[1:]]
    return s[np.argmin(v)],v.min()
PAD=.0310                                              # 換檔撥片的背面（z），食指搭在上面
def finger(R,o,i,prior,spread=0):
    """三節的角度：貼著握把（食指第二、三節貼著撥片）、不穿過去、姿勢自然 → 三節的轉動（手的座標）、角度、指尖"""
    p=[J0[f'finger{i}-{k}'] for k in(1,2,3)]+[E0[i]]; need=BR+FR[i]+THICK; S0=rod(np.array([1.,0,0]),np.radians(spread))
    ax=nrm(np.cross(nrm(p[3]-p[0]),np.array([-1.,0,0]))); s=np.linspace(.1,1,8)[:,None]
    def fk(a):
        C=S0; q=p[0]; r=[]; w=[q]
        for k in range(3): C=C@rod(ax,a[k]); r.append((C,q)); q=q+C@(p[k+1]-p[k]); w.append(q)
        return r,w
    def cost(a):
        w=[v@R.T+o for v in fk(a)[1]]; c=0
        for k in range(3):
            x=w[k]+(w[k+1]-w[k])*s; m=bar(x).min(); c+=(max(0,need-m)/.0008)**2
            if i==2:
                if k: z=x[-1,2]-PAD-FR[i]-THICK; c+=(z/(.003 if z>0 else .0008))**2
            elif k: c+=((bar(x[4:]).mean()-need)/.004)**2
        return c+sum(((np.degrees(a[k])-prior[k])/18)**2 for k in range(3))+20*max(0,-a[1])**2+20*max(0,-a[2])**2
    b=min((fit_(cost,np.radians(np.array(prior)*f),900) for f in(.7,1,1.2)),key=lambda r:r[1]); r,w=fk(b[0])
    return r,np.degrees(b[0]),w[3],b[1]
def thumb(R,o,tip,face):
    """拇指：根部（外展、對掌、旋轉）、中節、末節；末端搭在 tip、指腹朝 face，骨頭不穿過握把"""
    p=[J0[f'finger1-{k}'] for k in(1,2,3)]+[E0[1]]; d=[nrm(p[k+1]-p[k]) for k in range(3)]; fl=nrm(np.cross(d[1],np.array([-.55,-.83,0.]))); ab=nrm(np.cross(d[0],fl)); pd=nrm(np.cross(fl,d[2])); s=np.linspace(0,1,8)[:,None]
    def fk(x):
        C=rod(ab,x[0])@rod(fl,x[1])@rod(d[0],x[2]); q=p[0]; r=[(C,q)]; w=[q]; q=q+C@(p[1]-p[0]); w.append(q)
        for k in(1,2): C=C@rod(fl,x[k+2]); r.append((C,q)); q=q+C@(p[k+1]-p[k]); w.append(q)
        return r,w
    def cost(x):
        r,q=fk(x); w=[v@R.T+o for v in q]; c=(np.linalg.norm(w[3]-tip)/.004)**2
        for k in(0,1,2): c+=(max(0,BR+FR[1]+THICK-bar(w[k]+(w[k+1]-w[k])*s).min())/.001)**2
        c+=5*(1-(R@(r[2][0]@pd))@nrm(np.array(face,float)))
        lim=[(-.6,.7),(-.6,.7),(-.5,.5),(-.15,.9),(-.25,1.1)]; c+=sum(200*(max(0,a-v)**2+max(0,v-b)**2) for v,(a,b) in zip(x,lim))
        return c+sum(k*v*v for k,v in zip((1,1,2,1.2,7),x))
    g=np.random.default_rng(1); b=min((fit_(cost,g.normal(size=5)*.25,2500) for _ in range(8)),key=lambda r:r[1]); return fk(b[0])[0],b[0],b[1],[v@R.T+o for v in fk(b[0])[1]]

# ---------- 握姿（用上面的函式最佳化出來的）：掌心離握把、沿手往前、方向、仰角、傾斜、高度 ----------
GRIP=(31.31,-26.17,-23.32,16.96,-11.14,-14.42); PR={2:(35,45,25),3:(50,75,40),4:(55,75,40),5:(55,70,40)}; TIP=np.array([.112,.046,-.031])
def hold(p=GRIP):
    dep,back,phi,pit,roll,dy=p; ph,pt,r=np.radians([phi,pit,roll]); R=place([np.sin(ph)*np.cos(pt),np.sin(pt),np.cos(ph)*np.cos(pt)],[-np.sin(r),np.cos(r),0])
    g0=(J0['finger3-1']+J0['finger4-1'])/2+np.array([-dep/1000,0,back/1000]); return R,np.array([.1435,dy/1000,0])-R@g0
def quads(F):
    """一個四邊形分成四個（線性）→ 混合用的 (父頂點, 權重)、新的面"""
    e=np.sort(np.concatenate([F[:,[k,(k+1)%4]] for k in range(4)]),1); u,inv=np.unique(e,axis=0,return_inverse=True); inv=np.ravel(inv); n=F.max()+1; m=len(F); E_=n+inv.reshape(4,m); c=n+len(u)+np.arange(m)
    up=lambda V:np.concatenate([V[:n],V[u].mean(1),V[F].mean(1)]); return up,np.concatenate([np.stack([F[:,k],E_[k],c,E_[(k+3)%4]],1) for k in range(4)])
BONES=[(f'finger{i}-{k}',i,k-1) for i in(1,2,3,4,5) for k in(1,2,3)]
ENDS={(i,k):(J0[f'finger{i}-{k+1}'],J0[f'finger{i}-{k+2}'] if k<2 else E0[i]) for i in(1,2,3,4,5) for k in(0,1,2)}
def near(p):
    """每個點最近的手指骨頭：(第幾指, 沿手指的位置（節）, 離骨頭多遠, 垂直的方向)；1 是拇指"""
    b=np.full(p.shape[:-1],9.); fi=np.zeros(b.shape,int); s=np.zeros(b.shape); d=np.zeros(p.shape)
    for (i,k),(a,c) in ENDS.items():
        v=c-a; t=((p-a)@v)/(v@v); t=np.clip(t,-.25 if k==0 else 0,1.25 if k==2 else 1); q=p-a-t[...,None]*v; l=np.linalg.norm(q,axis=-1); m=l<b
        b=np.where(m,l,b); fi=np.where(m,i,fi); s=np.where(m,k+t,s); d=np.where(m[...,None],q,d)
    return fi,s,b,d
SL=1.18; NU,NV=44,30; CUFF=.026          # 袖子：長度（手腕到手肘的倍數）、格數、袖口離手腕多遠
def grip_mesh():
    R,o=hold(); pose={}
    for i in(2,3,4,5): pose[i]=finger(R,o,i,PR[i])[0]
    pose[1]=thumb(R,o,TIP,(0,-.5,1))[0]
    e,w=JN['lowerarm01'],WR; t=(P0[:13380]*K-e)@(w-e)/((w-e)@(w-e)); m=(t[FA].min(1)>.86)&(cen[:,0]>.3); F,Fu=FA[m],FU[m]
    vi,F=np.unique(F,return_inverse=True); F=F.reshape(-1,4); ui,Fu=np.unique(Fu,return_inverse=True); Fu=Fu.reshape(-1,4); X=loc(P0[vi]*K); uv=UV[ui]
    # 權重：每一節手指
    W=np.zeros((len(vi),16)); names=[b['name'] for b in BM['bones']]; off=BA['wOff']; ix={f'finger{i}-{k}.L':1+(i-1)*3+k-1 for i in range(1,6) for k in(1,2,3)}
    for a,v in enumerate(vi):
        for j in range(off[v],off[v+1]): W[a,ix.get(names[BA['wBone'][j]],0)]+=BA['wVal'][j]
    W/=W.sum(1,keepdims=True)
    up,F=quads(F); uu,Fu=quads(Fu); X=up(X); W=up(W); uv=uu(uv); T,Tu=tris(F),tris(Fu)
    # 手套：指甲、關節的細節抹平，再往外長一層布
    X=smooth(X,T,2,.45); fi,s,_,dv=near(X); tip=np.clip((s-2.2)/.5,0,1); X=smooth(X,T,6,.5*tip); N=normals(X,T)
    # 關節鼓、指節中段收、指背比指腹平：戴了手套還看得出一節一節
    k_=(dv[:,0]>0)*np.clip(dv[:,0]/.007,0,1); jt=np.exp(-((s-1)/.17)**2)+.75*np.exp(-((s-2)/.17)**2); md=np.exp(-((s-.5)/.22)**2)*(fi>1)+np.exp(-((s-1.5)/.2)**2); on=(s>.05)
    jt=np.where(fi==1,np.exp(-((s-1)/.22)**2)*1.2+np.exp(-((s-2)/.2)**2),jt); X=X+N*(.0017+.0008*tip+on*(.0013*jt*(.45+.55*np.where(fi==1,1,k_))-.0007*md))[:,None]; X=smooth(X,T,1,.4) 
    rest=X.copy(); r=np.hypot(X[:,0],X[:,1]); k=S(-.002,-.016,X[:,2]); f=np.minimum(1,(.0262-.002*k)/np.maximum(r,1e-6)); X[:,:2]*=(1+(f-1)*k)[:,None]
    Y=W[:,:1]*X
    for i in pose:
        for k,(C,q) in enumerate(pose[i]):
            p=ENDS[i,k][0]; Y+=W[:,[1+(i-1)*3+k]]*((X-p)@C.T+q)
    Y=smooth(Y,T,3,.45); X=Y@R.T+o
    # 壓在握把上的地方推到表面外
    for _ in range(3):
        d=bar(X); hit=d<BR+.0002
        if not hit.any(): break
        D=np.stack([X-(a+np.clip(((X-a)@(c-a))/((c-a)@(c-a)),0,1)[:,None]*(c-a)) for a,c in zip(BAR[:-1],BAR[1:])]); j=np.linalg.norm(D,axis=2).argmin(0); D=D[j,np.arange(len(X))]; X=np.where(hit[:,None],X+D*((BR+.0003)/np.maximum(d,1e-6)-1)[:,None],X)
    fore=np.clip((-rest[:,2]+.012)/.034,0,1); fore=fore*fore*(3-2*fore); fw=lambda i:W[:,1+(i-1)*3:4+(i-1)*3].sum(1)
    B_=np.stack([np.ones(len(X))-fore-fw(1)-fw(2),fore,fw(2),fw(1)],1); B_=np.clip(B_,0,1); B_/=B_.sum(1,keepdims=True)
    lo,hi=np.array([.5702,.0110]),np.array([.7632,.1965]); isl=uv[:,1]>.5; q=(uv-lo)/(hi-lo).max()*.70+[.004,.004]; z=(uv-[.729,.798])/.060; q=np.where(isl[:,None],z*[.17,.17]+[.02,.52],q)
    return X,rest,B_,T,Tu,q,R,o,pose
def capsules(R,o,pose):
    c=[(a,b,BR) for a,b in zip(BAR[:-1],BAR[1:])]
    for i in pose:
        for k,(C,q) in enumerate(pose[i]): a=R@q+o; c.append((a,a+R@C@(ENDS[i,k][1]-ENDS[i,k][0])*(.72 if k==2 else 1),FR[i]*.82))
    c+=[(R@(J0['finger%d-1'%i]*.35)+o,R@(J0['finger%d-1'%i]*.88)+o,.011) for i in(2,3,4,5)]
    c+=[(np.array([-.09,y,0]),np.array([.096,y,0]),.0115) for y in np.arange(-.062,.056,.019)]; return c
def shade(X,N,caps,rays=96,far=.045):
    """環境光遮蔽：往外的方向有多少碰到手指、手掌或方向盤（都當成膠囊）"""
    g=np.random.default_rng(4).normal(size=(rays,3)); g/=np.linalg.norm(g,axis=1,keepdims=True); s=0; t=0; st=np.linspace(.004,far,9)
    for d in g:
        c=N@d; w=np.clip(c,0,1)
        if not (w>0).any(): continue
        h=np.zeros(len(X))
        for u in st: p=X+N*.0025+d*u; dd=np.min([seg(p,a,b)-r for a,b,r in caps],0); h=np.maximum(h,np.where(dd<0,1-u/far*.6,0))
        s+=w*(1-h); t+=w
    return s/t
def sleeve(o):
    """袖子：從手腕往手肘（−z 方向，手腕在原點、單位公尺），袖口收緊，手肘那頭寬鬆；皺褶一半做在網格、細的在法線貼圖"""
    L=np.linalg.norm(o-ELB); u,v=np.meshgrid(np.linspace(0,1,NU+1),np.linspace(0,1,NV+1),indexing='ij'); return tube(u,v,L),L
def crease(u,v):
    """皺褶的高度（公尺）：繞著手臂、斜著走、長短不一，靠近袖口與手肘最多"""
    a=v*2*np.pi; c=np.stack([np.cos(a)*1.3,np.sin(a)*1.3],-1); P=lambda f,w,k:noise(np.concatenate([c*w+k,(u*f+.22*np.sin(a+k)*f*.12+k)[...,None]],-1))
    r=lambda n:1-np.abs(2*n-1); e=.45+.75*np.exp(-((u-.10)/.09)**2)+.55*S(.45,.95,u)
    return ((r(P(27,.55,3.))**2.2-.35)*.0036+(r(P(58,.9,9.))**2-.35)*.0015)*e*S(.045,.10,u)
def tube(u,v,L):
    a=v*2*np.pi; z=-CUFF*.55-u*(L*SL-CUFF*.55); r=.0318+.0185*S(.02,.62,u)-.0012*S(.03,0,u)+.0016*np.exp(-((u-.085)/.03)**2); r=r+crease(u,v); fl=1-.10*S(.5,0,u)
    return np.stack([np.cos(a)*r*fl,np.sin(a)*r,z],-1)

PX=1024; SU,SV=(.722,.996),(.006,.994)      # 貼圖大小；袖子在貼圖裡的位置（橫 = 繞手臂、直 = 沿手臂）
def sleeve_mesh(o):
    s,L=sleeve(o); z,y=aim(o-ELB,np.array([0,1.,0])); Rf=np.stack([np.cross(y,z),y,z],1); n=NV+1; i=np.arange((NU+1)*n).reshape(NU+1,n)
    a,b,c,d=i[:-1,:-1].ravel(),i[1:,:-1].ravel(),i[1:,1:].ravel(),i[:-1,1:].ravel(); U=np.concatenate([np.stack([a,b,c],1),np.stack([a,c,d],1)]); T=np.where(U%n==NV,U-NV,U)
    u,v=np.divmod(np.arange((NU+1)*n),n); u,v=u/NU,v/NV; uv=np.stack([SU[0]+v*(SU[1]-SU[0]),SV[1]-u*(SV[1]-SV[0])],1); X=s.reshape(-1,3); N=normals(X,T); return X@Rf.T+o,N@Rf.T,T,U,uv,np.stack([u,v],1),Rf,L
def slope(H,P,mk):
    """高度（公尺）→ 切線空間的法線；P = 每個像素的位置，用來換算一個像素多長"""
    g=lambda a,ax:(np.roll(a,-1,ax)-np.roll(a,1,ax))/2; k=mk&np.roll(mk,1,0)&np.roll(mk,-1,0)&np.roll(mk,1,1)&np.roll(mk,-1,1); l=lambda ax:np.clip(np.linalg.norm(g(P,ax),axis=-1),1e-4,2e-3)
    x=-g(H,1)/l(1)*k; y=g(H,0)/l(0)*k; n=np.stack([np.clip(x,-1.2,1.2),np.clip(y,-1.2,1.2),np.ones_like(x)],-1); return n/np.linalg.norm(n,axis=-1,keepdims=True)
def palm_(p,n,T):
    """每個頂點離掌面（麂皮）的邊界多遠：> 0 是掌面；在網格上抹平，虎口那裡才不會碎成一塊一塊"""
    fi,s,dist,_=near(p); th=fi==1; e=nrm(J0['finger1-3']-J0['finger1-2']); fl=nrm(np.cross(e,np.array([-.55,-.83,0.]))); pad=nrm(np.cross(fl,nrm(E0[1]-J0['finger1-3'])))
    back=np.where(th,n[:,0]+(-n@pad-n[:,0])*S(.6,1.3,s),n[:,0]); wf=S(.0,.55,s)*S(.020,.014,dist); v=wf*(np.where(th,.02,-.10)-back)+(1-wf)*np.minimum(-.42-back,(p[:,2]-.030)*40); return smooth(np.clip(v,-1,1)[:,None],T,16,.5)[:,0]
def grip_tex(T,Tu,q,rest,ao,N0,X,sT,sU,suv,sq,sX,L):
    im,mk=raster(T,Tu,q,PX,np.c_[rest,N0,ao,X,palm_(rest,N0,T)]); p,n,oc,near_,pal=im[...,:3],im[...,3:6],im[...,6],im[...,7:10],im[...,10]; n=n/np.maximum(np.linalg.norm(n,axis=-1,keepdims=True),1e-6)
    H=np.zeros((PX,PX)); acc,dark,white=[np.zeros((PX,PX)) for _ in range(3)]; sh=np.ones((PX,PX)); w=np.where(mk); p,n,pal=p[w],n[w],pal[w]; px=.00035; st=lambda v:np.clip(v/px+.5,0,1); band=lambda v,a,b:st(v-a)*st(b-v)
    fi,s,dist,d=near(p); x,y,z=p.T; ln=np.array([0]+[np.linalg.norm(E0[i]-J0[f'finger{i}-1'])/3 for i in range(1,6)])[fi]; th=fi==1
    e=nrm(J0['finger1-3']-J0['finger1-2']); fl=nrm(np.cross(e,np.array([-.55,-.83,0.]))); pad=nrm(np.cross(fl,nrm(E0[1]-J0['finger1-3']))); back=np.where(th&(s>.9),-n@pad,n[:,0]); fing=(s>.0)&(dist<.016)
    h=np.zeros(len(p)); A_,D_,W_=[np.zeros(len(p)) for _ in range(3)]
    # 掌面：深色止滑布，邊緣是車縫線
    touch=bar(near_[w])-BR; D_=np.clip((.0085-touch)/.0008+.5,0,1)*(back<.35)
    # 掌面的麂皮：手指與拇指的腹側、掌根；和手背之間一道滾邊
    gr=st(pal*.010); pipe=np.exp(-((pal*.010)/.00075)**2)*(1-D_); h+=.0007*pipe-.0003*gr+.00012*gr*(noise(p*1500)-.5)
    # 指尖的車縫：繞過指尖的一圈
    tp=np.exp(-(((s-2.30)*ln)/.0006)**2)*fing*(back>-.12); h-=.0005*tp
    lim=-.30; sew=np.maximum(np.exp(-((touch-.0085)/.0007)**2)*(back<.35),np.exp(-((back-lim)/.05)**2)*~fing*(z>.022)); h-=.00045*sew; along=np.where(fing,s*ln,z); D_=np.maximum(D_,0); W_=1-D_
    dash=np.exp(-((touch-.0105)/.0005)**2)*(back<.4)*(np.sin(along*2*np.pi/.0042)>-.2); h+=.0002*dash; seam_=dash
    h+=.00022*D_*np.sin((x+z)*2*np.pi/.0034)*np.sin((y-z)*2*np.pi/.0034)
    # 手背：主色的一片（V 形），指背的防護片
    sd=np.minimum(np.minimum(z-(.034+.35*np.abs(y-.002)),(.098-.10*np.abs(y-.004))-z),(back-.35)*.02); pan=st(sd)*~(fing&(s>.05)|(th)); h+=.0006*np.clip(sd/.0014,0,1)*pan-.0003*np.exp(-(sd/.0006)**2)*(~th)
    q1=np.where(th,s-1.62,s-.55); hl=np.where(th,.20,.24); sp=np.minimum((hl-np.abs(q1))*ln,(back-.62)*.014); kn=st(sp)*fing; h+=.0011*np.clip(sp/.0016,0,1)**.7*kn
    base=np.maximum(pan,kn); W_*=1-base
    # 關節的皺紋：指背三道、指腹兩道
    for j in(1,2):
        t=(s-j)*ln; h+=fing*np.exp(-(t/.0052)**2)*(.00042*np.cos(t*2*np.pi/.0033)*np.clip(back+.2,0,1)-.0006*np.exp(-(t/.0012)**2)*np.clip(-back+.2,0,1))
    # 布的皺褶：手腕、虎口
    rg=lambda f,k:1-np.abs(2*noise(p*np.array([1,1,1.])*f+k)-1); wr_=np.exp(-((z-.030)/.017)**2)+.8*np.exp(-(((p-J0['finger1-2'])**2).sum(1))/.022**2); h+=.0012*(rg(np.array([55,55,170]),3.)**2-.35)*wr_*(1-base)+.0005*(rg(np.array([70,70,70]),8.)**2-.35)*(1-base)*(1-.6*fing)
    # 手腕的束帶：第二色，手背側有一片魔鬼氈
    zz=z+.05*0-.10*x; bd=band(zz,.000,.0165); W_*=st(zz-.016); A_=np.maximum(A_,bd); h+=.0011*np.clip(np.minimum(zz-.0,.0165-zz)/.0010,0,1)*bd+.0002*bd*np.cos(zz*2*np.pi/.0027); tab=bd*band(y,-.012,.016)*(n[:,0]>.2); h+=.0010*np.clip(np.minimum(y+.012,.016-y)/.001,0,1)*tab
    A_*=1-.0*tab; D_=np.where(tab*band(y,-.0085,.0125)*band(zz,.0025,.0140)>.5,1,D_*(1-bd)); A_=A_*(1-D_); W_*=1-np.clip(bd,0,1)
    pip=np.exp(-((zz-.0185)/.0009)**2); D_=np.maximum(D_,pip*(zz>.016)); W_*=1-D_
    H[w]=h; acc[w]=A_; dark[w]=D_; white[w]=np.clip(W_,0,1); P=im[...,:3].copy()
    knit=np.zeros((PX,PX)); knit[w]=(noise(p*np.array([900,900,500.]))-.5)*.05+(noise(p*60+5)-.5)*.10; sh=1+knit; sh[w]-=.16*seam_*(1-D_); sh[w]*=(1-.74*gr*(1-D_))*(1-.30*tp); sh[w]*=.94; sh[mk]*=(.34+.70*np.clip(oc[mk],0,1)**.8)
    # 袖子
    S_,sm=raster(sT*0+sU,sU,suv,PX,np.c_[sq,sX,crease(sq[:,0],sq[:,1])]); u,v=S_[...,0],S_[...,1]; full=crease(u,v); a=v*2*np.pi; du=u*L*SL
    hs=(full-S_[...,5])*1.0+.00035*(noise(np.stack([np.cos(a)*9,np.sin(a)*9,du*260],-1))-.5); cf=st(.021-du); hs+=cf*.0008*np.cos(a*46)-.0009*np.exp(-((du-.0215)/.0010)**2)+.0007*band(du,.0235,.030)
    da=np.abs((a-1.15+np.pi)%(2*np.pi)-np.pi)*.042; stripe=band(da,-1,.0105)*(1-cf); ed=band(da,.0132,.0152)*(1-cf); hs-=.0004*(np.exp(-((da-.0118)/.0007)**2)+np.exp(-((da-.0166)/.0007)**2))*(1-cf)
    H=np.where(sm,hs,H); P=np.where(sm[...,None],S_[...,2:5],P); acc=np.where(sm,stripe+band(du,.0235,.030)*(1-stripe),acc); dark=np.where(sm,cf,dark); white=np.where(sm,ed*(1-cf),white)
    wide=lambda F_,m,r:blur(F_*m,r)/np.maximum(blur(m.astype(float),r),1e-3); f2=np.where(sm,full,0); ss=1+np.clip((f2-wide(f2,sm,16))*150,-.30,.14); ss*=1-.35*np.exp(-du/.006)*0; sh=np.where(sm,ss*(1+(noise(np.stack([u*90,v*90,u*0],-1))-.5)*.08),sh)
    both=mk|sm; fine=wide(H,both,1); sh*=1+np.clip((fine-wide(H,both,6))*420*np.where(sm,.5,1),-.30,.16)
    nm=slope(fine,P,both)*.5+.5; C=srgb(np.clip(sh*.5,0,1)); C=np.repeat(C[...,None],3,2); C,_=dilate(C,both,8); M,_=dilate(np.stack([acc,dark,white*(1-dark)*(1-acc)],-1),both,8); nm,k=dilate(nm,both,8); nm[~k]=(.5,.5,1); return C,M,nm
def build():
    """→ 輸出 G26P.grip：v／i／r 同其他網格（骨頭 = 手、前臂、食指、拇指），joint = 手腕、手肘、食指與拇指的關節與轉軸"""
    X,rest,B_,T,Tu,q,R,o,pose=grip_mesh(); N=normals(X,T); ao=shade(X,N,capsules(R,o,pose)); N0=normals(rest,T); m=Mesh()
    imp=np.where(near(rest[T].mean(1))[1]>.2,1.6,1); m.add('hand',X,N,B_,lods(X,T,Tu,(4200,1500,1500),imp),q,0)
    sX,sN,sT,sU,suv,sq,Rf,L=sleeve_mesh(o); Bs=np.tile([0,1.,0,0],(len(sX),1)); m.add('sleeve',sX,sN,Bs,lods(sX,sT,sU,(1700,620,620)),suv,0)
    C,K_,nm=grip_tex(T,Tu,q,rest,ao,N0,X,sT,sU,suv,sq,sX,L); C2,q2=pose[2][0]; C1,q1=pose[1][0]; r=lambda a:[round(float(x),5) for x in np.ravel(a)]
    ax=lambda C,i:nrm(R@C@nrm(np.cross(nrm(E0[i]-ENDS[i,0][0]),np.array([-1.,0,0])))); return m,C,K_,nm,{'wrist':r(o),'elbow':r(ELB),'fi':r(R@q2+o),'fx':r(ax(C2,2)),'ti':r(R@q1+o),'tx':r(nrm(R@C1@nrm(np.cross(J0['finger1-2']-J0['finger1-1'],np.array([-.55,-.83,0.])))))}
