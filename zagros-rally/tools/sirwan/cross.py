# The crossing in the bazaar of Sirwan: the side street gets its median, the zebra crossings and what the 360-degree picture shows round it.
#   cross.py <map folder>       after gate.py; runs once (map.json city.junc). Also puts the gate and the crossing into places.json.
# Frame of the crossing: u to the east-north-east, v along the main street away from the bazaar, metres from (-231,-151).
import sys,json,math,numpy as np
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));C=M['city'];J=json.load(open(W+'places.json'));H=json.load(open(W+'houses.json'))
if C.get('junc'):sys.exit('done before')
R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4).copy();E=M['edges'];N=M['nodes'];O=np.cumsum([0]+[e[3] for e in E]);l=math.hypot(.4695,.8829);ax,az=.4695/l,.8829/l;cx,cz=-231,-151
to=lambda u,v:(cx+u*az+v*ax,cz-u*ax+v*az);fr=lambda x,z:((x-cx)*az-(z-cz)*ax,(x-cx)*ax+(z-cz)*az)
idx={(e[0],e[1]):i for i,e in enumerate(E)}
def seg(a,b):i=idx[a,b];return i,range(O[i],O[i+1])
def setv(a,b,f,hw=None):
    i,r=seg(a,b)
    for k in r:u,v=fr(*R[k][:2]);R[k][:2]=to(u,f(u,v))
    if hw:E[i][4]=hw
A,B=1.3,9.6;ln=lambda u,u0,v0,u1,v1:v0+(v1-v0)*min(1,max(0,(u-u0)/(u1-u0)))
setv(1070,1143,lambda u,v:B+ln(u,45,0,116.8,v-B),2.9);setv(1084,1067,lambda u,v:A,2.9);setv(1137,1084,lambda u,v:A+ln(u,41.8,0,60,v-A),2.9)
for e in((1143,1234),(1234,1286),(1280,1193),(1193,1137)):E[idx[e]][4]=2.9
for e in((1058,1050),(1067,1058)):setv(*e,lambda u,v:A,3.2)
for e in((1051,1065),(1065,1070)):setv(*e,lambda u,v:B,3.2)
i,r=seg(1067,1070);E[i][4]=2.6
for t,k in enumerate(r):R[k][:2]=to(11.4,A+(B-A)*t/(len(r)-1))
i,r=seg(1084,1073);R[r[0]][:2]=to(41.8,A)
def main(a,b,u,v0,v1):
    i,r=seg(a,b);n=len(r)
    for t,k in enumerate(r):R[k][:2]=to(u,v0+(v1-v0)*t/(n-1))
i,r=seg(1051,1057);uv=fr(*R[r[-1]][:2]);main(1050,1051,-7.1,A,B);main(1051,1057,-7.3,B,uv[1]);main(1065,1058,6.6,B,A)
for a,b,m in((1002,1050,-1),(1058,1001,1),(1080,1065,-1)):
    i,r=seg(a,b);k=r[-1] if m<0 else r[0];u=fr(*R[k][:2])[0];R[k][:2]=to(u,B if a==1080 else A)
for n,u,v in((1050,-7.1,A),(1058,6.6,A),(1067,11.4,A),(1051,-7.3,B),(1065,6.6,B),(1070,11.4,B),(1084,41.8,A)):x,z=to(u,v);N[n][0]=round(x,2);N[n][1]=round(z,2)
for a,b in idx:
    i=idx[a,b];r=range(O[i],O[i+1])
    for n,k in((a,r[0]),(b,r[-1])):
        if n in(1050,1058,1067,1051,1065,1070,1084):R[k][:2]=N[n][:2]
# node 1057 lies on edge ends already
def at(a,b,u,v):# distance along an edge of the sample point nearest to (u,v)
    i,r=seg(a,b);p=R[list(r)][:,:2];s=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))];t=np.linspace(0,s[-1],400);q=np.c_[np.interp(t,s,p[:,0]),np.interp(t,s,p[:,1])];x,z=to(u,v);return[i,round(float(t[np.argmin(np.hypot(q[:,0]-x,q[:,1]-z))]),1)]
C['cross']+=[at(1084,1067,17.3,A),at(1070,1143,17.3,B),at(1002,1050,-7,-7.5),at(1058,1001,6.6,-6),at(1057,1075,-8,36.5),at(1080,1065,6.6,36.5)]
C['junc']=1;R.astype('<f4').tofile(W+'roads.bin');json.dump(M,open(W+'map.json','w'),separators=(',',':'),ensure_ascii=False)
# ── places ──
J['gates']=[{'x':973.5,'z':2396.5,'a':[.382,.924],'name':'دەروازەی هەڵەبجە'}]
p=lambda u,v:[round(q,2) for q in to(u,v)]
J['junc']=[{'x':cx,'z':cz,'a':[.4695,.8829],'signs':[
  ['MAHMOOD RICE','market',15.88,16.2,4.45,-90,6.2,1.35],['MAHMOOD RICE','market',24,14.2,4.3,180,7,1.45],['چایخانەی شەعب','tea',-11.9,-2.2,3.62,90,5.4,.85],['Sea ماسی','sea',-17.55,10.7,6.45,90,9.8,1.7],['بازاڕی سیروان','fun',12.6,-27.5,6.6,180,4.4,2.1]]}]
J['shops']['-86']=[{'n':'MAHMOOD RICE','k':'market'}]
for q in J['shops'].get('-1',[]):
    if q and q['n']=='چایخانە':q['n'],q['k']='Sea ماسی','sea'
for q in J['places']:
    if q.get('name')=='چایخانە':q['name']='چایخانەی شەعب';q['at']=p(-20,-3)
J['add'][85][14]['u']=[[4.6,'market',1]]
c=J['bazaar']['cars'];c[:]=[q for q in c if not(abs(fr(q[0],q[1])[0]-10.2)<1.5 and -24<fr(q[0],q[1])[1]<-9)]
yaw=math.atan2(-ax,-az)
c+=[[*p(9.6,v),round(yaw+math.pi*(k%2)+.02*k,3),2] for k,v in enumerate((-24.4,-18.2,-11.8))]
J['rows']+=[['bush',1.8,.42,[p(-.2,-12.5),p(-.2,-58)]],['oak',5.6,.40,[p(-.2,-12),p(-.2,-57)]],['oak',6.5,.36,[p(14.5,-8),p(14.5,-27)]],['oak',7,.36,[p(19,-6.5),p(33,-6.5)]]]
J['junc'][0]['asph']=[[p(*q) for q in g] for g in([[-4.3,2],[3.3,2],[3.3,38.6],[-4.5,38.6]],[[-3.8,-7.4],[3.4,-7.4],[3.4,2],[-3.8,2]],[[9,3.6],[19,3.6],[19,7.4],[9,7.4]])]
json.dump(J,open(W+'places.json','w'),separators=(',',':'),ensure_ascii=False);print('ok',C['cross'][-6:])
