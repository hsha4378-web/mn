# The same row corrected by the owner: everything up to the sandwich shop stands before the gap (which stays where it is), in narrower shops; barbers where pharmacies were understood; a small shop of car accessories; an empty plot, motorbikes and Vina phone; the tyre repairer at the corner.
#   fix32.py <map folder>       after fix31.py. Happens once (map.json city.fix32).
import sys,json
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));C=M['city']
if C.get('fix32'):sys.exit('fix32 is already in the map')
C['fix32']=1;A=J['add'];S=J['shops'];B=J['bazaar'];CR=J['junc'][0]
cu=lambda u,v:[round(CR['x']+u*.8829+v*.4695,2),round(CR['z']-u*.4695+v*.8829,2)];uv=lambda x,z:((x-CR['x'])*.8829-(z-CR['z'])*.4695,(x-CR['x'])*.4695+(z-CR['z'])*.8829)
sh=[.42,.43,.44];sand=[.58,.52,.4]
def row(i,u,names,cp):
    b=A[i][14];n=sum(q[0] for q in u);assert abs(n-A[i][5])<.02,(i,n,A[i][5])
    b['u']=[[q[0],q[1],q[2],999,*q[3:]] for q in u];b['cp']=[[p,q,3,2.4,c,None,2.98] for p,q,c in cp]
    if any(names):S[str(-1-i)]=[x and{'n':x[0],'k':x[1]} for x in names]
    else:S.pop(str(-1-i),None)
tea=('چایخانە','tea/white');lefe=('لەفەخانە','kebab/white')
# from the far end to the garden
row(88,[(3.4,'kebab',1),(3.4,'tea',1),(6.8,'lefe',1,{'o':6.0}),(3.6,'elect',1)],[('کەبابخانە','kebab/white'),tea,lefe,('کەلوپەلی ناوماڵ|کارەبایی و بیناسازی','market/yellow')],[[0,17.2,sh]])
row(87,[(3.2,'lefe',1),(6.7,'tea',1,{'o':5.9}),(3.2,'ftool',1),(4.2,'depot',1),(6.8,'tea',1,{'o':6.0})],[lefe,tea,('کەلوپەلی کشتوکاڵی|داس، پلایس و بێڵ','farm/green'),('پێشانگای نور','place/red'),tea],[[0,9.9,sh],[9.9,17.3,[.30,.13,.08]],[17.3,24.1,sand]])
row(86,[(7.6,'lefe',1,{'o':6.6}),(2.8,'caracc',1),(3.2,'barber',1),(3.6,'lefe',1),(3.2,'barber',1),(3.2,'estate',1)],[lefe,('پێداویستی ئۆتۆمبێل','parts/white'),('دەلاکخانە','barber/white'),lefe,('دەلاکخانە','barber/teal'),('نووسینگە','office/white')],[[0,23.6,sh]])
# beyond it an empty plot as wide as three shops, then motorbikes, then Vina phone, which has moved here from across the road
A[85]=None;S.pop('-86',None);a=A[84];a[5]=8.2;a[0],a[1]=cu(18.6+a[6]/2,-118.0)
row(84,[(4.2,'phone',1),(4.0,'bike',1)],[('ڤینافۆن|کۆمپیوتەر و مۆبایل','phone/purple'),('کەلوپەلی ماتۆڕ|فرۆشتن و چاککردنەوە','garage/red')],[[0,8.2,sh]])
b=A[57][14];b.pop('bb');b['u']=[[3.4,'market',0,999,{'s':sh}],[3.2,'market',0,999,{'s':sh}]]
# the corner at the far end: the tyre repairer, beside it a house
b=A[81][14];b['u']=[[4.6,'tyre',1,999],[2.0,'market',0,999,{'w':[.62,.56,.45],'win':[.2,.03,1.0,2.0],'s':[.20,.26,.30]}],[2.4,'market',0,999,{'w':[.62,.56,.45],'win':[.2,.8,1.2,1.1]}]];b.pop('k');b.pop('d');b['cp']=[[0,4.6,3,2.2,[.45,.06,.05]]];S['-82']=[{'n':'پەنچەرچی','k':'garage'},None,None]
B['pr']=[p for p in B['pr'] if not(p[0] in('crates','vegst') and 11<uv(p[1],p[2])[0]<13 and -148<uv(p[1],p[2])[1]<-143)]
for u,v,s in((22.4,-106.2,.4),(23.6,-111.6,.5)):B['tr'].append(['bush',*cu(u,v),s])
def strip(x,z):u,v=uv(x,z);return 14<u<18 and -90<v<-40
B['pr']=[p for p in B['pr'] if not(p[0] in('teatab','stool') and strip(p[1],p[2]))]
for i,v in enumerate((-45.5,-52.7,-55.6,-66.9,-69.8)):
    for q,du,dv,r,c in(('teatab',0,0,-1.082,[1,1,1]),('stool',0,-.6,-1.082,[.06,.28,.12]),('stool',.1,.6,-.682,[.05,.16,.4]),('stool',-.6,0,-.282,[.06,.28,.12])):x,z=cu(15.6+du,v+dv);B['pr'].append([q,x,z,r,1,c,round((i*.37+dv*.3)%1,3)])
json.dump(M,open(W+'map.json','w'),ensure_ascii=False,separators=(',',':'));json.dump(J,open(W+'places.json','w'),ensure_ascii=False,separators=(',',':'))
print('fix32: done')
