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

# places.json: land where the rules had put houses that are not there, houses seen there, mosques, and greenhouses (arched tunnels of plastic sheet, as around Sirwan)
from shapely.geometry import Polygon,Point,LineString
P=json.load(open(HERE+'/places.json'));CL=[Polygon(p) for p in P['clear']]
H={d:json.load(open(MAP+d+'/houses.json')) for d in('sadiq','khurmal')};gone=0
for d,L in H.items():
    for i,h in enumerate(L):
        if h and any(c.contains(Point(h[0],h[1])) for c in CL):L[i]=None;gone+=1
px=lambda at,S:(lambda u,v:[round(float(at.split()[0])-S/2+u*S/900,1),round(float(at.split()[1])-S/2+v*S/900,1)])
for at,S,B in P['houses']:
    for u,v,w,h,a in B:
        x,z=px(at,S)(u,v);H[part(x,z)].append([x,z,round(math.radians(a),3),0,0,round(w*S/900,1),round(h*S/900,1),0,1,0,0,3,.5,None])
for d,L in H.items():json.dump(L,open(MAP+d+'/houses.json','w'),ensure_ascii=False,separators=(',',':'))
TUN=[]
for at,S,w,L in P['tunnels']:
    for i,(a,b,c,d) in enumerate(L):TUN.append([px(at,S)(a,b),px(at,S)(c,d),w,2.9,0])
for poly,(dx,dz),gap,w in P['fields']:                                        # rows of tunnels that fill a field, none longer than 50 m
    F=Polygon(poly).buffer(-4);l=math.hypot(dx,dz);dx,dz=dx/l,dz/l;c=F.centroid
    for k in range(-30,31):
        o=(c.x-dz*k*gap,c.y+dx*k*gap);s=F.intersection(LineString([(o[0]-dx*400,o[1]-dz*400),(o[0]+dx*400,o[1]+dz*400)]))
        if s.is_empty or s.length<14:continue
        n=int(s.length//50)+1
        for j in range(n):
            a,b=s.interpolate(s.length*j/n+1.5),s.interpolate(s.length*(j+1)/n-1.5);TUN.append([[round(a.x,1),round(a.y,1)],[round(b.x,1),round(b.y,1)],w,2.9,0])
C=json.load(open(MAP+'sadiq/centre.json'));R=__import__('numpy').fromfile(MAP+'sadiq/roads.bin','<f4').reshape(-1,4)
for name,p,mh in P['mosques']:
    c=[sum(a for a,_ in p)/len(p),sum(b for _,b in p)/len(p)];e=p[0];l=math.dist(e,c);r=R[int(((R[:,0]-c[0])**2+(R[:,1]-c[1])**2).argmin())]
    m=dict(k='mosque',name=name,col={'w':['c',[.7,.63,.48],.3],'y':['c',[.7,.63,.48],.3],'t':[.5,.6,.42]},parts=[{'p':p,'h':5.6,'s':'m','r':0}],minaret=[round(e[0]+(e[0]-c[0])/l*2.6,1),round(e[1]+(e[1]-c[1])/l*2.6,1),mh],at=[round(v,1) for v in c],wh=2.2,pave=[],court=[],road=[round(float(r[0]),1),round(float(r[1]),1)])
    C['places']=[q for q in C['places'] if q['name']!=name]+[m]
C['tun']=TUN;json.dump(C,open(MAP+'sadiq/centre.json','w'),ensure_ascii=False,separators=(',',':'))
print('cleared',gone,'tunnels',len(TUN),'mosques',len(P['mosques']))
