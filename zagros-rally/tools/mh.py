"""Reads the MakeHuman base body, its shapes, clothes, hair and skeleton (all CC0) for people.py."""
import numpy as np,os,json,functools
MH=os.environ.get('MH','');TG=os.environ.get('MHT','')
_b=np.load(MH+'/3dobjs/base.npz');V0=_b['coord'].astype('f8');UV0=_b['texco'].astype('f8');F0=_b['fvert'].astype('i8');FT0=_b['fuvs'].astype('i8')
_s=_b['fgstr'].tobytes().decode();_i=list(_b['fgidx'])+[len(_s)];NAMES=[_s[a:b] for a,b in zip(_i,_i[1:])];GR=_b['group']
def faces(name):
    """quads of one named part of the base mesh"""
    k=NAMES.index(name);return F0[GR==k],FT0[GR==k]
@functools.lru_cache(None)
def target(n):
    I=[];D=[]
    for l in open(f'{TG}/{n}.target'):
        if l[:1] in '#\n':continue
        p=l.split();I.append(int(p[0]));D.append([float(q) for q in p[1:4]])
    return np.array(I,int),np.array(D,float).reshape(-1,3)
def shape(g,age,mus={'average':1},wt={'average':1},ht={},prop={},race={'caucasian':1},more={}):
    """a body from the big sliders: g 'male'/'female', age {'young':.7,'old':.3} ..., and single shapes in more"""
    V=V0.copy()
    def add(n,w):
        if abs(w)>1e-4:
            i,d=target(n);V[i]+=d*w
    for a,aw in age.items():
        for r,rw in race.items():add(f'macrodetails/{r}-{g}-{a}',aw*rw)
        for m,mw in mus.items():
            for w,ww in wt.items():
                k=f'{g}-{a}-{m}muscle-{w}weight';q=aw*mw*ww;add('macrodetails/universal-'+k,q)
                for h,hw in ht.items():add(f'macrodetails/height/{k}-{h}height',q*hw)
                for p,pw in prop.items():add(f'macrodetails/proportions/{k}-{p}proportions',q*pw)
    for n,w in more.items():
        for m in ([n.replace('*','l'),n.replace('*','r')] if '*' in n else [n]):add(m,w)
    b=np.unique(faces('body')[0]);V[:,1]-=V[b,1].min();return V
class Cloth:
    """something made to fit the body: every point hangs on three points of the body"""
    def __init__(s,path):
        n=os.path.basename(path);z=np.load(f'{path}/{n}.npz');s.uv=z['texco'].astype('f8');s.F=z['fvert'].astype('i8');s.FT=z['fuvs'].astype('i8');s.name=n;s.path=path
        R=[];W=[];D=[];s.dele=set();s.sc={};md=None
        for l in open(f'{path}/{n}.mhclo'):
            p=l.split()
            if not p or p[0][0]=='#':continue
            if p[0] in('x_scale','y_scale','z_scale'):s.sc[p[0][0]]=(int(p[1]),int(p[2]),float(p[3]))
            elif p[0]=='verts':md='v'
            elif p[0]=='delete_verts':md='d'
            elif md=='v' and (p[0].lstrip('-').isdigit()):
                if len(p)==1:R.append([int(p[0])]*3);W.append([1,0,0]);D.append([0,0,0])
                else:R.append([int(q) for q in p[:3]]);W.append([float(q) for q in p[3:6]]);D.append([float(q) for q in p[6:9]] if len(p)>8 else [0,0,0])
            elif md=='d' and p[0].isdigit():
                k=0
                while k<len(p):
                    if k+2<len(p) and p[k+1]=='-':s.dele.update(range(int(p[k]),int(p[k+2])+1));k+=3
                    else:s.dele.add(int(p[k]));k+=1
        s.R=np.array(R,int);s.W=np.array(W,float);s.D=np.array(D,float);assert len(s.R)==len(z['coord']),(n,len(s.R),len(z['coord']))
    def fit(s,V):
        k=[]
        for i,a in enumerate('xyz'):
            if a in s.sc:p,q,v=s.sc[a];k.append(abs(V[p,i]-V[q,i])/v)
            else:k.append(1)
        return (V[s.R]*s.W[...,None]).sum(1)+s.D*np.array(k)
    def file(s,k):
        """name of a picture given in the material: diffuseTexture, normalmapTexture ..."""
        for f in sorted(os.listdir(s.path)):
            if f.endswith('.mhmat'):
                for l in open(f'{s.path}/{f}'):
                    if l.startswith(k+' '):return s.path+'/'+l.split(None,1)[1].strip()
        return None
# ── skeleton: 24 bones are enough for a phone ──
BONES=['pelvis','spine_01','spine_02','spine_03','neck_01','head','clavicle_l','upperarm_l','lowerarm_l','hand_l','clavicle_r','upperarm_r','lowerarm_r','hand_r','thigh_l','calf_l','foot_l','ball_l','thigh_r','calf_r','foot_r','ball_r','fing_l','fing_r']
PARENT=[-1,0,1,2,3,4,3,6,7,8,3,10,11,12,0,14,15,16,0,18,19,20,9,13]
_r=json.load(open(MH+'/rigs/game_engine.mhskel'));_w=json.load(open(MH+'/rigs/default_weights.mhw'))['weights']
def joints(V):
    """head and tail of every bone"""
    J=lambda k:V[_r['joints'][k]].mean(0);o=[]
    for b in BONES:
        s=b[-1]
        if b[:4]=='fing':o.append((J(f'middle_01_{s}____head'),J(f'middle_03_{s}____tail')))
        else:q=_r['bones'][b];o.append((J(q['head']),J(q['tail'])))
    return np.array(o)
def _weights():
    W=np.zeros((len(V0),len(BONES)));own={}
    for n,b in _r['bones'].items():
        t=n
        if n=='Root':t='pelvis'
        elif n.split('_')[0] in('index','middle','ring','pinky'):t='fing_'+n[-1]
        elif n.startswith('thumb'):t='hand_'+n[-1]
        for q in b.get('weights_reference') or b.get('reference') or []:own[q]=BONES.index(t)
    par={n:b['parent'] for n,b in json.load(open(MH+'/rigs/default.mhskel'))['bones'].items()}
    for n,l in _w.items():
        k=n
        while k and k not in own:k=par.get(k)
        for i,w in l:W[i,own[k] if k else 0]+=w
    s=W.sum(1,keepdims=True);W[s[:,0]<1e-6,0]=1;return W/np.maximum(W.sum(1,keepdims=True),1e-9)
WEI=_weights()
