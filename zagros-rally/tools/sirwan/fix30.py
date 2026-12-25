# The owner of the game said that many shops of the bazaar were wrong: a grocery has to be a grocery, a bakery a bakery, a tea house a tea house, and that a samoon bakery stands beside the vet.
# The street pictures of the main road were laid flat along it and read again; what cannot be seen there (closed shutters, trees) stays as it was. Shops whose names the owner gave stay as they are.
#   fix30.py <map folder>       after fix29.py. Happens once (map.json city.fix30).
import sys,json
W=sys.argv[1]+'/';M=json.load(open(W+'map.json'));J=json.load(open(W+'places.json'));C=M['city']
if C.get('fix30'):sys.exit('fix30 is already in the map')
C['fix30']=1;A=J['add'];S=J['shops']
# row → its shops (width, trade, open, further), names, boards [u, v, w, h, words, look, forward]; a row keeps its length
def row(i,u,names=None,bb=None):
    b=A[i][14];a=sum(q[0] for q in b['u']);n=sum(q[0] for q in u);assert abs(a-n)<.35,(i,a,n)
    b['u']=[[round(q[0],2),q[1],q[2],999,*q[3:]] for q in u]
    if names is not None:
        if any(names):S[str(-1-i)]=[x and{'n':x[0],'k':x[1]} for x in names]
        else:S.pop(str(-1-i),None)
    if bb is not None:b['bb']=bb
g=[.45,.46,.47]
# ── north-east side ──
# by the crossroads: board of a dealer in car parts, barber Siya, a tea stall with steel urns, a small open shop, the samoon bakery with its bent chimney behind glass, the vet
row(91,[(3.2,'market',1),(2.3,'parts',0,{'s':g}),(2.6,'barber',1),(3.0,'tea',1),(1.7,'kebab',1),(3.6,'samun',1,{'ch':1,'o':3.3}),(3.5,'vet',1)],[('مارکێت','market/red'),None,('سەرتاشخانەی سیا','barber/white'),('چا و قاوە','tea/white'),None,('سەموونخانە','bread/wood'),('نۆرینگەی ڤێتێرنەری','farm/green')],[])
# the tea house with its big board, two butchers with a kebab shop between them, a grocery under the arched roof
row(88,[(4.9,'tea',1,{'o':4.4}),(5.1,'meat',1,{'o':4.4}),(3.6,'kebab',1),(3.6,'meat',1)],[None]*4,[[2.45,3.95,4.0,1.35,'چایخانەی جەماوەر|چا - قاوە - نانی بەیانی','tea/white',.5],[7.45,3.0,4.3,.95,'قەسابخانە','meat/sky',2.35],[11.8,3.45,2.8,.95,'کەبابخانە','kebab/white',.3],[15.4,3.3,3.3,1.15,'گۆشتفرۆشی|گۆشتی تازەی خۆماڵی','meat/sky',.3]])
A[88][14]['cp']=[[0,4.9,4,2.6,[.58,.52,.4],[.62,.2,.04]],[4.9,10,4,2.3,[.58,.52,.4],[.62,.2,.04]],[10,17.2,3,1.8,[.42,.43,.44]]]
row(89,[(2.9,'market',1),(3.1,'tailor',1)],[('خواردەمەنی','market/red'),None])
# Miran's store for builders with planks before it, a shop of household goods, the tea house
b=A[87][14]['bb'];b.clear();b.append([4.45,3.6,3.4,1.5,'فرۆشگای میران|کەرەستەی بیناسازی','build/yellowb',1.0]);row(87,[(2.6,'market',1),(3.7,'build',1),(2.6,'wood',1),(4.0,'wood',1),(5.0,'home',1,{'o':4.2}),(6.2,'tea',1,{'o':4.6})],[None,None,None,None,('کەلوپەلی ناوماڵ','market/yellow'),None])
# the car parts of Merywan stand under the first red arch, beside it a stall with a glass box
row(86,[(3.5,'kebab',1,{'w':[.15,.13,.12]}),(3.0,'alum',.5),(3.5,'market',1),(4.1,'sweet',1),(4.9,'parts',1),(4.6,'falafel',1)],[None,None,('خواردەمەنی','market/red'),None,None,None],[[16.55,3.75,4.3,1.35,'پێشانگای مەریوان|پێداویستی سەیارە','parts/white',2.45]])
A[86][14]['cp']=[[0,6.4,3,3.0,[.42,.43,.44]],[6.4,14.1,3,2.0,[.6,.6,.58]],[14.1,19.0,4,2.6,[.42,.43,.44],[.46,.07,.04]],[19.0,23.6,4,2.6,[.42,.43,.44],[.46,.07,.04]]]
# ── south-west side (its shops go from right to left along the road) ──
# an open shop with a glass counter and piles of bread
row(55,[(2.4,'market',0,{'s':[.13,.14,.16]}),(2.5,'market',0,{'s':[.56,.48,.36]}),(2.7,'market',0,{'s':[.55,.52,.49]}),(2.9,'bread',1)],[None,None,None,('نانەواخانە','bread/red')])
# vegetables and fruit in crates; the barber beside a closed shutter and an open grocery
row(60,[(3.7,'barber',1),(2.6,'market',0,{'s':g}),(3.3,'market',1)],[None]*3,[[1.85,2.8,3.6,1.6,'سەرتاشخانەی شەقام|BARBER SHOP','barber/teal',1.5]])
row(62,[(3.5,'veg',1),(4.6,'market',1),A[62][14]['u'][2][:3]+A[62][14]['u'][2][4:]])
# groceries with drinks, sacks and boxes, then household goods
row(65,[(3.1,'market',1),(4.2,'market',1),(4.5,'home',1),(5.4,'home',1,{'o':4.6})],[None,('خواردەمەنی','market/red'),('کەلوپەلی ناوماڵ','market/yellow'),None])
row(66,[(4.8,'veg',1),(4.8,'market',0,{'s':[.42,.44,.46]})])
# the sweet shop with water and a freezer before it, right of it a grocery with bottles
row(67,[(5.8,'market',1,{'o':4.2})],[('خواردەمەنی','market/red')]);A[67][14]['cp']=[[.3,5.4,3,1.9,[.42,.43,.44]]]
row(68,[(5.1,'veg',1),(4.0,'bread',1),(5.4,'sweet',1,{'o':4.4})],[None,('کولێرە بە کونجی سیروان','bread/red'),('شیرینی سروشت','sweet/red')])
# open shops without any board get a plain one with the name of their trade
n=0
for i,h in enumerate(A):
    if not(h and len(h)>14 and isinstance(h[14],dict)) or i>=104:continue
    q=h[14];N=S.get(str(-1-i)) or[];u=0
    for k,e in enumerate(q['u']):
        a,z=u,u+e[0];u=z
        if e[2]<.5 or len(e)<4 or e[3]!=999 or(k<len(N) and N[k]) or any(b[0]+b[2]/2>a+.3 and b[0]-b[2]/2<z-.3 for b in q.get('bb',[])) or e[1] not in('market','bread','sweet','tea','veg','meat','kebab','falafel','home','farm','tyre','milk','fabric'):continue
        e[3]=-1;n+=1
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
print('fix30:',n,'boards more')
