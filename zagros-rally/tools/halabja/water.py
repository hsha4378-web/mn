# Streams, springs and a waterfall around Halabja, added to the finished map of tools/halabja/join.py (run it again after join.py).
#   python3 tools/halabja/water.py water.geojson
# water.geojson: water of the area from OpenStreetMap (branch claude/quirky-bohr-z075iv, heights/water); © OpenStreetMap contributors, ODbL.
# Only what somebody mapped is taken: not the drainage paths computed from heights, not covered drains. What a town's map already has stays as it is.
import json,sys,numpy as np
from scipy.spatial import cKDTree
from scipy.ndimage import gaussian_filter1d,map_coordinates
W='app/src/main/assets/www/map/';SW,HA=W+'sirwan/',W+'halabja/';KX=np.cos(np.radians(35.254))*111320
def rd(d,m,n=None):
    v=np.fromfile(d+'rivers.bin','<f4').reshape(-1,3);o=0;L=[]
    for w,k in m['rivers'][:n]:L.append((w,v[o:o+k]));o+=k
    return L
a,b=json.load(open(SW+'map.json')),json.load(open(HA+'map.json'));w0=b.setdefault('w0',[len(b['rivers']),len(b['lakes']),len(b['towns'])])
SR,HR=rd(SW,a),rd(HA,b,w0[0]);b['lakes']=b['lakes'][:w0[1]];b['towns']=b['towns'][:w0[2]]
h=np.cumsum(np.fromfile(HA+'h.bin','<i2').reshape(1024,768).astype('i4'),1)*.05;h[:512,:512]=np.cumsum(np.fromfile(SW+'h.bin','<i2').reshape(512,512).astype('i4'),1)*.05
alt=lambda p:map_coordinates(h,[(p[:,1]+4096)/16-.5,(p[:,0]+4096)/16-.5],order=1,mode='nearest')
old=np.concatenate([p for _,p in SR+HR]);K=cKDTree(old[:,:2])
hs=lambda J:J if isinstance(J,list) else J['houses']
HO=cKDTree(np.array([q[:2] for d in(SW,HA) for q in hs(json.load(open(d+'houses.json'))) if q]))
RO=cKDTree(np.concatenate([np.fromfile(d+'roads.bin','<f4').reshape(-1,4)[:,:2] for d in(SW,HA)]))
F=json.load(open(sys.argv[1]))['features'];new=[]
for f in F:
    p=f['properties']
    if p['kind'] not in('stream','ditch') or p.get('tunnel'):continue
    c=np.array(f['geometry']['coordinates']);c=np.c_[(c[:,0]-45.94)*KX,(35.254-c[:,1])*110850];s=np.r_[0,np.cumsum(np.hypot(*np.diff(c,axis=0).T))];n=max(4,int(s[-1]/12));t=np.linspace(0,s[-1],n+1);q=np.c_[np.interp(t,s,c[:,0]),np.interp(t,s,c[:,1])]
    d,j=K.query(q);ok=(d>18)&(HO.query(q)[0]>20)&(q[:,0]>-4090)&(q[:,0]<8186)&(q[:,1]>-4090)&(q[:,1]<12282);i=0
    while i<len(q):
        if not ok[i]:i+=1;continue
        e=i
        while e+1<len(q) and ok[e+1]:e+=1
        r=q[i:e+1];ends=[None,None]
        # where it meets a stream that is there already, it runs into its water
        if i and d[i-1]<=18:ends[0]=old[j[i-1]];r=np.r_[ends[0][None,:2],r]
        if e+1<len(q) and d[e+1]<=18:ends[1]=old[j[e+1]];r=np.r_[r,ends[1][None,:2]]
        if len(r)>6 and (d[i:e+1]>30).sum()>5:
            y=alt(r);turn=y[0]<y[-1]
            if turn:r,y,ends=r[::-1],y[::-1],ends[::-1]
            y=gaussian_filter1d(np.minimum.accumulate(y),5,mode='nearest')-1.9;u=np.linspace(0,1,len(y));k=min(10,len(y)//2)
            for z,v in enumerate(ends):
                if v is not None:
                    g=np.zeros(len(y));g[:k]=1-np.arange(k)/k;y=y+(v[2]-(y[-1] if z else y[0]))*(g[::-1] if z else g)
            hd=HO.query(r)[0];rdist=RO.query(r)[0];new.append((1.2 if p['kind']=='ditch' else 2.4 if p.get('intermittent')!='yes' else 1.6,np.c_[r,y]))
            print(p['kind'],p.get('name',''),p['osm'],len(r)*12,'m, y',y[0].round(1),y[-1].round(1),'| houses nearer than 14 m:',int((hd<14).sum()),'| beside a street:',int((rdist<6).sum()),'| cut deepest',float((alt(r)-y).max().round(1)))
        i=e+1
# the waterfall: the stream that passes it drops over a ledge there, as far as the valley falls in the next 45 m; the water below runs on level
b['falls']=[]
for f in F:
    if f['properties']['kind']!='waterfall' or f['properties']['in_game_map'] is not True:continue
    X=np.array(f['properties']['game'])[[0,2]];i,k,d=min(((i,k,float(np.hypot(*(q[:2]-X)))) for i,(_,p) in enumerate(HR+new) for k,q in enumerate(p)),key=lambda t:t[2]);LL=HR+new;w,p=LL[i]
    if d>25 or not 4<k<len(p)-8:continue
    p=p.astype('f8');p=p if p[0,2]>p[-1,2] else p[::-1];k=int(np.hypot(*(p[:,:2]-X).T).argmin());n=4;lo=p[k+n,2]+.12;v=p[k+1,:2]-p[k,:2];v/=np.hypot(*v);e=p[k].copy();e[:2]+=v*1.3;e[2]=lo;p[k+1:k+n,2]=np.linspace(lo-.02,p[k+n,2]+.02,n-1);p[k-3:k+1,2]=np.linspace(p[k-3,2],p[k,2]+.5,4)
    top=p[k,2];p=np.insert(p,k+1,e,0);b['falls'].append([round(float(q),2) for q in(p[k,0]+v[0]*.5,p[k,1]+v[1]*.5,top,lo,v[0],v[1],w+.3)]);print('waterfall',b['falls'][-1],'falls',round(top-lo,1),'m')
    if i<len(HR):HR[i]=(w,p)
    else:new[i-len(HR)]=(w,p)
L=HR+new;b['rivers']=[[w,len(p)] for w,p in L];np.concatenate([p for _,p in L]).astype('<f4').tofile(HA+'rivers.bin')
def dense(L):
    return cKDTree(np.concatenate([np.linspace(a,b,max(2,int(np.hypot(*(b-a)))))for p in L for a,b in zip(p[:-1],p[1:])]))
WL=dense([p[:,:2] for _,p in SR+L]);r_=[]
for d,m in((SW,a),(HA,b)):
    v=np.fromfile(d+'roads.bin','<f4').reshape(-1,4)[:,:2];o=0
    for e in m['edges']:r_.append(v[o:o+e[3]]);o+=e[3]
RL=dense(r_)
# springs: a small round basin of stone, full of water, and the name on the map
nm=lambda s:s.strip()
for f in F:
    p=f['properties']
    if not p.get('name') or p['kind'] not in('spring','waterfall'):continue
    x,_,z=p['game'];X=(x,z)
    if not(-4096<x<8192 and -4096<z<12288):continue
    if any('\u0621'<=c<='\u06d5' for c in p['name']):
        rx,rz=np.concatenate([np.fromfile(HA+'roads.bin','<f4').reshape(-1,4)[:,:2]])[cKDTree(np.fromfile(HA+'roads.bin','<f4').reshape(-1,4)[:,:2]).query([x,z])[1]];b['towns'].append([nm(p['name']),x,z,0,60,'p',round(float(rx),1),round(float(rz),1)])
    if p['kind']=='spring':# the basin stands on the most level free spot near by, off the street and the stream
        c=[(x+r*np.cos(t),z+r*np.sin(t)) for r in np.arange(0,34,1.5) for t in np.arange(16)*np.pi/8];c=[q for q in c if WL.query(q)[0]>15 and RL.query(q)[0]>8];x,z=min(c,key=lambda q:(lambda y:(y.max()-y.min())*4+np.hypot(q[0]-p['game'][0],q[1]-p['game'][2])*.12)(alt(np.array([[q[0]+4*np.cos(t),q[1]+4*np.sin(t)] for t in np.arange(8)*np.pi/4]))))
    q=np.array([[x+r*np.cos(t),z+r*np.sin(t)] for t in np.arange(12)*np.pi/6 for r in[2.4]]);y=alt(q);print(p['kind'],p['name'],x,z,'ground',y.min().round(2),y.max().round(2),'nearest stream',round(float(K.query([x,z])[0]),1),'street',round(float(RO.query([x,z])[0]),1),'steepest fall in 60 m',[float((alt(np.array([[x+60*np.cos(t),z+60*np.sin(t)]]))-alt(np.array([[x,z]])))[0].round(1)) for t in np.arange(8)*np.pi/4])
    if p['kind']=='spring':b['lakes'].append(dict(h=round(float(y.max())+.12,2),r=np.round(q,2).tolist(),i=[]))
json.dump(b,open(HA+'map.json','w'),ensure_ascii=False,separators=(',',':'))
print(len(new),'streams,',round(sum(len(p) for _,p in new)*12/1000,1),'km')
