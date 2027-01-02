#!/usr/bin/env python3
"""No house, shop, public building or yard wall stands on a street, in all four towns at once and against the streets of all of them (one town's street may run through the houses of the next).

  node tools/streets.mjs streets.json; python3 tools/offroad.py streets.json [--dry]      then things.py, and levels.mjs of halabja, khurmal and sadiq

A house is moved a little along its row, or the side of its plot (and if it must be of its walls) that lies on the street is taken off; only what finds no place at all goes. Numbers stay."""
import sys,os,json,math,collections,numpy as np,shapely
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE+'/halabja')
from align import plot,Grid
from clear import base
from shapely.geometry import LineString,Polygon,Point
from shapely.affinity import translate
from shapely.strtree import STRtree
W=HERE+'/../app/src/main/assets/www/map/';G_=json.load(open(sys.argv[1]));R=np.array(G_['R']).reshape(-1,2);dry='--dry' in sys.argv;GAP=.25
CL=[LineString(R[o:o+n]) if n>1 else Point(R[o]) for o,n,*_ in G_['E']];HW=[e[2] for e in G_['E']]
ST=[q.buffer(w,quad_segs=6) for q,w in zip(CL,HW)];SG=[q.buffer(w+GAP,quad_segs=6) for q,w in zip(CL,HW)];T=STRtree(SG)
def hit(p,S=ST):
    j=T.query(p,predicate='intersects');return shapely.union_all([S[k] for k in j]).intersection(p).area if len(j) else 0.
bad=lambda p:hit(p)>.15
TOWN=('sirwan','halabja','khurmal','sadiq');HS={};JS={};g=Grid();PL={};cnt=collections.Counter();far=[]
for D in TOWN:
    HS[D]=json.load(open(W+D+'/houses.json'));JS[D]=json.load(open(W+D+('/places.json' if D=='sirwan' else '/centre.json')))
ALL=[(D,i,h) for D in TOWN for i,h in enumerate(HS[D]) if h and not(D=='sirwan' and i in set(JS[D]['drop']))]+[('add',i,h) for i,h in enumerate(JS['sirwan']['add']) if h]
ALL=[a for a in ALL if min(a[2][5:7])>0]
for D,i,h in ALL:PL[D,i]=plot(h);g.add((D,i),PL[D,i])
def near(p,me):
    s=set()
    for k in g.cells(p):s.update(g.g.get(k,{}))
    s.discard(me);return[PL[k] for k in s if PL[k].intersects(p)]
parts=[(D,qi,ai,Polygon(a['p']).buffer(0)) for D in TOWN for qi,q in enumerate(JS[D]['places']) for ai,a in enumerate(q.get('parts',[])) if len(a['p'])>2];PT=STRtree([p[3] for p in parts])
over=lambda p,me:sum(q.intersection(p).area for q in near(p,me))+sum(parts[k][3].intersection(p).area for k in PT.query(p,predicate='intersects'))
def boxes(h):
    b=[h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2];return([-h[3]/2,h[3]/2,-h[4]/2,h[4]/2] if h[3] else list(b)),b
def made(h,P,B):                                                  # the house again out of the box of its plot and that of its walls
    o=list(h);cx,cz=((P[0]+P[1])/2,(P[2]+P[3])/2) if h[3] else (0,0);c,s=math.cos(h[2]),math.sin(h[2]);o[0]=round(h[0]+c*cx-s*cz,2);o[1]=round(h[1]+s*cx+c*cz,2)
    if h[3]:o[3]=round(P[1]-P[0],2);o[4]=round(P[3]-P[2],2)
    o[5]=round(B[1]-B[0],2);o[6]=round(B[3]-B[2],2);o[10]=round((B[0]+B[1])/2-cx,2);o[7]=round((B[2]+B[3])/2-cz,2);return o
def trim(h):
    P,B=boxes(h);P0,B0=list(P),list(B);a=hit(plot(h),SG)
    for _ in range(70):
        best=None
        for k in range(4):
            Q=list(P);Q[k]+=.2 if k%2==0 else -.2
            if Q[1]-Q[0]<min(4,.8*(P0[1]-P0[0])) or Q[3]-Q[2]<min(4,.8*(P0[3]-P0[2])):continue
            C=[max(B[0],Q[0]),min(B[1],Q[1]),max(B[2],Q[2]),min(B[3],Q[3])]
            if C[1]-C[0]<min(3.6,.8*h[5]) or C[3]-C[2]<min(3.6,.8*h[6]):continue
            n=hit(plot(made(h,Q,C)),SG);lost=(Q[1]-Q[0])*(Q[3]-Q[2])
            lost=(P[1]-P[0])*(P[3]-P[2])-lost+3*((B[1]-B[0])*(B[3]-B[2])-(C[1]-C[0])*(C[3]-C[2]))
            if best is None or (a-n)/(lost+.01)>best[0]:best=((a-n)/(lost+.01),Q,C,n)
        if best is None or best[0]<=0:return None
        _,P,B,a=best
        if a<.05:break
    else:return None
    ar=lambda b:(b[1]-b[0])*(b[3]-b[2]);return 5*(1-ar(P)/ar(P0))+14*(1-ar(B)/ar(B0)),made(h,P,B)
