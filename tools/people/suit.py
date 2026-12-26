"""賽車服（車隊色、第二色、深色的分區遮罩）與頒獎人員的西裝。"""
from .mesh import *
# ================= 賽車服 =================
def suit_mesh():
    X,W,T,U,uv=proxy('outfit_male_casualsuit01'); N=normals(X,T); Ns=normals(smooth(X,T,25,.5),T)
    for s in 'LR': # 衣袖不要跟著手腕轉、褲管蓋在鞋子外面
        for a,b in (('hd','tw'),('th','tw'),('f1','tw'),('f2','tw')): W[:,BI[b+s]]+=W[:,BI[a+s]]; W[:,BI[a+s]]=0
        W[:,BI['kn'+s]]+=W[:,BI['ft'+s]]*.75; W[:,BI['ft'+s]]*=.25
    W[:,BI['torso']]+=W[:,BI['head']]+W[:,BI['nkH']]*.5; W[:,BI['head']]=0; W[:,BI['nkH']]*=.5
    # 褲管收窄一點
    for s,k in(('L',1),('R',-1)):
        t,r,L=limb(X,s,'kn','ft'); m=(X[:,0]*k>.02)&(X[:,1]<.62); X[m]-=r[m]*(.16*S(.62,.30,X[m,1]))[:,None]
    X,W,N,Ns,T,U,uv=collar(X,W,N,Ns,T,U,uv)
    imp=1+2.*(X[T].mean(1)[:,1]>1.38)
    legs=((X[:,1]<1.03)&(W[:,[BI[a+s] for s in 'LR' for a in('sh','el','tw','elH','shH')]].sum(1)<.3)).astype('u1')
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
def suit_tex(X,W,N,Ns,T,U,uv,size=1024):
    acol=np.c_[X,N,Ns,W]; im,mk=raster(T,U,uv,size,acol); p,n,ns,w=im[...,:3],im[...,3:6],im[...,6:9],im[...,9:]
    nm=img('outfit_male_casualsuit01_normal.jpg',size)*2-1; d=img('outfit_male_casualsuit01.jpg',size)
    # 陰影：高的摺子亮、凹的暗（法線貼圖的散度）＋ 大摺子受上方光的差別
    gx=np.gradient(nm[...,0],axis=1); gy=np.gradient(nm[...,1],axis=0); cav=(gx-gy); 
    cv=blur(cav,1)*1.6+blur(cav,3)*2.2; L=d.mean(2); L=L/np.maximum(blur(L*mk,24)/np.maximum(blur(mk.astype(float),24),1e-3),1e-3)
    sh=1-.9*np.clip(cv,-.22,.3)+.28*np.clip((n[...,1]-ns[...,1]),-.5,.5)+.10*(np.clip(L,.6,1.4)-1)
    x,y,z=p[...,0],p[...,1],p[...,2]; ax=np.abs(x); arm=w[...,[BI[a+s] for s in 'LR' for a in('sh','el','tw','elH')]].sum(-1)+.5*w[...,[BI['shHL'],BI['shHR']]].sum(-1)
    acc=np.zeros((size,size));dark=np.zeros((size,size)); px=.0022
    band=lambda v,a,b:np.clip((v-a)/px+.5,0,1)*np.clip((b-v)/px+.5,0,1)
    armq=np.zeros((size,size)); ts=np.zeros((size,size)); th=np.zeros((size,size))
    for s,k in(('L',1),('R',-1)):
        m=x*k>0; q=p.reshape(-1,3)
        A0,E,H=W0['sh'+s][1],W0['el'+s][1],W0['hd'+s][1]; t1,r1,L1=limb(q,s,'sh','el'); t2,r2,L2=limb(q,s,'el','hd')
        t=np.where(t1<1,t1,1+t2).reshape(size,size); up=np.where((t1<1)[:,None],r1,r2).reshape(size,size,3); armq=np.where(m,t,armq)
        dl=nrm(E-A0); o_=nrm(np.array([k*1.,.9,-.12])-dl*(np.array([k*1.,.9,-.12])@dl)); f_=np.cross(dl,o_); 
        av=lambda r,d:(lambda o:(lambda f:np.arctan2(r@f,r@o)*np.linalg.norm(r,axis=-1))(np.cross(d,o)))(nrm(np.array([k*1.,.9,-.12])-d*(np.array([k*1.,.9,-.12])@d)))
        b=S(.8,1.2,t); th=np.where(m,(1-b)*av(r1.reshape(size,size,3),dl)+b*av(r2.reshape(size,size,3),nrm(H-E)),th)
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
    acc=np.maximum(acc,band(side,-1,.017)*((y>1.09)&(y<1.33)&~onarm))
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
    nmap=nm*.5+.5
    return C,M,nmap,mk

# ================= 頒獎人員的西裝 =================
def formal_mesh():
    X,W,T,U,uv=proxy('outfit_male_elegantsuit01'); N=normals(X,T)
    for s in 'LR':
        for a in('hd','th','f1','f2'): W[:,BI['tw'+s]]+=W[:,BI[a+s]]; W[:,BI[a+s]]=0
        W[:,BI['kn'+s]]+=W[:,BI['ft'+s]]*.75; W[:,BI['ft'+s]]*=.25
    W[:,BI['torso']]+=W[:,BI['head']]; W[:,BI['head']]=0
    return X,W,N,T,U,uv
