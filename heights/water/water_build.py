"""Water of the Sirwan and Halabja area: OpenStreetMap (dl/water.json) and, from the heights (dl/cop045.tif, dl/cop046.tif), the paths rain water takes.
Writes water.geojson. Game coordinates: x east, z south, in metres, y = real height - 477.4 (joined map of Sirwan and Halabja)."""
import json,math,heapq,numpy as np,rasterio,numba as nb,collections
from shapely.geometry import LineString,MultiLineString,shape
from shapely.ops import unary_union,linemerge,polygonize
from scipy.ndimage import map_coordinates as mc
KX=math.cos(math.radians(35.254))*111320;KY=110850
X=lambda o:(o-45.94)*KX;Z=lambda a:-(a-35.254)*KY
C=np.hstack([rasterio.open(f'dl/cop{e}.tif').read(1) for e in('045','046')])
ht=lambda a,o:float(mc(C,[[(36-a)*3600],[(o-45)*3600]],order=1,mode='nearest')[0])
inside=lambda x,z:-4096<x<8192 and -4096<z<12288
E=json.load(open('dl/water.json'))['elements'];F=[]
fix=lambda s:s.replace('ھ','ه').replace('ه\u200c','ە') if s else s
KIND=[('waterway',{'river':'river','stream':'stream','ditch':'ditch','drain':'drain','canal':'canal','weir':'weir','dam':'dam','waterfall':'waterfall'}),
 ('natural',{'spring':'spring','hot_spring':'spring','water':'water','wetland':'wetland'}),
 ('man_made',{'water_well':'well','borehole':'well','water_tower':'water_tower','water_works':'water_works','wastewater_plant':'wastewater_plant','pumping_station':'pumping_station','reservoir_covered':'covered_reservoir','storage_tank':'storage_tank'}),
 ('amenity',{'drinking_water':'drinking_water','water_point':'drinking_water','fountain':'fountain','watering_place':'drinking_water'}),('landuse',{'reservoir':'water','basin':'water'})]
NOTE={('node',6503808827):'tagged as water works, but the name means Salwar waterfall',('way',1042379032):'tagged as wastewater plant, but the name means Halabja water project: probably drinking water; ask someone local',('node',5306466621):'well at a mosque',}
osml=[]
def add(k,geom,e,pt,extra={}):
    a,o=pt;x,z=X(o),Z(a);h=ht(a,o);t=e.get('tags',{}) if e else {}
    p=dict(kind=k,name=fix(t.get('name:ckb') or t.get('name')),height=round(h,1),game=[round(x,1),round(h-477.4,1),round(z,1)],in_game_map=inside(x,z),source='osm' if e else 'computed from heights')
    if e:p['osm']=e['type']+'/'+str(e['id']);n=NOTE.get((e['type'],e['id']));p.update({'note':n} if n else {});p.update({q:t[q] for q in('intermittent','water','width','tunnel') if q in t})
    p.update(extra);F.append(dict(type='Feature',properties={q:v for q,v in p.items() if v is not None},geometry=geom))
