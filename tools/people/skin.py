"""頭（八張臉）、眼睛、頭髮、手、鞋：一個網格、一張貼圖集。"""
from .mesh import *
AT=1024
# 皮膚貼圖集：頭 → 上方，手 → 左下，鞋、眼睛、頭髮 → 右下
HB=(.640,.165,1.0,.868); GB=(.365,.815,.765,.995)          # 原圖的範圍 (x0,y0,x1,y1)，y 往下
def boxmap(uv,src,dst):
    x=(uv[:,0]-src[0])/(src[2]-src[0]); y=((1-uv[:,1])-src[1])/(src[3]-src[1]); return np.c_[dst[0]+x*(dst[2]-dst[0]),1-(dst[1]+y*(dst[3]-dst[1]))]
D_H=(.005,.005,.60,.995); D_G=(.61,.005,.995,.18); D_R=(.61,.47,.995,.995); NB=(.30,.0,.62,.20); D_N=(.62,.375,.995,.465); D_S=(.62,.19,.81,.37); D_E=(.84,.19,.99,.34)
def variant(w):       # 體型的位移 → 以脖子為準對齊的人體 
    P=shape(w)/10; j=lambda P:P[BM['joints'][B['neck01']['head']]].mean(0); return P-(j(P)-j(P0))+0
U_='macrodetails/universal-male-young-averagemuscle-averageweight'; m_=lambda e:f'macrodetails/{e}-male-young'; ex=lambda e,n:f'expression/units/{e}/{n}'
def fac(c=0,a=0,f=0,old=0,smile=0,**k):
    d={U_:1}
    for n,v in(('caucasian',c),('asian',a),('african',f)):
        if v: d[m_(n)]=v*(1-old); 
        if v and old: d[f'macrodetails/{n}-male-old']=v*old
        if v and smile:
            for q,z in(('mouth-corner-puller',.9),): d[ex(n,q)]=v*smile*z
            for sd in('left','right'): d[ex(n,f'eye-{sd}-slit')]=v*smile*.25
    for q,v in k.items(): d[q.replace('__','/').replace('_','-')]=v
    return d
FACE=[fac(c=1,smile=.5),
 fac(c=.55,f=.45,smile=.6,head__head_oval=.5,nose__nose_width3_incr=.3,chin__chin_width_incr=.4),
 fac(a=.9,c=.1,smile=.5,head__head_round=.4,cheek__l_cheek_bones_incr=.4,cheek__r_cheek_bones_incr=.4),
 fac(c=.8,a=.2,smile=.4,nose__nose_hump_incr=.5,chin__chin_prominent_incr=.5,head__head_rectangular=.5,mouth__mouth_scale_horiz_incr=.3),
 fac(f=1,smile=.5,head__head_scale_vert_incr=.2),
 fac(c=1,old=.55,smile=.3,head__head_square=.5,nose__nose_volume_incr=.4,cheek__l_cheek_volume_decr=.4,cheek__r_cheek_volume_decr=.4),
 fac(a=.6,c=.4,smile=.3,head__head_diamond=.4,nose__nose_scale_vert_incr=.3,chin__chin_width_decr=.4),
 fac(c=.5,f=.5,old=.4,smile=.4,head__head_round=.5,mouth__mouth_lowerlip_volume_incr=.3)]
BASE=fac(c=.7,a=.15,f=.15); 
def head_uv():
    T,U=tris(FA[headm]),tris(FU[headm]); u=UV[U].mean(1); v=1-u[:,1]; h=(u[:,0]>HB[0])&(v>HB[1])&(v<HB[3]); n=(u[:,0]>NB[0])&(u[:,0]<NB[2])&(v<NB[3])
    isn=np.zeros(len(UV),bool); isn[U[n].ravel()]=True; uvm=np.where(isn[:,None],boxmap(UV,NB,D_N),boxmap(UV,HB,D_H)); c=X0[T].mean(1); k=(h|n)&~((c[:,2]<.0)&(c[:,1]<1.532)); return T[k],U[k],uvm
