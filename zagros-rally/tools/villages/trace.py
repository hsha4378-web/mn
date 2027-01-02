#!/usr/bin/env python3
"""The villages traced by eye on the satellite picture (Esri World Imagery; only positions and sizes are kept, no picture). Every view here is a square of the map: all houses the
rules had put into it are taken away (null, so that places in the list stay) and the ones seen are put in, as free-standing houses. Run it again after town.py; then offroad and levels.

  python3 tools/villages/trace.py          views.json: [name, middle x, middle z, side in m, [[x, y, w, h, turn in degrees], ... in dots of a 900-dot picture of that square]]
"""
import json,math,os,zlib,glob
HERE=os.path.dirname(os.path.abspath(__file__));MAP=HERE+'/../../app/src/main/assets/www/map/'
H={d:json.load(open(MAP+d+'/houses.json')) for d in('sadiq','khurmal')}
part=lambda x,z:'sadiq' if z<-8192 or x<-4096 else 'khurmal'
V=[v for f in sorted(glob.glob(HERE+'/views*.json')) for v in json.load(open(f))]
inside=lambda h,v:abs(h[0]-v[1])<=v[3]/2 and abs(h[1]-v[2])<=v[3]/2
gone=added=0
for d,L in H.items():
    for i,h in enumerate(L):
        if h and any(inside(h,v) for v in V):L[i]=None;gone+=1
seen=[]
for name,X,Z,S,B in V:
    k=S/900
    for px,py,w,h,a in B:
        x,z=X-S/2+px*k,Z-S/2+py*k
        if any(math.hypot(x-p,z-q)<4 for p,q in seen):continue                # two views that overlap
        seen.append((x,z));r=zlib.crc32(f'{x:.1f},{z:.1f}'.encode())
        H[part(x,z)].append([round(x,2),round(z,2),round(math.radians(a)%(2*math.pi),3),0,0,round(max(w*k,3),1),round(max(h*k,3),1),0,2 if r%7==0 and min(w,h)*k>7 else 1,0,0,r%8,round(.35+(r>>8)%50/100,2),None]);added+=1
for d,L in H.items():json.dump(L,open(MAP+d+'/houses.json','w'),ensure_ascii=False,separators=(',',':'))
print('views',len(V),'taken away',gone,'put in',added)
