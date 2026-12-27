"""賽車服（車隊色、第二色、深色的分區遮罩）與頒獎人員的西裝。"""
from .mesh import *
# ================= 賽車服 =================
def suit_mesh():
    X,W,T,U,uv=proxy('outfit_male_casualsuit01'); N=normals(X,T); Ns=normals(smooth(X,T,25,.5),T)
    for s in 'LR': # 衣袖不要跟著手腕轉、褲管蓋在鞋子外面
        for a,b in (('hd','tw2'),('th','tw2'),('f1','tw2'),('f2','tw2')): W[:,BI[b+s]]+=W[:,BI[a+s]]; W[:,BI[a+s]]=0
        W[:,BI['kn'+s]]+=W[:,BI['ft'+s]]*.75; W[:,BI['ft'+s]]*=.25
    W[:,BI['torso']]+=W[:,BI['head']]+W[:,BI['nkH']]*.5; W[:,BI['head']]=0; W[:,BI['nkH']]*=.5
    # 褲管收窄一點
    for s,k in(('L',1),('R',-1)):
        t,r,L=limb(X,s,'kn','ft'); m=(X[:,0]*k>.02)&(X[:,1]<.62); X[m]-=r[m]*(.16*S(.62,.30,X[m,1]))[:,None]
    X,W,N,Ns,T,U,uv=collar(X,W,N,Ns,T,U,uv)
    imp=1+2.*(X[T].mean(1)[:,1]>1.38)
    legs=((X[:,1]<1.03)&(W[:,[BI[a+s] for s in 'LR' for a in('sh','el','tw','tw2','elH','shH')]].sum(1)<.3)).astype('u1')
    return X,W,N,Ns,T,U,uv,legs,imp
def near_uv(X,T,U,uv,p):
    v=np.argmin(((X-np.array(p))**2).sum(1)); return uv[U[T==v][0]]
def collar(X,W,N,Ns,T,U,uv):
    """補上前襟的 V 形開口，加一圈立領"""
    a,b=[8033,8030,8031,8032,8034,8035,8036],[408,8038,8039,8040,8041,8042,8043]; n0=len(X); n=7
    A,Bb=X[a],X[b]; mid=(A+Bb)/2+np.array([0,0,.012])*np.sin(np.linspace(np.pi*.5,np.pi,n))[:,None]; g=np.concatenate([A,mid,Bb])+np.array([0,0,-.001]); q=[]
    for i in range(n-1):
        for j in(0,n): q+=[[j+i,j+i+1,j+n+i+1],[j+i,j+n+i+1,j+n+i]]
    fT=np.array(q)+n0; gn=normals(np.concatenate([X,g]),fT)[n0:]; 
    if gn[:,2].mean()<0: fT=fT[:,::-1]; gn=-gn
    # 立領：跟著脖子的斷面
    seg=28; th=np.arange(seg)/seg*2*np.pi; P=X0; Tn=tris(FA[headm]); c=np.array([0,.0]); rows=[]
    pts=P[np.unique(Tn)]; pts=pts[(pts[:,1]>1.49)&(pts[:,1]<1.62)&(abs(pts[:,0])<.09)]
    def rad(y,t):
        cz=-.012; d=np.array([np.sin(t),np.cos(t)]); q=pts[abs(pts[:,1]-y)<.03]; v=np.c_[q[:,0],q[:,2]-cz]; r=np.linalg.norm(v,axis=1); w=np.exp(-((1-(v@d)/r)/.06)); return (r*w).sum()/w.sum()
    for dy,off in((-.030,.018),(.0,.016),(.026,.014),(.029,.011),(.016,.006)):
        R_=[]
        for t in th:
            y=1.538-.020*np.cos(t)+dy; r=min(rad(y,t),.085)+off; R_.append([np.sin(t)*r,y,-.012+np.cos(t)*r])
        rows.append(R_)
    rg=np.array(rows).reshape(-1,3); q=[]; m=n0+len(g)
    for k in range(4):
        for i in range(seg): i2=(i+1)%seg; a0,a1,b0,b1=k*seg+i,k*seg+i2,(k+1)*seg+i,(k+1)*seg+i2; q+=[[a0,a1,b1],[a0,b1,b0]] if np.cos(th[i])>-.2 else []
    rT=np.array(q)+m; Xn=np.concatenate([X,g,rg]); rn=normals(Xn,rT)[m:]
    if (rn[:seg,2]*np.cos(th)).mean()<0: rT=rT[:,::-1]; rn=-rn
    wg=np.zeros((len(g)+len(rg),NB)); wg[:len(g),BI['torso']]=1; wg[len(g):,BI['torso']]=.55; wg[len(g):,BI['nkH']]=.45
    # 整片同一個顏色：貼圖座標集中在一小塊，但要有變化，法線貼圖才算得出方向
    u1=near_uv(X,T,U,uv,[.10,1.47,.09])+(g[:,:2]-g[:,:2].mean(0))*.004; u2=near_uv(X,T,U,uv,[.12,1.062,.09])+np.c_[rg[:,0],rg[:,1]-rg[:,1].mean()]*.004; nu=len(uv)
    nn=np.concatenate([gn,rn])
    return Xn,np.concatenate([W,wg]),np.concatenate([N,nn]),np.concatenate([Ns,nn]),np.concatenate([T,fT,rT]),np.concatenate([U,fT-n0+nu,rT-n0+nu]),np.concatenate([uv,u1,u2])