def shift(h,me,top,turn=(0,)):
    c,s=math.cos(h[2]),math.sin(h[2]);own=over(PL[me],me)+.3;best=None
    for t in turn:
        for r in np.arange(.2 if t==0 else 0,top,.2 if top<4 else .5):
            if best and r>=best[0]:break
            for k in range(16):
                a=k*math.pi/8;u,v=math.cos(a)*r,math.sin(a)*r;w=abs(u)+1.6*abs(v)+abs(t)*4
                if best and w>=best[0]:continue
                o=list(h);o[0]=round(h[0]+c*u-s*v,2);o[1]=round(h[1]+s*u+c*v,2);o[2]=round(h[2]+t,4);p=plot(o)
                if hit(p,SG)<.05 and over(p,me)<own:best=(w,o)
    return best
B=[a for a in ALL if bad(PL[a[0],a[1]]) or bad(base(a[2]))]
print('on a street:',dict(collections.Counter(a[0] for a in B)),'of',len(ALL));log=[]
for D,i,h in sorted(B,key=lambda a:-hit(PL[a[0],a[1]])):
    me=(D,i);was=hit(PL[me]);a=shift(h,me,1.6);b=trim(h);how=None
    if a and (not b or a[0]<=max(.5,b[0])):how,o=('moved',a[1])
    elif b and b[0]<4.2:how,o=('cut',b[1])
    else:
        c=shift(h,me,9,(0,.12,-.12,.3,-.3,math.pi/4,-math.pi/4))
        if c:how,o='moved far',c[1]
        elif b and b[0]<8:how,o='cut',b[1]
        else:how,o='gone',None
    cnt[how]+=1;log.append([D,i,how,round(was,1),h[:8],o and o[:8],1 if h[9] else 0]);g.pop(me,PL[me])
    if o is None:
        PL.pop(me)
        if D=='add':JS['sirwan']['add'][i]=None
        else:HS[D][i]=None
        continue
    PL[me]=plot(o);g.add(me,PL[me]);far.append((D,base(o)))
    if D!='sirwan' and D!='add' and len(o)>13:o[13]=None
    h[:]=o
print('houses',dict(cnt));[print('  ',l) for l in log if l[2] in('gone','moved far')]
# ── public buildings
def off(q,r,top=9):                                               # the nearest spot with r metres free round it
    if hit(Point(q).buffer(r))<.05:return q
    for d in np.arange(.2,top,.2):
        for k in range(24):
            v=[round(float(q[0]+math.cos(k*math.pi/12)*d),1),round(float(q[1]+math.sin(k*math.pi/12)*d),1)];p=Point(v).buffer(r)
            if hit(p)<.05 and r>2 and not near(p,None) or hit(p)<.05 and r<=2:return v
    return q
def poly(p):return[[round(x,1),round(z,1)] for x,z in list(p.exterior.coords)[:-1]]
HT=STRtree(list(PL.values()));HP=list(PL.values());pc=collections.Counter();SW=None
for n,(D,qi,ai,p) in enumerate(parts):
    if hit(p)<.3:continue
    q=JS[D]['places'][qi];oth=[x[3] for m,x in enumerate(parts) if m!=n and x[0]==D and x[1]==qi];w=Polygon(q['wall']).buffer(.5) if len(q.get('wall') or[])>2 else None
    def busy(s):return sum(HP[k].intersection(s).area for k in HT.query(s,predicate='intersects'))+sum(x.intersection(s).area for x in oth)+(s.difference(w).area if w else 0)
    was=busy(p)+.5;best=None
    for r in np.arange(.2,7,.3):
        for k in range(24):
            v=(math.cos(k*math.pi/12)*r,math.sin(k*math.pi/12)*r);s=translate(p,*v)
            if hit(s,SG)<.05 and busy(s)<was:best=(r,v,s);break
        if best:break
    j=T.query(p,predicate='intersects');c=p.difference(shapely.union_all([SG[k].buffer(.35) for k in j]));c=max(getattr(c,'geoms',[c]),key=lambda a:a.area);c=c.simplify(.5);c=c.minimum_rotated_rectangle if len(p.exterior.coords)==5 and hit(c.minimum_rotated_rectangle,ST)<.1 and c.minimum_rotated_rectangle.area<c.area*1.25 else c;keep=c.area/p.area
    a=q['parts'][ai]
    if best and (best[0]<2.5 or keep<.8):
        how='moved';a['p']=poly(best[2]);a.update({k:[round(float(v+best[1][m%2]),2) for m,v in enumerate(a[k])] for k in('f','dp') if k in a});a.update({k:[[round(float(v+best[1][m%2]),2) if m<4 else v for m,v in enumerate(e)] for e in a[k]] for k in('n',) if k in a})
        for k in('dome','round','roundtop','flag','board','beds'):
            for e in q.get(k) or[]:
                if p.buffer(.5).contains(Point(e[:2])):e[0]=round(e[0]+best[1][0],1);e[1]=round(e[1]+best[1][1],1)
        if q.get('minaret') and p.buffer(1).contains(Point(q['minaret'][:2])):q['minaret'][0]=round(q['minaret'][0]+best[1][0],1);q['minaret'][1]=round(q['minaret'][1]+best[1][1],1)
    elif keep>.3 and c.area>14:how='cut';a['p']=poly(c)
    else:how='gone';a['_']=1
    pc[how]+=1;print('  ',D,qi,ai,q['k'],q.get('name') or '',how,round(best[0],1) if best and how=='moved' else round(keep,2));parts[n]=(D,qi,ai,Polygon(a['p']).buffer(0))
