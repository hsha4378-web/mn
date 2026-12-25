# The row of the bazaar from the garden (باخچەی پیران) towards Said Sadiq, shop by shop as told by the owner of the game, and all fronts in one line and of one height.
#   fix31.py <map folder>       after fix30.py. Happens once (map.json city.fix31).
import sys,json
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));C=M['city']
if C.get('fix31'):sys.exit('fix31 is already in the map')
C['fix31']=1;A=J['add'];S=J['shops'];B=J['bazaar'];CR=J['junc'][0]
cu=lambda u,v:[round(CR['x']+u*.8829+v*.4695,2),round(CR['z']-u*.4695+v*.8829,2)];uv=lambda x,z:((x-CR['x'])*.8829-(z-CR['z'])*.4695,(x-CR['x'])*.4695+(z-CR['z'])*.8829)
LINE,H,D=18.6,4.4,2.4;sh=[.42,.43,.44];sand=[.58,.52,.4]
# the shops of a row stand here from the far end to the garden, as seen from the street; names likewise
def row(i,u=None,names=None,cp=None,**o):
    a=A[i];b=a[14];v=uv(a[0],a[1])[1];a[11]=1;a[0],a[1]=cu(LINE+a[6]/2,v);w=a[5]
    if u:
        n=sum(q[0] for q in u);assert abs(n-w)<.2,(i,n,w)
        b['u']=[[q[0],q[1],q[2],999,*q[3:]] for q in u];b.pop('bb',None);b.pop('up',None)
        S[str(-1-i)]=[x and{'n':x[0],'k':x[1]} for x in names]
    b.update(h=H,op=2.68,pp=.8,**o);b.pop('cp',None);b.pop('k',None);b.pop('d',None)
    b['cp']=[[p,q,k,D,c,None,2.98] for p,q,k,c,_ in cp]
row(89,[(3.0,'meat',1),(3.0,'mob',1)],[('قەسابخانە','meat/sky'),('ئێکسسواراتی مۆبایل|ئیستنساخ و کۆپی','phone/blue')],[[0,6,3,sh,0]])
row(88,[(4.9,'tea',1,{'o':4.4}),(8.0,'lefe',1,{'o':6.6}),(4.3,'elect',1,{'o':3.8})],[('چایخانە','tea/white'),('لەفەخانە','kebab/white'),('کەلوپەلی ناوماڵ|کارەبایی و بیناسازی','market/yellow')],[[0,4.9,3,sand,0],[4.9,17.2,3,sh,0]])
row(87,[(4.0,'ftool',1,{'o':3.5}),(7.4,'depot',1,{'o':6.2}),(8.0,'tea',1,{'o':6.6}),(4.7,'kebab',1,{'o':4.2})],[('کەلوپەلی کشتوکاڵی|داس، پلایس و بێڵ','farm/green'),('پێشانگای نور','place/red'),('چایخانە','tea/white'),('کەبابخانە','kebab/white')],[[0,11.4,3,[.30,.13,.08],0],[11.4,19.4,3,sand,0],[19.4,24.1,3,sh,0]],dp=6.4)
row(86,[(3.8,'lefe',1),(3.9,'pharm',1),(3.6,'estate',1),(4.1,'lefe',1),(8.2,'tea',1,{'o':6.6})],[('لەفەخانە','kebab/white'),('دەرمانخانە','hospital'),('نووسینگە','office/white'),('لەفەخانە','kebab/white'),('چایخانە','tea/white')],[[0,15.4,3,sh,0],[15.4,23.6,3,sand,0]])
row(85,[(4.1,'pharm',1)],[('دەرمانخانە','hospital')],[[0,4.1,3,sh,0]])
k=A[84][14]['u'];row(84,[(3.4,'market',0,k[0][4]),(3.4,'market',0,k[1][4]),(7.2,'lefe',1,{'o':6.2})],[None,None,('لەفەخانە','kebab/white')],[[6.8,14,3,sh,0]])
row(83,cp=[[0,2.2,3,sh,0]]);row(82,cp=[[0,10.4,3,[.6,.6,.58],0]])
# what stood before the old shops goes; the tea tables stand before the new tea houses
def strip(x,z,a=14.5,b=22):u,v=uv(x,z);return a<u<b and -124<v<-27
n=len(B['pr']);B['pr']=[p for p in B['pr'] if p[0]=='trafo' or not strip(p[1],p[2],13.5)];B['tr']=[t for t in B['tr'] if not(t[0]=='bush' and strip(t[1],t[2]))]
B['sp']=[s for s in B['sp'] if not strip(s[0],s[1])]
for i,v in enumerate((-47.4,-57.6,-61.6,-82.2,-86.0)):
    for q,du,dv,r,c in(('teatab',0,0,-1.082,[1,1,1]),('stool',0,-.6,-1.082,[.06,.28,.12]),('stool',.1,.6,-.682,[.05,.16,.4]),('stool',-.6,0,-.282,[.06,.28,.12])):x,z=cu(15.6+du,v+dv);B['pr'].append([q,x,z,r,1,c,round((i*.37+dv*.3)%1,3)])
json.dump(M,open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(J,open(W+'places.json','w'),ensure_ascii=False,separators=(',',':'))
print('fix31: props',n,'→',len(B['pr']))