def folds(p,mk):
    """布料的皺褶（公尺，凸起為正）：只在會擠出皺褶的地方（手肘、膝後、腳踝、腋下、胯部、腰帶上下），其他地方只有大而淺的起伏。
    依綁定姿勢的立體位置計算，跨過貼圖的接縫也連得起來。"""
    sz=p.shape[:2]; q=p.reshape(-1,3); x,y,z=q.T; ax=np.abs(x); H=np.zeros(len(q)); tau=2*np.pi
    n1=noise(q*11)-.5; n2=noise(q*7+5)-.5; am=np.clip(.55+1.5*n2,.15,1.2)
    ridge=lambda f:(.5+.5*np.cos(f))**1.6
    H+=.0034*(noise(q*8+9)-.5)+.0014*(noise(q*17+3)-.5)
    gau=lambda v,s:np.exp(-(v/s)**2)
    for s,k in(('L',1),('R',-1)):
        side=x*k>0
        t1,r1,L1=limb(q,s,'sh','el'); t2,r2,L2=limb(q,s,'el','hd'); d=np.where(t1<1,(t1-1)*L1,t2*L2); r=np.where((t1<1)[:,None],r1,r2); rr=np.linalg.norm(r,axis=1)
        arm=side&(rr<.13)&(t1>.12)&(y<1.60)&(y>.85)&(ax>.17); inn=.25+.75*S(-.5,.7,r[:,2]/np.maximum(rr,1e-6)); an=np.arctan2(r[:,2],r[:,0]*k)
        H+=arm*am*.0062*inn*gau(d-.005,.062)*ridge(tau*(d+.35*r[:,2]*np.sign(d)+.016*n1)/.034)
        H+=arm*.0024*(1-gau(d,.06))*ridge(an*2+tau*d/.15+4*n1)*S(.0,.05,.93*L2-d)
        H+=arm*.0014*gau(d-.80*L2,.035)*ridge(an*9+5*n1)
        t1,r1,L1=limb(q,s,'hp','kn'); t2,r2,L2=limb(q,s,'kn','ft'); d=np.where(t1<1,(t1-1)*L1,t2*L2); r=np.where((t1<1)[:,None],r1,r2); rr=np.linalg.norm(r,axis=1); an=np.arctan2(r[:,2],r[:,0]*k)
        leg=side*S(.98,.90,y)*(rr<.17)*(t1>.05)*~arm; bk=.22+.78*S(.4,-.7,r[:,2]/np.maximum(rr,1e-6))
        H+=leg*am*.0070*bk*gau(d,.075)*ridge(tau*(d-.3*r[:,2]*np.sign(d)+.02*n1)/.046)
        H+=leg*am*.0056*gau(d-.90*L2,.055)*ridge(tau*(d+.2*r[:,2]+.10*r[:,0]*k+.02*n1)/.036)
        H+=leg*.0020*(1-gau(d,.09))*(1-gau(d-.9*L2,.08))*ridge(an+tau*d/.30+4*n1)
        # 胯部往外拉的皺褶
        c=np.array([.012*k,.875]); dx,dy=(x-c[0])*k,y-c[1]; ds=np.hypot(dx,dy); H+=side*S(1.02,.95,y)*S(.19,.13,ax)*am*.0050*gau(ds-.08,.05)*S(.02,.055,ds)*ridge(np.arctan2(dy,dx)*6+2.5*n1)
        # 腋下
        A0=W0['sh'+s][1]; dx,dy=(x-A0[0]+.012*k)*k,y-A0[1]+.125; ds=np.hypot(dx,dy); H+=side*am*.0048*gau(ds-.085,.05)*S(.03,.075,ds)*ridge(np.arctan2(dy,dx)*6+3*n1)
    body=(ax<.2)&(y>.9)&(y<1.3); th=np.arctan2(z-.01,x)
    H+=body*.0030*np.clip(.4+1.8*n1,0,1.2)*S(1.185,1.09,y)*S(1.075,1.088,y)*ridge(th*17+5*n2)
    H+=body*.0016*S(.94,1.03,y)*S(1.058,1.044,y)*ridge(th*12+5*n1)
    H=np.where(mk,H.reshape(sz),0); w=np.maximum(blur(mk.astype(float),1),1e-6); return blur(H,1)/w*mk