for D in TOWN:
    for q in JS[D]['places']:
        if q.get('parts'):q['parts']=[a for a in q['parts'] if '_' not in a]
        m=q.get('minaret')
        if m:
            v=off(m[:2],1.9)
            if v!=m[:2]:m[:2]=v;pc['minaret']+=1
# ── pylons, greenhouses
MP={D:json.load(open(W+D+'/map.json')) for D in TOWN}
for D in TOWN:
    for e in MP[D].get('city',MP[D])['pylons']:
        v=off(e[:2],2.6,12)
        if v!=e[:2]:e[:2]=v;pc['pylon']+=1
T_=[]
for t in JS['sirwan']['outer']['tun']:
    l=LineString(t[:2]);b=l.buffer(t[2]/2+.1,cap_style=2)
    if hit(b)<.3:T_.append(t);continue
    c=l.difference(shapely.union_all([ST[k].buffer(t[2]/2+.6) for k in T.query(b)]));c=max(getattr(c,'geoms',[c]),key=lambda a:a.length);pc['greenhouse']+=1
    if c.length>8:T_.append([[round(v,1) for v in c.coords[0]],[round(v,1) for v in c.coords[-1]],*t[2:]])
JS['sirwan']['outer']['tun']=T_
# ── yard walls that run along on a street: back to its edge. Where a street only goes through, js/places.js leaves the gap
for D in TOWN:
    for q in JS[D]['places']:
        w=q.get('wall')
        if not w or len(w)<3:continue
        P=Polygon(w).buffer(0);ring=LineString(w+[w[0]]);j=T.query(P,predicate='intersects')
        if not len(j):continue
        on=ring.intersection(shapely.union_all([ST[k].buffer(-.3) for k in j])).length
        if on<2:continue
        c=P.difference(shapely.union_all([SG[k].buffer(.5) for k in j]));c=max(getattr(c,'geoms',[c]),key=lambda a:a.area).buffer(-.6,join_style=2).buffer(.6,join_style=2);c=max(getattr(c,'geoms',[c]),key=lambda a:a.area).simplify(.6) if not c.is_empty else c
        ok=c.area>.72*P.area and not c.is_empty and len(c.exterior.coords)<30 and all(Polygon(a['p']).buffer(0).difference(c.buffer(.6)).area<2 for a in q.get('parts',[]) if len(a['p'])>2)
        pc['wall set back' if ok else 'wall with gaps']+=1
        if ok:q['wall']=[[round(x,1),round(z,1)] for x,z in list(c.exterior.coords)[:-1]]
print('public',dict(pc))
rest=[(D,i,round(hit(plot(h)),2)) for D in TOWN for i,h in enumerate(HS[D]) if h and not(D=='sirwan' and i in set(JS[D]['drop'])) and min(h[5:7])>0 and (bad(plot(h)) or bad(base(h)))];print('still on a street:',len(rest),rest[:10],'public',sum(hit(Polygon(a['p']).buffer(0))>.5 for D in TOWN for q in JS[D]['places'] for a in q.get('parts',[]) if len(a['p'])>2))
if not dry:
    for D in TOWN:
        json.dump(MP[D],open(W+D+'/map.json','w'),ensure_ascii=False,separators=(',',':'))
        json.dump(HS[D],open(W+D+'/houses.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(JS[D],open(W+D+('/places.json' if D=='sirwan' else '/centre.json'),'w'),ensure_ascii=False,separators=(',',':'))
        q=[p for d,p in far if (d=='add' and D=='sirwan') or d==D]
        if q:
            t=STRtree([p.buffer(.5) for p in q]);v=np.fromfile(W+D+'/trees.bin','<i2').reshape(-1,3);b=np.array([[p.centroid.x,p.centroid.y] for p in q]);keep=np.ones(len(v),bool)
            from scipy.spatial import cKDTree
            o=(0,0) if D=='sirwan' else None
            if o is not None:
                for k in np.nonzero(cKDTree(b).query(v[:,:2]/4)[0]<30)[0]:keep[k]=not len(t.query(Point(v[k,0]/4,v[k,1]/4),predicate='intersects'))
                v[keep].tofile(W+D+'/trees.bin');print('trees out',int((~keep).sum()))