def skin_mesh():
    VP=[variant(f) for f in FACE]; Pb=variant(BASE)
    Mb=warp(Pb,WT); Vb=[warp(v,WT) for v in VP]
    hw=S(1.47,1.56,Mb[:,1])                     # 脖子以下大家一樣，領口才對得上
    Vb=[Mb+(v-Mb)*hw[:,None] for v in Vb]
    M=Mesh()
    # 頭：拿掉口腔與眼窩裡面
    T,U,uvm=head_uv(); X=Mb[:13380]; N=normals(X,T); f=X[T].mean(1)[:,2]; y=X[T].mean(1)[:,1]
    imp=1+5*((f>.06)&(y>1.56)&(y<1.72))+3*((f>.085)&(y>1.58)&(y<1.71))
    D=np.stack([v[:13380]-X for v in Vb]); L=lods(X,T,U,(3600,1300,300),imp)
    low=[X[t].mean(1)[:,1]<1.60 for t,_ in L]        # 戴頭盔的人只畫脖子
    M.add('neck',X,N,WW,[(t[k],u[k]) for (t,u),k in zip(L,low)],uvm,1,D); M.add('face',X,N,WW,[(t[~k],u[~k]) for (t,u),k in zip(L,low)],uvm,1,D)
    # 眼睛
    Xe,W,Te,Ue,uve=proxy('eyes_low-poly',Pb*10); De=np.stack([warp(fit('eyes_low-poly',v*10)[0]/10,W)-Xe for v in VP]); M.add('eyes',Xe,normals(Xe,Te),W,lods(Xe,Te,Ue,(len(Te),90,24)),boxmap(uve,(0,0,1,1),D_E),1,De)
    # 頭髮
    Xr,Wr,Tr,Ur,uvr=proxy('hair_short02',Pb*10); Dr=np.stack([warp(fit('hair_short02',v*10)[0]/10,Wr)-Xr for v in VP]); Nr=normals(Xr,Tr); al=img('hair_short02.png',256,'RGBA')[...,3]; q=uvr[Ur].mean(1); aa=al[np.clip(((1-q[:,1])*256).astype(int),0,255),np.clip((q[:,0]*256).astype(int),0,255)]; ke=aa>.55; Tr,Ur=Tr[ke],Ur[ke]; Xr=Xr+Nr*.003; L=lods(Xr,Tr,Ur,(1300,600,130))
    M.add('hair',Xr,normals(Xr,Tr),Wr,L,boxmap(uvr,(0,0,1,1),D_R),1,Dr)
    # 手：原本的手，拇指與手腕
    X=X0; T,U=tris(FA[hand]),tris(FU[hand]); N=normals(X,T); L=lods(X,T,U,(2000,800,130))
    M.add('hands',X,N,WW,L,boxmap(UV,GB,D_G),2)
    # 鞋
    Xs,Ws,Ts,Us,uvs=proxy('shoes_shoes04'); W=np.zeros_like(Ws)
    for s,k in(('L',1),('R',-1)): 
        m=Xs[:,0]*k>0; a=S(.13,.22,Xs[:,1])[m]; W[m,BI['ft'+s]]=1-a; W[m,BI['kn'+s]]=a
    keep=Xs[Ts].mean(1)[:,1]<.115; L=lods(Xs,Ts[keep],Us[keep],(1500,600,100))
    M.add('shoes',Xs,normals(Xs,Ts),W,L,boxmap(uvs,(0,0,1,1),D_S),0)
    return M,Mb
def paste(dst,src,box,sbox=(0,0,1,1)):
    H=dst.shape[0]; x0,y0,x1,y1=[int(round(v*H)) for v in box]; h,w=src.shape[:2]; s=src[int(sbox[1]*h):int(sbox[3]*h),int(sbox[0]*w):int(sbox[2]*w)]
    r=np.stack([np.asarray(Image.fromarray(s[...,k].astype(np.float32),'F').resize((x1-x0,y1-y0),Image.LANCZOS if s.shape[0]>y1-y0 else Image.BICUBIC)) for k in range(s.shape[2])],-1); dst[y0:y1,x0:x1]=r; return (x0,y0,x1,y1)
