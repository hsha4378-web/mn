# The owner told the row by voice: names of the shops after the gap, a ruined house on the empty plot, motorbikes, Vina phone, a house with a deep yard, the tyre repairer; across the side street the welder, the workshops, Karzan, Wrya's hall, the store of Miran and the old hospital.
#   fix33.py <map folder>       after fix32.py. Happens once (map.json city.fix33).
import sys,json
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));H=json.load(open(W+'houses.json'));C=M['city']
if C.get('fix33'):sys.exit('fix33 is already in the map')
C['fix33']=1;A=J['add'];S=J['shops'];B=J['bazaar'];CR=J['junc'][0]
cu=lambda u,v:[round(CR['x']+u*.8829+v*.4695,2),round(CR['z']-u*.4695+v*.8829,2)];uv=lambda x,z:((x-CR['x'])*.8829-(z-CR['z'])*.4695,(x-CR['x'])*.4695+(z-CR['z'])*.8829)
sh=[.42,.43,.44];sand=[.58,.52,.4];red=[.45,.06,.05];blue=[.10,.22,.42]
def names(i,L):
    if any(L):S[str(-1-i)]=[x and{'n':x[0],'k':x[1]} for x in L]
    else:S.pop(str(-1-i),None)
units=lambda u:[[q[0],q[1],q[2],999,*q[3:]] for q in u]
def row(i,u,L,cp,uf,v0):
    """units from the far end to the garden, front at uf, far end at v0"""
    n=round(sum(q[0] for q in u),2);a=A[i];a[5]=n;a[0],a[1]=cu(uf+a[6]/2,v0+n/2);b=a[14];b['u']=units(u);b['cp']=[[p,q,3,2.4,c,None,2.98] for p,q,c in cp];names(i,L)
empty=lambda s=sh:{'s':s}
# after the gap: office, Miran, Ali the barber, Bray Jalal, Merywan, barber Paris, a bakery of two shops, food of two shops
row(86,[(4.8,'lefe',1,{'o':4.2}),(5.0,'bread',1,{'o':4.3}),(2.6,'barber',1),(3.2,'caracc',1),(2.8,'lefe',1),(2.5,'barber',1),(3.0,'elect',1),(2.1,'estate',1)],
 [('خواردەمەنی و لەفەخانە','kebab/white'),('نانەواخانە','bread/red'),('سەرتاشخانەی پاریس','barber/white'),('پێشانگای مەریوان|پێداویستی ئۆتۆمبێل','parts/white'),('لەفەخانەی برای جەلال','kebab/yellow'),('دەلاکخانەی عەلی دەلاک','barber/teal'),('فرۆشگای میران|کارەبایی و بیناسازی','build/yellowb'),('نووسینگەی خانووبەرە','office/white')],[[0,26,sh]],18.6,-106.1)
# the empty plot with the ruin of a house in which nobody lives
J['drop']+=[2565,5707,5561]
ruin=[.40,.34,.25]
def broken(p,q,hs,gap=None):
    n=len(hs)
    for i,h in enumerate(hs):
        if h<.2:continue
        a=[p[0]+(q[0]-p[0])*i/n,p[1]+(q[1]-p[1])*i/n];b=[p[0]+(q[0]-p[0])*(i+1)/n,p[1]+(q[1]-p[1])*(i+1)/n];B['wl'].append([cu(*a),cu(*b),h,'plaster',ruin,[]])
broken((21.5,-113.2),(21.5,-107),[2.5,1.9,0,0,1.1,1.7,.7]);broken((29,-113.2),(29,-107),[2.7,2.7,2.4,1.5,1.9,2.6]);broken((21.5,-113.2),(29,-113.2),[2.5,2.2,1.3,.6,.9,2.1,2.7]);broken((21.5,-107),(29,-107),[.6,.4,0,1.2,1.8,2.3,2.6]);broken((25.4,-113.2),(25.4,-107),[1.9,1.4,.5,0,0,.9])
B['tr']=[t for t in B['tr'] if not(t[0]=='bush' and 20<uv(t[1],t[2])[0]<30 and -114<uv(t[1],t[2])[1]<-105)]
for k,u,v,s in(('bush',23.2,-111.8,.5),('bush',27.6,-108.4,.6),('bush',30.8,-110,.5)):B['tr'].append([k,*cu(u,v),s])
for k,u,v,r,s in(('gravh',23.6,-108.6,.4,.7),('blocks',26.9,-111.6,.9,1),('gravh',20.3,-111.2,1.4,.6)):B['pr'].append([k,*cu(u,v),r,s,[.8,.68,.5],.4])
# motorbikes sold, motorbikes repaired, an empty shop, Vina phone of two shops
row(84,[(4.4,'phone',1,{'o':3.8}),(2.4,'market',0,empty([.45,.46,.47])),(2.65,'bike',1),(2.65,'bike',1)],[('ڤینافۆن|کۆمپیوتەر و مۆبایل','phone/purple'),None,('چاککردنەوەی ماتۆڕ','garage/red'),('فرۆشتنی ماتۆڕ','garage/white')],[[0,4.4,[.2,.1,.32]],[4.4,12.1,sh]],18.6,-126.0)
A[83]=None;S.pop('-84',None)
# a house without a shop: a gate, a small door, a deep yard, the rooms far back
S.pop('-83',None);A[82]=[*cu(27.1,-134.5),1.0821,16.6,17,12.6,7.6,-4.4,1,0,0,1,.77,None,0,{'w':['p',[.40,.36,.29],.4],'s':['b'],'y':['p',[.36,.34,.30],.45],'yh':1.95,'g':[.20,.26,.32],'gi':1,'t':[.33,.34,.35],'e':1,'q':'D','tr':1}]
B['wl']=[w for w in B['wl'] if not(13<uv(*w[0])[0]<17 and -141<uv(*w[0])[1]<-137)]
row(81,[(4.6,'tyre',1)],[('پەنچەرچی','garage')],[],15.4,-147.7);A[81][14]['cp']=[[0,4.6,3,2.2,red]]
# ── across the side street. The corner: a welder who makes doors and windows; after him motorbikes
a=A[80];a[14]['u']=units([(4.8,'weld',1,{'o':4})]);names(80,[('لەحیمچی|دەرگا و پەنجەرەی ئاسن','garage/red')])
a=A[79];b=a[14];b['u']=b['u'][:4];a[5]=12.3;a[0],a[1]=cu(15.6+a[6]/2,-180.05+12.3/2);b['cp']=[[5.7,12.1,3,1.9,sh]]
def new(u,v,yaw,w,d,bz,L,rt=1):
    A.append([*cu(u,v),yaw,0,0,w,d,0,1,1,0,rt,.7,None,bz]);names(len(A)-1,L)
