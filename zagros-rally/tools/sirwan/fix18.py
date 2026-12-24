# Told by the owner of the game: two more ways into the car park, two pharmacies, a laboratory, a dentist, the store "Nur" for builders and farmers, a dressmaker.
#   fix18.py <map folder>       after fix17.py. Happens once (map.json city.fix18). Places as in the street pictures.
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
if C.get('fix18'):sys.exit('fix18 is already in the map')
C['fix18']=1;A=J['add'];S=J['shops']
def shop(x,z,yaw,wi,de,u,names=None,rt=6,**o):
    """x, z: middle of the front; the front looks to (-sin yaw, cos yaw)"""
    A.append([round(x+math.sin(yaw)*de/2,2),round(z-math.cos(yaw)*de/2,2),yaw,0,0,wi,de,0,1,1,0,rt,.6,None,dict(u=u,**o)])
    if names:S[str(-len(A))]=names
def at(h,a,b):c,s=math.cos(h[2]),math.sin(h[2]);return h[0]+c*a-s*b,h[1]+s*a+c*b
def cut(h,a,w):h[15]['wc']=[round(a-w/2+.05,2),round(a+w/2-.05,2)]
# the car park: through the gap between the shops, and from the lane by the hall
g=next(q for q in J['places'] if q['k']=='garage' and q['name']=='غەسلی جاف')
g['gate']+=[[-240.65,-233.65,2.7],[-206.3,-246.4,3.4]]
g['pave'].append({'p':[[-250.4,-230.2],[-240.2,-235.6],[-238.7,-232.8],[-248.9,-227.4]],'k':'c'})
J['walks']=[[[-255.2,-226.0],[-246.2,-230.7],[-240.65,-233.65],[-232,-237.5],[-214,-241.5],[-206.3,-246.4],[-201.5,-251.2],[-186,-257.0],[-171,-264.6],[-165.6,-268.6]]]
# Dr. Ata: the corner of the lane; the plot had grown over the lane
h=H[2564];cx,cz=at(h,2.12,0);h[0],h[1],h[3],h[5]=round(cx,2),round(cz,2),8.24,7.6;h[15]['gs']=1
x,z=at(h,-2.2,8.95);shop(x,z,h[2],3.8,4.4,[[3.8,'pharm',1,999]],[{'n':'دکتۆر عەتا','k':'hospital'}],k=0,h=4.1,w=[.40,.40,.39],sd=['دکتۆر عەتا','hospital']);cut(h,-2.2,3.8)
# Dr. Ashti
h=H[1359];h[15]['gs']=1;x,z=at(h,-3.3,8.85);shop(x,z,h[2],4.3,3.45,[[4.3,'pharm',1,999]],[{'n':'دکتۆر ئاشتی','k':'hospital'}],k=0,h=4.1,w=[.40,.40,.39]);cut(h,-3.3,4.3)
# laboratory: in the narrow street behind the row with the food rations, looking to Khurmal
shop(-117.2,-180.9,math.atan2(-.883,-.469),4.8,5.2,[[4.8,'lab',1,999,{'o':3.4}]],[{'n':'تاقیگەی شیکاری نەخۆشی','k':'hospital'}],k=0,h=4.1,w=[.62,.62,.60])
# dentist
H[1499][14]['u']=[[1,'phone',1,-2],[1.35,'dent',1,999],[1,'barber',1,-2]];S['1499']=[None,{'n':'دکتۆری ددان','k':'hospital'},None]
# Nur: two floors, the store below; the shops beyond belong to it
h=H[448];w=10.6;h[10]=-(16.65-w)/2;h[5]=w;h[6]=11;h[7]=-.74;h[14]={'u':[[w,'depot',1,999,{'o':6.4}]],'k':3,'d':1.7,'c':[.30,.13,.08],'h':4.5,'w':[.36,.35,.33],'dp':9.8,'up':[[0,w,.2,3.1,'wall',[.30,.17,.12],10]]}
S['448']=[{'n':'پێشانگای نور','k':'place/red'}]
h=H[2464][14];h['u']=[[3.6,'depot',1,999],[3.6,'depot',0,999],[3.6,'depot',1,999]];h['c']=[.30,.13,.08];S['2464']=[None,{'n':'مەغزەنی پێشانگای نور','k':'place/red'},None]
q=next(q for q in A if q and q[0]==30.76 and q[1]==-262.53);q[14]['u']=[[1,'depot',1,999],[1,'depot',0,999]]
# its yard with pipes and tanks beside the house
h=H[448];P=lambda a,b:[round(v,2) for v in at(h,a,b)]
J['places'].append({'k':'store','name':'','at':P(5.2,0),'wall':[P(2.5,4.6),P(8.3,4.6),P(8.3,-6),P(2.5,-6)],'wh':2.1,'pave':[{'p':[P(2.5,4.6),P(8.3,4.6),P(8.3,-6),P(2.5,-6)],'k':'c'}],'parts':[],'court':[],'road':P(5,12),'col':{'y':['b',None,.4]}})
for k,a,b,s,col,sol in[('tankR',3.6,3.4,1,[.06,.19,.42],[1.2,1.2,1.8]),('tankR',5.1,3.3,1,[.62,.63,.64],[1.2,1.2,1.8]),('tankC',6.8,3.3,1,[.6,.61,.62],[1.2,1.2,1.9]),('rebar',5.4,-1,1,[1,1,1],None),('cement',4,-4.4,1,[1,1,1],None),('drums',7,-4.3,1,[.05,.16,.4],None)]:
    x,z=P(a,b);J['bazaar']['pr'].append([k,x,z,round(-H[448][2],3),s,col,.4]+([sol] if sol else []))
# dressmaker for women: the white room at the corner opposite the garden, under a yellow awning
h=H[456];h[15]['gs']=-1;x,z=at(h,7.6,11.86);shop(x,z,h[2],3.9,3.3,[[3.9,'tailor',1,999]],[{'n':'خەیاتی ئافرەتان','k':'women/teal'}],k=3,d=1.5,c=[.62,.44,.06],h=3.0,w=[.70,.70,.68]);cut(h,7.6,3.9)
# opposite Nur there are only houses: the shops there become houses with a yard to the street
def home(i,pw,pd,w,d,dz,dx,look):
    h=(H+A)[i];f=(h[4]/2 if h[4] else h[6]/2);h[0],h[1]=(round(v,2) for v in at(h,0,f-pd/2));h[3:15]=[pw,pd,w,d,dz,1,0,dx,0,.7,None,0];h[15:]=[look];S.pop(str(i),None)
g=lambda w,y,gc:{'w':w,'s':['b'],'y':y,'yh':1.6,'g':gc,'t':[.33,.34,.35]}
home(459,15.2,12.4,11.4,7,-2.3,1.2,g(['p',[.36,.35,.32],.4],['b'],[.36,.42,.5]))
home(5776,7.2,6.8,6.2,4.4,-1,0,g(['p',[.275,.285,.305],.45],['p',[.275,.285,.305],.45],[.16,.085,.045]))
home(5559,14.4,11.4,10.6,6.6,-2,-1.4,g(['b'],['b'],[.5,.08,.06]))
for f,o in(('map.json',M),('places.json',J),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix18: gates, 2 pharmacies, laboratory, dentist, Nur, dressmaker')
