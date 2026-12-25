# The hospital Shahid Amjad as the owner of the game knows it: its gate opens on the main road, not on the lane of the houses. With it the whole ground is drawn again from the
# satellite picture: the green round court in the middle, the paved forecourt, the red and white mast, the vegetable field, the trees along the wall, the two staff houses in the south-west.
# The wall in the picture (April 2025) shows no gap, so where exactly the gate stands (before the front door, opposite the side street) is a guess.
#   fix35.py <map folder>       after fix34.py, before housenos.py. Happens once (map.json city.fix35).
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');J=rd('places.json');C=M['city']
if C.get('fix35'):sys.exit('fix35 is already in the map')
C['fix35']=1;E=M['edges'];N=M['nodes'];R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);O=np.cumsum([0]+[e[3] for e in E]);P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[C['sf'][O[i]:O[i+1]] for i in range(len(E))]
q=next(p for p in J['places'] if p['k']=='hospital');A=(597.7,699.7);d=(.4395,.8982);n=(.8982,-.4395);G=(616.2,737.5)      # n: from the wall to the main road
w=lambda s,o:[round(G[0]+d[0]*s+n[0]*o,2),round(G[1]+d[1]*s+n[1]*o,2)]                                                           # s along the wall, o outwards
# ── the drive between the main road and the gate; it crosses the footpath ──
node=lambda x,z,y:(N.append([round(x,2),round(z,2),round(y,2)]),len(N)-1)[1]
def near(k,p):
    b=None
    for i,e in enumerate(E):
        if e[2]!=k or e[3]<2:continue
        l=shapely.LineString(P[i][:,:2]);t=l.distance(shapely.Point(p))
        if b is None or t<b[0]:b=(t,i,l.project(shapely.Point(p)))
    return b
def split(i,s):
    p=P[i];at=np.r_[0,np.cumsum(np.hypot(*np.diff(p[:,:2],axis=0).T))];v=np.array([np.interp(s,at,p[:,k]) for k in range(4)],'f4');j=int(np.searchsorted(at,s));lo=j-1 if s-at[j-1]<2.5 and j>1 else j;hi=j+1 if at[j]-s<2.5 and j<len(p)-1 else j
    m=node(*map(float,v[[0,1,2]]));a,b,k,_,hw,one=E[i];E.append([m,b,k,0,hw,one]);P.append(np.vstack([v,p[hi:]]));S.append(S[i][0]*len(P[-1]));P[i]=np.vstack([p[:max(lo,1)],v]);S[i]=S[i][0]*len(P[i]);E[i][1]=m
    for c in C['cross']:
        if c[0]==i and c[1]>s:c[0]=len(E)-1;c[1]=round(c[1]-s,1)
    return m
_,i,s=near(3,w(0,26));main=split(i,s);_,i,s=near(1,w(0,17));path=split(i,s);y=N[path][2];gate=node(*w(0,.9),y-.05)
def lay(a,b,k,hw,sf):
    p,r=np.array(N[a]),np.array(N[b]);m=max(2,round(math.hypot(*(r-p)[:2])/6)+1);t=np.linspace(0,1,m)[:,None];v=p+(r-p)*t;E.append([a,b,k,m,hw,0]);P.append(np.c_[v,np.zeros(m)].astype('f4'));S.append(sf*m)