new(17.6,-166.05,1.0821,3.4,4,{'u':units([(3.4,'bike',1)]),'h':4.3,'w':[.3,.28,.26],'k':3,'d':1.5,'c':sh},[('چاککردنەوەی ماتۆڕ','garage/blue')])
# round the corner, facing the alley: the workshop of master Gharib, Karzan, the hall of Wrya
AL=-.458
new(22.9,-164.2,AL,6.4,7,{'u':units([(6.4,'mech',1,{'o':5.2})]),'h':4.6,'w':[.38,.36,.32],'k':0,'op':3.0,'dp':6.4},[('وەرشەی وەستا غەریب|فیتەر - چاککردنەوەی ئۆتۆمبێل','garage/yellow')])
h=H[977];h[14]={'u':units([(5.7,'cool',1,{'o':5}),(5.8,'cool',1,{'o':5})]),'h':4.9,'w':[.62,.62,.6],'op':2.8,'pp':.95,'cp':[[0,11.5,3,1.9,blue,None,3.0]],'bb':[[5.75,3.2,8.6,1.35,'فرۆشگای کارزان|جلشۆر، سەلاجە و موجەمیدە','market/blue',.16]]}
A[43]=None;S.pop('-44',None);h=H[978];h[:15]=[*cu(49.1,-170.0),AL,0,0,21.4,19,0,1,1,0,5,.7,None,{'u':units([(7.1,'oil',1,{'o':5.8}),(7.2,'tyre',1,{'o':5.8}),(7.1,'mech',1,{'o':5.8})]),'h':5.9,'w':[.55,.54,.5],'k':0,'op':3.9,'pp':.95,'dp':15,'bb':[[10.7,4.35,13,1.45,'ڕۆنگۆڕ و پەنچەرچی وریا|ڕۆن، تایە و چاککردنەوەی مۆلیدە','oil/yellow',.16]]}]
# the big house of Miran: below the store of the shop in the bazaar, above it lives the owner
h=H[980];h[8]=h[9]=1;h[13]=None;h[14:]=[{'u':units([(2.0,'home',0,{'w':[.5,.47,.4],'win':[.2,.03,1.1,2.2],'s':[.3,.16,.08]}),(5.6,'depot',1,{'o':4.8}),(5.4,'depot',0,{'o':4.6,'s':[.36,.37,.36]})]),'h':4.6,'w':[.5,.47,.4],'k':0,'op':3.0,'dp':8,'up':[[0,12.97,.25,3.3,'wall',[.5,.47,.4],14]],'bb':[[7.6,3.45,7.4,1.15,'مەخزەنی فرۆشگای میران|بیناسازی و کارەبایی','build/yellowb',.16]]}]
def pr(k,u,v,r=0,s=1,c=[1,1,1],n=.5):B['pr'].append([k,*cu(u,v),round(AL+r,3),s,c,n])
for k,u,v,r,s,c in(('pipes',70.4,-158.2,0,1,[1,1,1]),('barrow',67.2,-158.3,.5,1,[.45,.30,.04]),('jerry',73,-158.9,0,1,[1,1,1]),('tyrew',46.0,-158.7,0,1,[1,1,1]),('tyre',52.6,-158.6,.2,1,[1,1,1]),('drums',41.2,-158.8,.3,1,[1,1,1]),('gen',57.6,-158.4,0,.62,[1,1,1]),('wash',28.0,-159.4,0,.8,[1,1,1])):pr(k,u,v,r,s,c)
# opposite: the old hospital, a large yard round old buildings
for p in J['places']:
    if p['k']=='house' and p['at']==[-232,-270]:
        p.update(name='خەستەخانەی کۆن',wh=2.0,wall=[cu(*q) for q in((36.5,-149.4),(79.5,-147.0),(79.5,-111.5),(66,-104.6),(56.6,-93.2),(40.2,-90.8),(36.5,-112))],gate=[cu(50,-148.6)],road=cu(50,-154));p['col']={'w':['c',[.52,.46,.36],.55],'y':['p',[.40,.36,.29],.6],'t':[.34,.33,.3]};[a.update(s='s') for a in p['parts']];p['parts'][1]['p'][1:3]=[cu(78,-111.6),cu(77.6,-111)];break
else:sys.exit('old hospital not found')
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix33: done')
