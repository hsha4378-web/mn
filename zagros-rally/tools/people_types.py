"""Who lives in the town: body shapes, clothes and faces."""
import numpy as np,sys
from people import *
import garments as gm,hair as hr
KU=dict(race={'caucasian':.86,'asian':.07,'african':.07})
NOSE={'nose/nose-hump-incr':.45,'nose/nose-scale-vert-incr':.22,'nose/nose-scale-depth-incr':.25}
C=MH+'/clothes/';H=MH+'/hair/'
def extras(V,t):
    """eyes"""
    return [eye(V,t)[0]]
def cards(V,t):
    """brows and lashes are printed on the skin"""
    b,_=cloth(MH+'/eyebrows/eyebrow'+t.get('brow','001'),V,(128,48),gain=t.get('bg',.55));l,_=cloth(MH+'/eyelashes/eyelashes0'+('1' if t['g']=='male' else '2'),V,(96,48),gain=.4);return [(l,.045,.75 if t['g']=='male' else .95),(b,.22,.92)]
def eye(V,t):
    return cloth(MH+'/eyes/low-poly',V,(80,80),MH+'/eyes/materials/'+t.get('eye','brown')+'_eye.png',rough=.12,name='eyes',far=1,gain=t.get('eg',(.98,1.10,1.16)))
def dark(im,g=.35,c='#1d1713',k=.75):
    """hair picture → the wanted hair colour, keeping its strands"""
    l=im[...,:3].mean(2,keepdims=True);l=l/max(l[im[...,3]>.5].mean(),1e-3);im[...,:3]=np.clip(hexc(c)*mix(1,l,k)*1.35,0,1);return im
def make(t):
    V=mh.shape(t['g'],t['age'],t.get('mus',{'average':1}),t.get('wt',{'average':1}),t.get('ht',{}),t.get('prop',{}),t.get('race',KU['race']),t.get('more',{}));parts=[];hide=set()
    for c in t['wear']:
        if callable(c):p,d=c(V,t)
        else:
            c=dict(c);k=c.pop('k');p,d=cloth(k,V,**c)
        parts+=p if isinstance(p,list) else [p]
        if not(t.get('face',{}).get('buzz') and not isinstance(p,list) and p.name=='hair'):hide|=set(d)# the cards need the scalp below them
    # from near the cards are seen, from afar the plain cap
    if any(p.lock and p.name=='hair' for p in parts):
        for p in parts:
            if p.name=='hair' and not p.lock:p.near=1;p.size=(120,120)
    return V,skin(V,hide,t,cards(V,t))+extras(V,t)+parts
