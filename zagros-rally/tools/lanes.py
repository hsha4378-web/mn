"""Moves every street of a town to where the satellite picture shows it. A model learns on the streets themselves what a street looks like from above (most of them lie right,
each half of a checkerboard is judged by the model of the other half); then every street looks for the line beside it that looks most like one, smooth along its way, and the
crossings go where the streets that meet there want them. Used by city.py."""
import math,numpy as np
from scipy import ndimage as ni
from PIL import Image,ImageDraw
ST=.4
def likeness(I,L,x0,z0):
    """I: picture (0.4 m per pixel, first pixel at x0,z0), L: [(points,half width)] → how much each spot looks like a street, 0…1, on a 0.8 m grid"""
    from sklearn.ensemble import HistGradientBoostingClassifier as HG
    I=I.astype('f4');g=I.mean(2);h_,w_=g.shape;green=2*I[...,1]-I[...,0]-I[...,2];red=I[...,0]-I[...,2];ref=ni.percentile_filter(g[::5,::5],70,size=15);rel=g/ni.zoom(ref,(h_/ref.shape[0],w_/ref.shape[1]),order=1)
    def ras(gr):
        im=Image.new('L',(w_,h_));d=ImageDraw.Draw(im)
        for p,hw in L:
            if len(p)>1:d.line([((x-x0)/ST,(z-z0)/ST) for x,z in p],fill=1,width=max(1,int(round(2*(hw+gr)/ST))))
        return np.asarray(im)>0
    on,wide=ras(-.5),ras(1.2);near=ni.binary_dilation(on[::5,::5],iterations=16).repeat(5,0).repeat(5,1)[:h_,:w_];near=np.pad(near,((0,h_-near.shape[0]),(0,w_-near.shape[1])))
    gf=ni.gaussian_filter;rs=gf(rel,.9);dark=rs<.62;a=math.radians(311.5);s=(math.sin(a),-math.cos(a));q_=(-s[1],s[0])
    def run(x,z,mx=16):
        D=np.full(dark.shape,mx,'f4')
        for m in np.arange(mx,0,-.4):
            dy,dx=int(round(z*m/ST)),int(round(x*m/ST));q=np.zeros_like(dark);q[max(0,-dy):h_-max(0,dy),max(0,-dx):w_-max(0,dx)]=dark[max(0,dy):h_-max(0,-dy),max(0,dx):w_-max(0,-dx)];D[q]=m
        return D
    off=lambda x,z,m:np.roll(rs,(-int(round(z*m/ST)),-int(round(x*m/ST))),(0,1))
    F=[rs,gf(green,1.2),gf(red,1.2),gf(red,4),gf(green,4)]+[np.sqrt(np.maximum(gf(rel*rel,k)-gf(rel,k)**2,0)) for k in(1.5,3.5,8)]+[gf(rel,k) for k in(3,7,16)]+[run(*s),run(-s[0],-s[1]),run(*q_,12),run(-q_[0],-q_[1],12)]
    F+=[off(*s,m) for m in(1.2,2.4,4,6,9)]+[off(-s[0],-s[1],m) for m in(1.2,2.4,4,6,9)]+[off(*q_,m) for m in(-9,-5,-2.4,2.4,5,9)]
    zz,xx=np.indices(g.shape);fold=(((xx*ST)//110+(zz*ST)//110)%2).astype('u1');rng=np.random.default_rng(3);Q=np.zeros((h_//2,w_//2),'f4');cut=lambda A:A[::2,::2][:Q.shape[0],:Q.shape[1]]
    for f in(0,1):
        P=np.flatnonzero((on&near&(fold!=f)).ravel());N=np.flatnonzero((~wide&near&(fold!=f)).ravel());n=min(110000,len(P));m=min(int(n*1.3),len(N));ix=np.r_[rng.choice(P,n,False),rng.choice(N,m,False)];y=np.r_[np.ones(n),np.zeros(m)]
        M=HG(max_iter=140,max_leaf_nodes=40,min_samples_leaf=150,learning_rate=.12,random_state=f).fit(np.stack([v.ravel()[ix] for v in F],1),y);q=np.flatnonzero((cut(near)&(cut(fold)==f)).ravel())
        for a in range(0,len(q),1500000):b=q[a:a+1500000];Q.ravel()[b]=M.predict_proba(np.stack([cut(v).ravel()[b] for v in F],1))[:,1]
    return Q
O=np.arange(-9,9.01,.5);J0=len(O)//2
class Piece:
    """a street between two crossings"""
    def __init__(s,p,hw,Q,x0,z0,ds=2.):
        s.p=np.asarray(p,float);s.hw=hw;at=np.r_[0,np.cumsum(np.hypot(*np.diff(s.p,axis=0).T))];s.L=at[-1];n=max(2,int(round(s.L/ds))+1);s.q=np.linspace(0,s.L,n);s.x,s.z=np.interp(s.q,at,s.p[:,0]),np.interp(s.q,at,s.p[:,1])
        d=np.gradient(np.stack([s.x,s.z],1),axis=0) if n>2 else np.repeat([[s.x[1]-s.x[0],s.z[1]-s.z[0]]],2,0);d=np.stack([ni.uniform_filter1d(d[:,j],min(n,5),mode='nearest') for j in(0,1)],1);l=np.hypot(*d.T)+1e-9;s.t=d/l[:,None];s.n=np.stack([-s.t[:,1],s.t[:,0]],1)
        smp=lambda f:ni.map_coordinates(Q,[(s.z[:,None]+s.n[:,1:]*f-z0)/(2*ST)-.5,(s.x[:,None]+s.n[:,:1]*f-x0)/(2*ST)-.5],order=1,mode='constant')
        G=np.arange(-9-hw-3,9+hw+3.01,.5);V=smp(G[None]);ix=lambda f:np.clip(np.round((f-G[0])/.5).astype(int),0,len(G)-1);f=np.linspace(-(hw-.4),hw-.4,7);e=np.r_[-hw-2.4,-hw-1.5,-hw-.7,hw+.7,hw+1.5,hw+2.4]
        C=np.stack([V[:,ix(f+o)].mean(1)-.45*V[:,ix(e+o)].mean(1) for o in O],1);s.C=ni.uniform_filter1d(C,min(n,5),axis=0,mode='nearest');s.B=s.C-.010*abs(O)
    def path(s,a=None,b=None,lam=.6,mu=2.):
        """best offsets along the way; a, b: where the crossings at its ends want it"""
        B=s.B.copy();n=len(B)
        if a is not None:B[0]-=mu*(O-a)**2
        if b is not None:B[-1]-=mu*(O-b)**2
        T=-lam*((O[:,None]-O[None])**2)/(s.L/max(1,n-1)/2.);T[abs(O[:,None]-O[None])>1.01]=-1e9;v=B[0];bk=[]
        for i in range(1,n):w=v[None]+T;j=w.argmax(1);bk.append(j);v=w[np.arange(len(O)),j]+B[i]
        j=int(v.argmax());r=[j]
        for k in bk[::-1]:j=int(k[j]);r.append(j)
        return O[np.array(r[::-1])]
def refine(P,ends,Q,x0,z0,hold=(),rounds=3):
    """P: [(points,half width)] between crossings, ends: [(a,b)] numbers of the crossings; hold: numbers of pieces that stay where they are
    → new points of every piece, how far every crossing goes, offsets"""
    S=[Piece(p,hw,Q,x0,z0) if len(p)>1 else None for p,hw in P];N={}
    for i,(a,b) in enumerate(ends):
        for n,e in((a,0),(b,-1)):N.setdefault(n,[]).append((i,e))
    fix=set(hold)|{i for i,s in enumerate(S) if s is None};D={n:np.zeros(2) for n in N};off=[np.zeros(1 if s is None else len(s.q)) for s in S];first=True
    for r in range(rounds):
        for i,s in enumerate(S):
            if s is None or i in fix or s.L<7:continue
            a,b=(None,None) if first else (float(D[ends[i][0]]@s.n[0]),float(D[ends[i][1]]@s.n[-1]));off[i]=s.path(a,b)
        first=False
        for n,L in N.items():
            A=np.eye(2)*.03;c=np.zeros(2)
            for i,e in L:
                s=S[i]
                if s is None or s.L<7 and i not in fix:continue
                v=s.n[e];k=min(4,len(off[i]));d=0. if i in fix else float(np.median(off[i][:k] if e==0 else off[i][-k:]));w=6. if i in fix else min(s.L,40)/40+.05
                A+=w*np.outer(v,v);c+=w*d*v
                if i in fix:A+=6*np.outer(s.t[e],s.t[e])
            D[n]=np.linalg.solve(A,c);l=np.hypot(*D[n])
            if l>9:D[n]*=9/l
    out=[]
    for i,s in enumerate(S):
        if s is None:out.append(None);continue
        a,b=D[ends[i][0]],D[ends[i][1]]
        if i in fix:out.append(s.p);continue
        if s.L<7:w=(s.q/max(s.L,1e-6))[:,None];d=a*(1-w)+b*w
        else:
            q=ni.gaussian_filter1d(off[i],1.6,mode='nearest') if len(off[i])>4 else off[i];d=s.n*q[:,None];k=min(24.,s.L/2)
            for v,w in((a-d[0],np.clip(1-s.q/k,0,1)),(b-d[-1],np.clip(1-(s.L-s.q)/k,0,1))):d=d+v*(w*w*(3-2*w))[:,None]
        out.append(np.c_[s.x,s.z]+d)
    return out,D,off
