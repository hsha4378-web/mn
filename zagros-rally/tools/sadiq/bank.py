# middle line of the highway from both carriageways
import json,numpy as np
from scipy import ndimage as ni
d=json.load(open('../line.json'));go,bk,br=[np.array(d[k]) for k in('go','bk','br')]
def rs(P,st):
    P=P[np.r_[True,np.hypot(*np.diff(P,axis=0).T)>.05]];s=np.r_[0,np.cumsum(np.hypot(*np.diff(P,axis=0).T))];t=np.arange(0,s[-1],st);return np.c_[np.interp(t,s,P[:,0]),np.interp(t,s,P[:,1])]
G=rs(go,10)[:-12];B=rs(bk,4)
M=[];gap=[]
for g in G:
    q=B[np.argmin(np.hypot(*(B-g).T))];l=np.hypot(*(q-g));gap.append(l);M.append((g+q)/2 if l<32 else g)
M=ni.gaussian_filter1d(np.array(M),3,axis=0,mode='nearest');gap=np.array(gap);print('gap',np.percentile(gap,[0,5,50,95,100]).round(1));L=rs(M,50);s=np.arange(len(L))*50.;T=s[-1]
H=6.5;sm=lambda t:(lambda t:t*t*(3-2*t))(np.clip(t,0,1));h=H*sm((T-s-70)/330)*sm(s/300)      # down to the level of the great roundabout, and to the edge of the map
k=int(np.argmin(np.hypot(*(L-[-11165,-13085]).T)));h*=sm((s-s[k]-60)/700)      # in the west it comes down before the two roundabouts
print('roundabout at',s[k])
out=dict(note='the highway stands on a bank of soil (the player): middle line [x, z, how high]; the street to Said Sadiq keeps to the ground',lines=[[[round(float(x)),round(float(z)),round(float(q),1)] for (x,z),q in zip(P,Q)] for P,Q in((L,h),)])
json.dump(out,open('/home/user/mn/zagros-rally/tools/sadiq/bank.json','w'),separators=(',',':'));print([len(l) for l in out['lines']],out['lines'][0][:3],out['lines'][0][-12:])
f='/home/user/mn/zagros-rally/app/src/main/assets/www/map/khurmal/map.json';M=json.load(open(f));M['bank']=dict(lines=out['lines']);json.dump(M,open(f,'w'),ensure_ascii=False,separators=(',',':'))
