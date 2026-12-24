# The end of the row of shops on the side street and the generator across the main road; as told by the person who lives there, checked against the street pictures.
#   fix7.py <map folder>       after fix6.py. Happens once (map.json city.fix7); restore the map before a second run.
import sys,json,numpy as np
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in M['edges']])
if C.get('fix7'):sys.exit('fix7 is already in the map')
U=lambda x,z:(.4695*(x+310)+.8829*(z+260),.8829*(x+310)-.4695*(z+260));X=lambda u,v:(-310+.4695*u+.8829*v,-260+.8829*u-.4695*v)
# the last shop stood in the lane: it goes
a=J['add'][110];s=J['shops']['-111'];assert len(a[14]['u'])==5 and abs(a[5]-17.15)<.01
a[14]['u'].pop(0);s.pop(0);a[5]=round(a[5]-3.43,2);u,v=U(a[0],a[1]);x,z=X(u,v-1.715);a[0],a[1]=round(x,2),round(z,2);end=v-1.715+a[5]/2
# the lane is narrow, two cars just pass; it runs midway between the shop and the house opposite
i=699;E=M['edges'][i];assert E[:2]==[1163,1143];E[4]=2.7
for k in range(O[i],O[i+1]):
    u,v=U(*R[k,:2]);t=min(1,max(0,(u-143)/8))*min(1,max(0,(192-u)/18));R[k,0],R[k,1]=X(u,v+t*max(0,end+3.75-v))
# the generator at the corner of the main road, on the side of the hall
x,z=X(122.6,125.2);J['own'].append(['genc',round(x,2),round(z,2),round(float(np.arctan2(.4695,.8829)),4),8,6.4])
T=np.array(C['trees'],float).reshape(-1,3);g=np.array([U(p,q) for p,q in T[:,:2]]);bad=((abs(g[:,0]-122.6)<5)&(abs(g[:,1]-125.2)<6))|((g[:,0]>146)&(g[:,0]<188)&(g[:,1]>end-.5)&(g[:,1]<140));C['trees']=T[~bad].astype(int).ravel().tolist()
print('shops end at',round(end,2),'trees away',int(bad.sum()),J['own'][-1])
C['fix7']=1;wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J);R.tofile(W+'roads.bin')