for e in E:
    t=e.get('tags',{});k=None
    for key,m in KIND:
        if t.get(key) in m:k=m[t[key]];break
    if not k or t.get('name')=='Swimmingpool':continue
    if e['type']=='node':
        if t.get('place'):continue
        add(k,dict(type='Point',coordinates=[e['lon'],e['lat']]),e,(e['lat'],e['lon']))
    elif e['type']=='way':
        g=[[round(q['lon'],6),round(q['lat'],6)] for q in e['geometry']];c=g[len(g)//2]
        if k in('river','stream','ditch','drain','canal'):osml.append((k,g));add(k,dict(type='LineString',coordinates=g),e,(c[1],c[0]))
        elif g[0]==g[-1] and len(g)>3:c=shape(dict(type='Polygon',coordinates=[g])).centroid;add(k,dict(type='Polygon',coordinates=[g]),e,(c.y,c.x))
        else:add(k,dict(type='LineString',coordinates=g),e,(c[1],c[0]))
    elif k in('water','wetland') : # multipolygons; the lines of river relations are already there as ways
        L={'outer':[],'inner':[]}
        for m in e['members']:
            if m.get('geometry'):L[m['role'] if m['role']=='inner' else 'outer'].append([(q['lon'],q['lat']) for q in m['geometry']])
        P=[unary_union(list(polygonize(unary_union([LineString(l) for l in L[r]])))) if L[r] else None for r in('outer','inner')]
        g=P[0].difference(P[1]) if P[1] is not None else P[0]
        if g.is_empty:print('not closed',e['id'],t.get('name'));continue
        g=g.simplify(.00005);c=g.representative_point();add(k,json.loads(json.dumps(g.__geo_interface__)),e,(c.y,c.x))
# ── where rain water runs: heights, OSM watercourses cut 15 m deep, holes filled from the edge, each cell drains to its lowest neighbour
r0,c0=2160,2700;H=C[r0:r0+1261,c0:c0+1801].astype('f8');n,m=H.shape
for k,g in osml:
    for (a,b),(c,d) in zip(g,g[1:]):
        s=max(2,int(max(abs(a-c),abs(b-d))*3600*2)+1);i=np.round((35.4-np.linspace(b,d,s))*3600).astype(int);j=np.round((np.linspace(a,c,s)-45.75)*3600).astype(int);q=(i>=0)&(j>=0)&(i<n)&(j<m);H[i[q],j[q]]=C[r0:r0+n,c0:c0+m][i[q],j[q]]-15
@nb.njit
def flow(H):
    n,m=H.shape;F=H.copy();to=np.full(n*m,-1,np.int64);seen=np.zeros((n,m),np.bool_);h=[(0.0,0)];h.pop();order=np.empty(n*m,np.int64);k=0
    for i in range(n):
        for j in range(m):
            if i in(0,n-1) or j in(0,m-1):heapq.heappush(h,(H[i,j],i*m+j));seen[i,j]=True
    while h:
        v,c=heapq.heappop(h);order[k]=c;k+=1;i,j=c//m,c%m
        for a in(-1,0,1):
            for b in(-1,0,1):
                y,x=i+a,j+b
                if y<0 or x<0 or y>=n or x>=m or seen[y,x]:continue
                seen[y,x]=True;F[y,x]=max(H[y,x],v+1e-5);to[y*m+x]=c;heapq.heappush(h,(F[y,x],y*m+x))
    A=np.ones(n*m)
    for q in range(n*m-1,-1,-1):
        c=order[q]
        if to[c]>=0:A[to[c]]+=A[c]
    return to,A
to,A=flow(H);cell=KX/3600*KY/3600/1e6;A=A*cell;on=A>=.7
osmu=unary_union([LineString([(X(a),Z(b)) for a,b in g]) for _,g in osml]);near=osmu.buffer(75)
wat=unary_union([shape(f['geometry']).buffer(.0006) for f in F if f['properties']['kind']=='water'])
import shapely
idx=np.where(on)[0];lon=45.75+(idx%m)/3600;lat=35.4-(idx//m)/3600;shapely.prepare(near);shapely.prepare(wat)
free=~shapely.contains_xy(near,X(lon),Z(lat))&~shapely.contains_xy(wat,lon,lat);keep=np.zeros(n*m,bool);keep[idx[free]]=True
up=np.bincount(to[keep&(to>=0)],minlength=n*m)
nl=0;Ltot=0
for s in np.where(keep&(up!=1))[0]:
    p=[s];c=to[s]
    while c>=0:
        p.append(c)
        if not keep[c] or up[c]!=1:break
        c=to[c]
    if len(p)<8:continue
    p=np.array(p);xy=np.c_[45.75+(p%m)/3600,35.4-(p//m)/3600];q=xy.copy()
    for _ in range(3):q[1:-1]=(q[:-2]+2*q[1:-1]+q[2:])/4
    g=[[round(a,6),round(b,6)] for a,b in LineString(q).simplify(.00006).coords];c=g[len(g)//2];nl+=1;Ltot+=LineString([(X(a),Z(b)) for a,b in g]).length
    add('drainage_path',dict(type='LineString',coordinates=g),None,(c[1],c[0]),{'catchment_km2':round(float(A[p[-2]]),1)})
print('computed paths',nl,'km',round(Ltot/1000))
json.dump(dict(type='FeatureCollection',features=F),open('water.geojson','w'),ensure_ascii=False,separators=(',',':'))
print(collections.Counter(f['properties']['kind'] for f in F));print('in game map',collections.Counter(f['properties']['kind'] for f in F if f['properties']['in_game_map']))
# ── what the game has already
R=[]
for t in('sirwan','halabja'):
    M=json.load(open(f'dl/{t}_map.json'));r=np.fromfile(f'dl/{t}_rivers.bin','<f4').reshape(-1,3);o=0
    for w,k in M['rivers']:R.append(LineString(r[o:o+k,:2]));o+=k
G=unary_union(R).buffer(30);box=shapely.box(-4096,-4096,0,0).union(shapely.box(-4096,-4096,4096,4096)).union(shapely.box(0,4096,8192,12288));full=shapely.box(-4096,-4096,8192,12288)
for k in('river','stream','ditch','drain'):
    U=unary_union([LineString([(X(a),Z(b)) for a,b in g]) for q,g in osml if q==k]).intersection(full);print(k,'km in map rectangle',round(U.length/1000,1),'not in game',round(U.difference(G).length/1000,1),'of that inside the two town squares',round(U.difference(G).intersection(box).length/1000,1))
for f in F:
    p=f['properties']
    if p['in_game_map'] and p['kind'] not in('stream','river','ditch','drain','drainage_path','water'):print(p['kind'],p.get('name'),p['game'],p['height'],p.get('note',''))