def skin_tex(Mb):
    C=np.full((AT,AT,3),.5,np.float32); M=np.zeros((AT,AT,3),np.float32)
    s=lin(img('skin_young_caucasian_male.jpg')); s2=lin(img('skin_young_asian_male.jpg')); s=.75*s+.25*s2; face=s[int(.45*2048):int(.55*2048),int(.70*2048):int(.76*2048)].reshape(-1,3).mean(0)
    r=np.clip(s/face*.5,0,1); r=.5*(r/.5)**1.15
    paste(C,r,D_H,HB); paste(C,r,D_G,GB)
    T,U,uvm=head_uv(); X=Mb[:13380]; paste(C,r,D_N,NB); p,mk0=raster(T,U,uvm,AT,X); p,mk=dilate(p,mk0,5); x,y,z=p[...,0],p[...,1],p[...,2]; ax=np.abs(x)
    # 髮際線以上：剃短的頭髮（帽子底下看得到的兩側與後面）
    hy=1.535; ly=y-hy
    line=np.where(z>.03,.205,np.where(z>-.02,.115+(z+.02)/.05*.03,.075)); line=np.where(z>.035,.150+(.203-.150)*S(.085,.055,ax),line)
    rough=noise(p*300)*.008+noise(p*90)*.006-.007
    hair=S(-.012,.016,ly-line+rough*.6)*mk
    ear=(ax>.078)&(ly>.10)&(ly<.185)&(z<.045)&(z>-.03); hair*=1-ear*S(.078,.084,ax)
    # 眉毛
    Xe=proxy('eyebrows_eyebrow001',variant(BASE)*10)[0]; cb=np.polyfit(np.abs(Xe[:,0]),Xe[:,1]-hy,2); u=(ax-.013)/(.053-.013); mid=np.polyval(cb,ax)+.0005; tw=.0042*(1-.55*S(.45,1,u))*S(-.12,.12,u)
    st=.72+.28*noise(p*np.array([900,260,260])+(ax*300)[...,None]); bw=S(1,.45,np.abs(ly-mid)/np.maximum(tw,1e-5))*S(-.1,.05,u)*S(1.05,.9,u)*(z>.05)*mk*st*.86
    M[...,0]=np.maximum(hair*.92,bw*.95)
    hr=np.full((AT,AT,3),.5,np.float32)*(.75+.5*noise(p*np.array([420,160,420])))[...,None]; C=np.where(M[...,:1]>0,C*(1-M[...,:1])+hr*M[...,:1],C)
    # 領口：防火內衣
    un=S(1.523,1.519,y+.10*np.clip(z,-.1,.1))*mk; M[...,1]=un*1.; C=C*(1-un[...,None])+.5*un[...,None]
    # 手指縫、脖子、下巴底下、耳朵裡暗一點
    N=normals(X,T); im,_=raster(T,U,uvm,AT,N); ao=1-.28*np.clip(-im[...,1],0,1)*mk*(ly<.05); C*=ao[...,None]
    box=paste(C,lin(img('eyes_darkbrown.png'))*.42,D_E); M[box[1]:box[3],box[0]:box[2]]=(0,0,1)
    sh=lin(img('outfit_shoes04.jpg')); sh=sh*(1-.93*S(.22,.4,sh.mean(-1,keepdims=True))); box=paste(C,np.clip(sh*.9+.006,0,1),D_S); M[box[1]:box[3],box[0]:box[2]]=(0,0,1)
    h=img('hair_short02.png',None,'RGBA'); L=lin(h[...,:3]).mean(-1); a=h[...,3]; mu=(L*a).sum()/a.sum(); L=np.where(a>.02,L/np.maximum(a,.02)*np.minimum(a,1),mu)/mu; L=np.clip(L*a+(1-a)*.7,0.15,1.9)*.5; box=paste(C,np.repeat(L[...,None],3,2),D_R); M[box[1]:box[3],box[0]:box[2]]=(1,0,0)
    return srgb(np.clip(C,0,1)),np.clip(M,0,1)