def fold_normals(H,p,mk):
    """高度 → 切線座標的法線貼圖（x = 貼圖向右、y = 貼圖向上）；只用同一塊布的相鄰像素"""
    def diff(a,ax):
        f,b=np.roll(a,-1,ax),np.roll(a,1,ax); mf,mb=np.roll(mk,-1,ax)&mk,np.roll(mk,1,ax)&mk
        if a.ndim==3: mf,mb=mf[...,None],mb[...,None]
        return (np.where(mf,f-a,0)+np.where(mb,a-b,0))/np.maximum(mf.astype(float)+mb,1)
    gx=diff(H,1)/np.maximum(np.linalg.norm(diff(p.astype(float),1),axis=-1),6e-4); gy=diff(H,0)/np.maximum(np.linalg.norm(diff(p.astype(float),0),axis=-1),6e-4)
    n=np.stack([-np.clip(gx,-.8,.8),np.clip(gy,-.8,.8),np.ones_like(H)],-1); return n/np.linalg.norm(n,axis=-1,keepdims=True)
def suit_tex(X,W,N,Ns,T,U,uv,size=1024):
    acol=np.c_[X,N,Ns,W]; im,mk=raster(T,U,uv,size,acol); p,n,ns,w=im[...,:3],im[...,3:6],im[...,6:9],im[...,9:]
    H=folds(p,mk); nm=fold_normals(H,p,mk)
    # 陰影：摺子的凹處略暗、凸處略亮，加上大片起伏受上方光的差別
    wide=blur(H,14)/np.maximum(blur(mk.astype(float),14),1e-3); sh=1+np.clip((H-wide)*70,-.16,.12)+.12*np.clip(n[...,1]-ns[...,1],-.5,.5)
    x,y,z=p[...,0],p[...,1],p[...,2]; ax=np.abs(x); arm=w[...,[BI[a+s] for s in 'LR' for a in('sh','el','tw','tw2','elH')]].sum(-1)+.5*w[...,[BI['shHL'],BI['shHR']]].sum(-1)
    acc=np.zeros((size,size));dark=np.zeros((size,size)); px=.0022
    band=lambda v,a,b:np.clip((v-a)/px+.5,0,1)*np.clip((b-v)/px+.5,0,1)
    armq=np.zeros((size,size)); ts=np.zeros((size,size)); th=np.zeros((size,size))
    for s,k in(('L',1),('R',-1)):
        m=x*k>0; q=p.reshape(-1,3)
        A0,E,H=W0['sh'+s][1],W0['el'+s][1],W0['hd'+s][1]; t1,r1,L1=limb(q,s,'sh','el'); t2,r2,L2=limb(q,s,'el','hd')
        t=np.where(t1<1,t1,1+t2).reshape(size,size); up=np.where((t1<1)[:,None],r1,r2).reshape(size,size,3); armq=np.where(m,t,armq)
        dl=nrm(E-A0); o_=nrm(np.array([k*1.,.9,-.12])-dl*(np.array([k*1.,.9,-.12])@dl)); f_=np.cross(dl,o_); 
        av=lambda r,d:(lambda o:(lambda f:np.arctan2(r@f,r@o)*np.linalg.norm(r,axis=-1))(np.cross(d,o)))(nrm(np.array([k*1.,.9,-.12])-d*(np.array([k*1.,.9,-.12])@d)))
        b=S(.8,1.2,t); a1,a2=av(r1.reshape(size,size,3),dl),av(r2.reshape(size,size,3),nrm(H-E)); b=np.where(np.abs(a1-a2)>.08,b>.5,b); th=np.where(m,(1-b)*a1+b*a2,th)  # 手臂背面角度跳一圈的地方不混合
    onarm=(armq>.0)&(arm>.28)
    # 肩膀的披片：前面 V 形、後面平的
    front=z>0.0; yk=1.395+.30*np.clip(ax-.02,0,.3)*front-.0*ax
    yoke=np.clip((y-yk)/px+.5,0,1)*(~onarm|(armq<.13))
    acc=np.maximum(acc,yoke)
    acc=np.maximum(acc,band(np.abs(th),-1,.021)*((armq>=.13)&onarm))         # 袖子外側的寬條
    acc=np.maximum(acc,(armq>1.86)*onarm*1.)                                   # 袖口
    low=y<1.02
    for s,k in(('L',1),('R',-1)):
        q=p.reshape(-1,3); t,r,LL=limb(q,s,'hp','kn'); t2,r2,L2=limb(q,s,'kn','ft'); r=np.where((t<1)[:,None],r,r2).reshape(size,size,3); an=np.arctan2(r[...,2],r[...,0]*k)*np.linalg.norm(r,axis=-1)
        acc=np.maximum(acc,band(np.abs(an+.012),-1,.017)*(low&(x*k>0)))
    side=np.abs(np.arctan2(z-.01,ax-.02))*.15
    acc=np.maximum(acc,band(side,-1,.017)*((y>1.09)&(y<1.265)&~onarm))
    # 披片與色條的細邊
    edge=band(y-yk,-.011,-.004)*(~onarm); edge=np.maximum(edge,band(np.abs(th),.027,.031)*((armq>=.15)&onarm&(armq<1.86)))
    dark=np.maximum(dark,band(y,1.045,1.082)*(~onarm))                         # 腰帶
    dark=np.maximum(dark,band(ax,-1,.0028)*((z>0)&(y>1.08)))                    # 拉鍊
    dark=np.maximum(dark,(armq>1.965)*onarm*1.)
    white=edge
    acc*=1-dark; 
    M=np.stack([acc,dark,white*(1-dark)*(1-acc)],-1)
    # 金屬扣
    bk=(band(ax,-1,.017)*band(y,1.049,1.078)*(z>0)); sh=np.where(bk>.5,sh*2.6,sh)
    C=srgb(np.clip(sh*.5,0,1)); C=np.repeat(C[...,None],3,2)
    C,_=dilate(C,mk,10); M,_=dilate(M,mk,10)
    nmap,_=dilate(nm*.5+.5,mk,10); nmap[~_]=(.5,.5,1)
    return C,M,nmap,mk

# ================= 頒獎人員的西裝 =================
def formal_mesh():
    X,W,T,U,uv=proxy('outfit_male_elegantsuit01'); N=normals(X,T)
    for s in 'LR':
        for a in('hd','th','f1','f2'): W[:,BI['tw2'+s]]+=W[:,BI[a+s]]; W[:,BI[a+s]]=0
        W[:,BI['kn'+s]]+=W[:,BI['ft'+s]]*.75; W[:,BI['ft'+s]]*=.25
    W[:,BI['torso']]+=W[:,BI['head']]; W[:,BI['head']]=0
    return X,W,N,T,U,uv
