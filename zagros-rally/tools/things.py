#!/usr/bin/env python3
"""Nothing small stands on a street either: flags, statues, boards, masts, tanks, round towers, lamps of public places, blocks, whole monuments; carts, trees and people of the bazaars. What stands on one moves to the nearest free spot
(off every street, out of every house and public building); a cart, tree or person that finds none within 2 m goes.

  node tools/streets.mjs streets.json; python3 tools/offroad.py streets.json; python3 tools/things.py streets.json [--dry]      then levels.mjs of halabja, khurmal and sadiq, sadiq/clearbank.mjs"""
import sys,os,json,math,collections,numpy as np,shapely
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE+'/halabja')
from align import plot
from shapely.geometry import LineString,Polygon,Point
from shapely.strtree import STRtree
W=HERE+'/../app/src/main/assets/www/map/';G_=json.load(open(sys.argv[1]));R=np.array(G_['R']).reshape(-1,2);dry='--dry' in sys.argv
ST=[(LineString(R[o:o+n]) if n>1 else Point(R[o])).buffer(w,quad_segs=6) for o,n,w,*_ in G_['E']];T=STRtree(ST)
TOWN=('sirwan','halabja','khurmal','sadiq');F={D:W+D+('/places.json' if D=='sirwan' else '/centre.json') for D in TOWN};JS={D:json.load(open(F[D])) for D in TOWN}
BL=[plot(h) for D in TOWN for h in json.load(open(W+D+'/houses.json')) if h and min(h[5:7])>0]+[Polygon(a['p']).buffer(0) for D in TOWN for q in JS[D]['places'] for a in q.get('parts',[]) if len(a['p'])>2];BT=STRtree(BL);cnt=collections.Counter()
def street(x,z):                                                  # metres to the next street, 0 on one
    p=Point(x,z);j=T.query(p,'dwithin',6);return min((ST[k].distance(p) for k in j),default=9)
def house(x,z,r):return len(BT.query(Point(x,z).buffer(r),predicate='intersects'))>0
def shift(P,top,gap=.25,own=False):                               # P: [x, z, radius]; the smallest way by which all of them are free, None: they are already
    if all(street(x,z)>=r+.02 or street(x,z)>0 and street(x,z)>=min(r,.3) for x,z,r in P):return None
    for d in np.arange(.2,top,.2):
        for k in range(24):
            u,v=math.cos(k*math.pi/12)*d,math.sin(k*math.pi/12)*d
            if all(street(x+u,z+v)>=r+gap for x,z,r in P) and (own or not any(house(x+u,z+v,r) for x,z,r in P)):return u,v
    return 0,0
RAD=dict(flag=.15,board=1.,statue=1.4,lmast=1.5,wtank=1.3,blocks=.6,lights=.2)
for D in TOWN:
    for q in JS[D]['places']:
        for k,r in RAD.items():
            for e in q.get(k) or []:
                s=shift([[e[0],e[1],r]],14 if k in('flag','statue') else 9)
                if s is None:continue
                cnt[k if s!=(0,0) else k+' STAYS']+=1;print('  ',D,q['k'],q.get('name') or '',k,e[:2],'->',[round(float(v),1) for v in s]);e[0]=round(float(e[0]+s[0]),1);e[1]=round(float(e[1]+s[1]),1)
        for k in('round','roundtop'):
            for e in q.get(k) or []:
                s=shift([[e[0],e[1],e[2]+.15]],6,.1,True)
                if s:cnt[k]+=1;print('  ',D,q['k'],k,e[:3],s);e[0]=round(float(e[0]+s[0]),1);e[1]=round(float(e[1]+s[1]),1)
        for k in('tower','minaret'):
            if q.get(k):
                s=shift([[q[k][0],q[k][1],1.2]],9,.1,k=='minaret')
                if s:cnt[k]+=1;print('  ',D,q['k'],k,q[k][:2],s);q[k][0]=round(float(q[k][0]+s[0]),1);q[k][1]=round(float(q[k][1]+s[1]),1)
        if q.get('blk') and not any(len(a) for a in q.get('parts') or []):
            s=shift([[e[0],e[1],max(e[2],min(e[3],e[2]*2))/2] for e in q['blk']],16)
            if s:
                cnt['monument']+=1;print('  ',D,q['k'],q.get('name') or '','blk',q['blk'][0][:2],s)
                for e in q['blk']:e[0]=round(float(e[0]+s[0]),2);e[1]=round(float(e[1]+s[1]),2)
    B=JS[D].get('bazaar') if D=='sirwan' else JS[D]
    if B:
        for k,i,r,top in(('pr',1,.35,2),('sp',0,.15,2),('tr',1,.25,1.5)):
            L=[]
            for e in B.get(k) or []:
                s=shift([[e[i],e[i+1],r]],top,.05)
                if s==(0,0):cnt[k+' gone']+=1;continue
                if s:cnt[k+' moved']+=1;e[i]=round(float(e[i]+s[0]),2);e[i+1]=round(float(e[i+1]+s[1]),2)
                L.append(e)
            if k in B:B[k]=L
print(dict(cnt))
if not dry:
    for D in TOWN:json.dump(JS[D],open(F[D],'w'),ensure_ascii=False,separators=(',',':'))