lay(gate,path,2,3.1,'0');lay(path,main,2,3.1,'0')
for e,p in zip(E,P):e[3]=len(p)
# ── the ground of the hospital ──
q['wall']=[[533.5,735],[597.7,699.7],[634.7,775.3],[592.4,799],[583.4,779.4],[563.2,790.3],[550.6,768]];q['gate']=[list(G)];q['road']=w(0,25);q['at']=[583,742];q['trees']=[];q['roundtop']=[];q['flag']=[]
q['pave']=[dict(p=[w(-3.2,-.2),w(3.2,-.2),w(5.5,-6),w(9,-15.5),[602.6,749.8],[604.6,747.2],[592.9,731.2],[584.3,717],[587,715.4],[596,727.5],w(-5.5,-6)],k='c'),dict(p=[[562,727.4],[563.5,740.2],[568.3,744.4],[570.6,752.6],[557,753.5],[549,734]],k='c')]
q['parts']=[
 dict(p=[[563.5,728.7],[583.5,717.5],[592.5,732],[583.7,737],[580,730],[572,734],[568,741],[563.5,740]],h=7.4,s='o',r=1,dp=[588.4,725.2],f=G),
 dict(p=[[568.5,744.2],[575,744],[583.7,737],[592.5,732],[603.5,747.5],[596,752.2],[591.3,745.8],[585.2,749.2],[586,751.3],[573.5,756.2],[571,752.5],[571.5,746]],h=4.4,s='o',r=1,dp=[597.4,739],f=G,nm=1),
 dict(p=[[563.5,740],[568,741],[571.5,746],[568.5,744.2]],h=4.4,s='o',r=1),
 dict(p=[[535.2,736.7],[543.5,729.7],[547.7,733.3],[556,754.2],[545.2,756.7]],h=4,s='h',r=2,f=[566,742]),
 dict(p=[[552.5,756.3],[557.5,756.3],[557.5,760.3],[552.5,760.3]],h=3,s='l',r=1,f=[566,758])]
q['beds']=[[577.2,738.3,3.3],[560.8,733.8,2.2]];q['tower']=[608.6,731.2,21]
q['crops']=[dict(p=[[600.5,756],[616,747.6],[626.5,768.5],[611,776.6]],a=[.89,-.456]),dict(p=[[590.5,762],[599.5,757],[609.5,777],[600.5,781.8]],a=[.89,-.456])]
q['cars']=[[*w(3.6,-11.5),-1.115,3],[*w(-3.8,-9),2.03]];q['lights']=[[602.5,724.5],[*w(6.6,-5.2)],[594.5,722.5],[606.5,753]]
q['hedge']=[['bush',1.7,1.25,[633,773.2],[593.6,795.8]],['bush',2.2,.8,[573.8,759],[586.8,779.5]],['bush',1.3,.5,w(-7,-1),w(-26,-1)],['bush',1.3,.5,w(7,-1),w(20,-1)],['poplar',4.6,.62,[560,714.6],[592,697+7.8]],['oak',7,.62,[552.5,729],[560.5,748]]]
J['places'].append(dict(k='house',name='',at=[578,794],wall=[[563.5,791],[583.2,780.4],[592.1,799.3],[572.9,808.9]],wh=1.9,gate=[[565.9,795.6,2.6],[570.6,804.4,2.6]],
 parts=[dict(p=[[572.2,787.6],[582.6,781.9],[587,791.2],[576.4,796.9]],h=3.7,s='h',r=0,f=[562,795]),dict(p=[[576.9,798],[587.5,792.3],[590.9,799.2],[580.2,804.6]],h=3.7,s='h',r=1,f=[565,806])],
 pave=[dict(p=[[565,792],[571.5,788.4],[579.4,804.6],[573.2,807.8]],k='c')],court=[],road=[559,803]))
# ── the trees standing where something is now ──
U=shapely.unary_union([shapely.Polygon(q['wall']).intersection(shapely.unary_union([shapely.Polygon(a['p']).buffer(1.5) for a in q['parts']]+[shapely.Polygon(a['p']).buffer(1) for a in q['pave']+q['crops']])),shapely.Polygon(J['places'][-1]['wall']).buffer(1),shapely.Polygon(q['wall']).exterior.buffer(1.2),shapely.LineString([w(0,-2),w(0,27)]).buffer(4.8),*[shapely.Point(b[:2]).buffer(b[2]+1) for b in q['beds']],shapely.Point(q['tower'][:2]).buffer(3.5)])
L=C['trees'];C['trees']=[v for i in range(0,len(L),3) if not U.contains(shapely.Point(L[i],L[i+1])) for v in L[i:i+3]]
for i,h in enumerate(rd('houses.json')):
    if h and i not in J['drop'] and U.distance(shapely.Point(h[0],h[1]))<2:print('  house',i,'stands in it')
C['sf']=''.join(S);assert len(C['sf'])==sum(map(len,P));np.vstack(P).astype('<f4').tofile(W+'roads.bin')
print('fix35: edges',len(E),'trees away',(len(L)-len(C['trees']))//3,'main road',N[main],'gate',N[gate])
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
