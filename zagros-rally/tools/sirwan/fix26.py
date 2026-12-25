# Told by the owner of the game: the houses of an alley have to stand on one level. The elevation data carry false bumps of a metre or so, a few tens of metres wide: inside the town they are smoothed away,
# for the ground (h.bin) and the roads (roads.bin, the crossings in map.json) alike. The true slope of the town stays, and so does everything at the streams and outside.
#   fix26.py <map folder>       after fix25.py. Happens once (map.json city.fix26). js/map.js then puts the houses of a row on common levels.
import sys,json,math,numpy as np
from scipy.ndimage import gaussian_filter,distance_transform_edt,map_coordinates
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));C=M['city'];J=json.load(open(W+'places.json'));H=json.load(open(W+'houses.json'))
if C.get('fix26'):sys.exit('fix26 is already in the map')
C['fix26']=1;n,m=M['H'],M['W'];assert M['C']==16
q=np.fromfile(W+'h.bin','<i2').reshape(n,m).cumsum(1,dtype='<i2');Q=q*.05
R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);V=np.fromfile(W+'rivers.bin','<f4').reshape(-1,3)
at=lambda x,z:np.array([(np.asarray(z,float)-M['z0'])/16-.5,(np.asarray(x,float)-M['x0'])/16-.5])
S=lambda F,x,z:map_coordinates(F,at(x,z),order=1,mode='nearest')
ss=lambda a,b,v:(lambda t:t*t*(3-2*t))(np.clip((v-a)/(b-a),0,1))
P=np.array([h[:2] for h in H if h and h[3]>0]);o=np.zeros((n,m));i=np.round(at(P[:,0],P[:,1])).astype(int);np.add.at(o,(i[0],i[1]),1)
town=gaussian_filter(o,4)*32*math.pi>=12
r=np.ones((n,m));p=np.concatenate([V[:,:2],R[R[:,3]>.02][:,:2]]);i=np.clip(np.round(at(p[:,0],p[:,1])).astype(int),0,n-1);r[i[0],i[1]]=0
w=(1-ss(20,260,distance_transform_edt(~town)*16))*ss(25,110,distance_transform_edt(r)*16)
d=gaussian_filter(Q,5)-Q;D=w*1.6*np.tanh(d/1.6)
# the block of the owner's house (338-390): its back street is as good as level with the front one
zz,xx=np.mgrid[0:n,0:m]*16.+8;xx+=M['x0'];zz+=M['z0'];hump=lambda x,z,a:a*np.exp(-((xx-x)**2+(zz-z)**2)/3200)
D+=hump(-203,-724,.85)+hump(-201,-672,-1.0)
new=np.round((Q+D)/.05).astype(np.int64);assert abs(new).max()<32768
rw=S(w,R[:,0],R[:,1]);own=R[:,2]-S(Q,R[:,0],R[:,1]);keep=np.where(np.abs(own)<.5,1-.7*rw,1)
R2=R.copy();R2[:,2]=S(Q+D,R[:,0],R[:,1])+own*keep
def node(x,z,y):
    a=y-S(Q,[x],[z])[0];k=1-.7*S(w,[x],[z])[0] if abs(a)<.5 else 1
    return round(float(S(Q+D,[x],[z])[0]+a*k),2)
for v in M['nodes']:v[2]=node(*v)
# the ground of that block: one plane for the houses, one for the gardens behind them, each along its street
q=next(o for o in J['own'] if o[0]=='pad');c,s=math.cos(q[3]),math.sin(q[3]);X,Z=R2[:,0]-q[1],R2[:,1]-q[2];a,b=X*c-Z*s,X*s+Z*c
def plane(v0,v1):
    k=(np.abs(a)<24)&(b>v0)&(b<v1)&(R[:,3]<.02);g=np.polyfit(a[k],R2[k,2],1);print('street',round(g[1],2),round(g[0],4),'n',k.sum());return[round(g[1]+.02,3),round(g[0],5)]
F=plane(20,27);G=plane(-30,-20);O=[]
for o in J['own']:
    if o is not q:O.append(o);continue
    for v,l,h in((7.5,25,F),(-12.6,14.6,G)):O.append(['pad',round(q[1]+s*v,2),round(q[2]+c*v,2),q[3],44,l,h])
J['own']=O;json.dump(J,open(W+'places.json','w'),ensure_ascii=False,separators=(',',':'))
np.diff(new,axis=1,prepend=0).astype('<i2').tofile(W+'h.bin');R2.astype('<f4').tofile(W+'roads.bin')
json.dump(M,open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'))
print('fix26: ground changed by up to',round(float(np.abs(D).max()),2),'m, mean in town',round(float(np.abs(D[town]).mean()),2))