hair=lambda n,c='#1a1512',k=.75,size=(300,300),**q:dict(k=H+n,size=size,rough=.55,cut=True,col=lambda im:dark(im,c=c,k=k),name='hair',**q)
wear=lambda n,size=(620,620),**q:dict(k=C+n,size=size,**q)
TAN=(.93,.86,.78);TAN2=(.88,.79,.69);FAIR=(.98,.93,.87)
T={
 'm1':dict(g='male',age={'young':.85,'old':.15},mus={'average':.6,'max':.4},ht={'max':.02},more={**NOSE},skin='young_lightskinned_male_diffuse.png',tone=TAN,face=dict(beard=.42,must=.5,buzz=.85,bcol='#1c1410'),brow='009',wear=[wear('male_casualsuit05'),wear('shoes01',(200,200)),hair('short04','#1c1410',size=(260,260)),hr.cut('#1c1410','side',.52,.15,seed=1),hr.beard(must=.09)]),
 'm2':dict(g='male',age={'young':.45,'old':.55},wt={'average':.6,'max':.4},more={**NOSE,'nose/nose-width3-incr':.3},skin='middleage_lightskinned_male_diffuse.png',tone=TAN2,face=dict(beard=.3,must=.95,buzz=.85),brow='012',wear=[wear('male_casualsuit01'),wear('shoes03',(200,200)),hair('short01',size=(260,260)),hr.cut('#19130f','back',.40,.13,seed=2,recede=.06),hr.beard(must=.125)]),
 'm3':dict(g='male',age={'young':1},mus={'average':.8,'min':.2},ht={'max':.1},more={**NOSE,'head/head-oval':.5},skin='young_lightskinned_male_diffuse2.png',tone=TAN,face=dict(beard=.25,must=.35,buzz=.85),brow='003',wear=[wear('male_casualsuit03'),wear('shoes05',(200,200)),hair('short01',size=(260,260)),hr.cut('#14100d','fwd',.42,.10,seed=3,curl=True),hr.beard(must=.07,beard=.055)]),
 'm4':dict(g='male',age={'young':.25,'old':.75},wt={'average':.7,'max':.3},more={**NOSE},skin='old_lightskinned_male_diffuse.png',tone=(.92,.88,.82),face=dict(beard=.12,must=.95,grey=.55,buzz=.8),brow='008',wear=[wear('male_elegantsuit01',gain=1.5),wear('shoes03',(200,200)),hair('short04','#5c5852',size=(260,260)),hr.cut('#3b3733','side',.42,.14,grey=.55,seed=4,recede=.08),hr.beard(must=.12,grey=.6)]),
 'k1':dict(g='male',age={'young':.35,'old':.65},wt={'average':.6,'max':.4},more={**NOSE},skin='middleage_lightskinned_male_diffuse.png',tone=TAN2,face=dict(beard=.35,must=1,mw=1.12,buzz=.8),brow='012',wear=[gm.kurd_man('#6b6350',seed=1,belly=.25),gm.turban(),gm.shoes(white=True),hr.beard(must=.14,mw=1.12)]),
 'k2':dict(g='male',age={'young':.0,'old':1},mus={'average':.5,'min':.5},ht={'min':.2},more={**NOSE,'nose/nose-scale-vert-incr':.4},skin='old_lightskinned_male_diffuse.png',tone=(.86,.80,.73),face=dict(beard=.5,must=1,grey=.85,mw=1.15,buzz=.7),brow='010',bg=2.2,wear=[gm.kurd_man('#4a4c50',seed=2,sash='#b8b2a4',spat='#3a3a44',stripe=.16),gm.turban('#26262a','#8d8a86','#2a2422','#cfc6b4',seed=5,fat=1.15,dens=1.3),gm.shoes('shoes03'),hr.beard(must=.15,beard=.12,grey=.85,mw=1.15)]),
 'k3':dict(g='male',age={'young':1},mus={'average':.7,'max':.3},ht={'max':.15},more={**NOSE},skin='young_lightskinned_male_diffuse3.png',tone=TAN,face=dict(beard=.5,must=.7,buzz=.85),brow='009',wear=[gm.kurd_man('#8a7f63',shirt='#23304a',seed=3,sash='#5a1f2b',spat='#d8c39a',stripe=.05),gm.shoes('shoes01'),hair('short04','#15100d',size=(260,260)),hr.cut('#15100d','back',.50,.13,seed=6),hr.beard(must=.10,beard=.085)]),
 'w1':dict(g='female',age={'young':.15,'old':.85},wt={'average':.4,'max':.6},mus={'average':.6,'min':.4},more={**NOSE},skin='old_lightskinned_female_diffuse.png',tone=(.92,.88,.82),hood=1,face=dict(fringe=.0),brow='007',bg=.9,wear=[gm.dress('#1b1b20','#3a3a46','#2c2c36','dots',low=.55,wide=.9,seed=3),gm.scarf('#141418','#55525e',seed=2,loose=1.15),gm.shoes('shoes03')]),
 'w2':dict(g='female',age={'young':.55,'old':.45},wt={'average':.7,'max':.3},more={**NOSE},skin='middleage_lightskinned_female_diffuse.png',tone=TAN,hood=1,face=dict(fringe=1),brow='005',wear=[gm.dress('#6a1d45','#e0b75c','#d0a044','flowers',low=.6,wide=1.1,coat='#2a2226',seed=5),gm.scarf('#c4b9aa','#7f3049',seed=4,kind='flowers'),gm.shoes('shoes03')]),
 'w3':dict(g='female',age={'young':1},more={'nose/nose-hump-incr':.25},skin='young_lightskinned_female_diffuse.png',tone=FAIR,hood=1,face=dict(fringe=1,lips=(1.05,.8,.8)),brow='006',lash=1,wear=[gm.dress('#b9a68c','#8d7a62','#7d6b55','plain',low=4.0,wide=.35,seed=7),gm.trousers(),gm.scarf('#5f7488','#c9d2da',seed=6,loose=.8),gm.shoes('shoes01')]),
 'w4':dict(g='female',age={'young':.9,'old':.1},more={'nose/nose-hump-incr':.3},skin='young_lightskinned_female_diffuse3.png',tone=TAN,hood=1,face=dict(fringe=1,lips=(1.0,.75,.75)),brow='006',wear=[gm.dress('#0f4f5c','#e8d9a0','#d7bb66','glitter',low=.5,wide=1.2,seed=9,belt_=True),gm.scarf('#0c3d48','#d7bb66',seed=8,kind='stripes',loose=.9),gm.shoes('shoes03')]),
 'b1':dict(g='male',age={'child':.8,'young':.2},skin='young_lightskinned_male_diffuse.png',tone=TAN,face=dict(buzz=.85),brow='006',bg=.5,wear=[wear('male_casualsuit04'),wear('shoes05',(200,200)),hair('short02','#1d1511',size=(260,260)),hr.cut('#1d1511','fwd',.55,.2,seed=7)]),
 'b2':dict(g='male',age={'child':.95,'baby':.05},skin='young_lightskinned_male_diffuse2.png',tone=TAN2,face=dict(buzz=.85),brow='006',bg=.5,wear=[wear('male_casualsuit02',gain=(.9,.55,.45)),wear('shoes06',(200,200)),hair('short01','#15100d',size=(260,260)),hr.cut('#15100d','fwd',.32,.12,seed=8)]),
 'g1':dict(hs=(320,626),g='female',age={'child':.9,'baby':.1},skin='young_lightskinned_female_diffuse.png',tone=TAN,brow='006',bg=.4,face=dict(buzz=.9,bcol='#1a120e'),wear=[gm.dress('#b03a58','#f3d9a8','#f0e0c0','flowers',low=3.0,wide=.75,seed=11,size=(380,340)),gm.trousers('#2b2b33',.15,denim=False,size=(260,190)),gm.shoes('shoes05'),hair('ponytail01','#1a120e',size=(260,260))]),
 'm5':dict(g='male',age={'young':.6,'old':.4},mus={'average':.7,'max':.3},wt={'average':.8,'max':.2},more={**NOSE},skin='middleage_lightskinned_male_diffuse.png',tone=TAN2,face=dict(beard=.55,must=.9,buzz=.85),brow='009',wear=[wear('male_worksuit01'),wear('shoes02',(200,200)),hair('short01',size=(260,260)),hr.cut('#17110d','crop',.24,.11,seed=9,recede=.04),hr.beard(must=.11,beard=.08)]),
}
if __name__=='__main__':
    X=sys.argv[1]=='export' and sys.argv.pop(1)
    for k in sys.argv[1:]:
        V,P=make(T[k]);M=assemble(P)
        if X:export(k,V,M);continue
        preview(k,M);print(k,'height',round(V[np.unique(BF),1].max()/10,3),'tris',len(M['f']),'verts',len(M['p']),[(p.name,len(tri(p.F))) for p in P])
