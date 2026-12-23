# The north-west, the west and the north of the town as 240 pictures of 360 degrees show them (town_03 to town_06): the rows of cream villas with red, orange and green bands, the villas under red hats of sheet metal, the grey houses and block walls of the old quarters, garages with tall doors, the gravel streets of the edge, painted kerbs, wire along the western road.
#   zip03.py <map folder>       after zip07.py. Everything happens once (map.json city.zip3); restore the map before a second run.
# Only positions, sizes, kinds and colours read off by eye are kept here; the pictures themselves are neither in the repository nor in the app. x east, z south, metres.
import sys,json,math,random,numpy as np,shapely
from shapely.ops import polygonize,unary_union
from PIL import Image,ImageDraw
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges']
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);O=np.cumsum([0]+[e[3] for e in E]);rng=random.Random(3)
if C.get('zip3'):sys.exit('zip03 is already in the map')
# ── surfaces: pale gravel at the western, south-western and northern edge; the rest is paved ──
sf=list(C['sf']);CEN=lambda i:R[O[i]:O[i+1],:2].mean(0);box=lambda x,z,q:any(a<x<c and b<z<d for a,b,c,d in q)
GRAVEL=[(-900,-640,-692,-430),(-700,-420,-632,-290),(-632,-345,-560,-262),(-560,-300,-505,-190),(-530,-250,-425,-140),(-440,-175,-385,-140),(-740,-40,-480,45),(-330,-175,-262,-125),(-250,-5,-205,45),(-160,-690,-20,-590),(-30,-560,60,-330),(-140,-392,-62,-340),(-525,-600,-470,-515),(-485,-515,-440,-470)]
PAVED=[(-692,-660,-440,-420),(-560,-460,-400,-262),(-470,-140,-300,60),(-300,-640,-90,-400),(-260,-860,-160,-690)]
for i,e in enumerate(E):
    x,z=CEN(i)
    if e[2]>2:continue
    g=box(x,z,GRAVEL)
    if g or box(x,z,PAVED):
        for k in range(O[i],O[i+1]):sf[k]=':' if g else '0' if sf[k] in'56789:' else sf[k]
C['sf']=''.join(sf)
# ── houses: walls front, side, yard; gate; the rest are switches ──
MA=dict(g=['p',[.275,.285,.305],.45],G=['p',[.34,.35,.365],.35],d=['p',[.19,.21,.235],.35],b=['b'],l=['b',[.56,.54,.50],.3],s=['s',[.50,.51,.52],.25],w=['c',[.68,.68,.66],.2],e=['c',[.60,.52,.40],.35],c=['c',[.66,.60,.44],.25],y=['c',[.60,.43,.17],.3],o=['c',[.55,.27,.13],.3],p=['c',[.60,.33,.29],.3],r=['y',[.30,.19,.13],.5],n=['p',[.34,.28,.20],.6],t=['t',[.20,.17,.135],.8],k=['c',[.33,.095,.06],.3],v=['c',[.40,.42,.26],.3],u=['c',[.44,.52,.58],.25],m=['y',[.42,.20,.11],.3],j=['y',[.42,.28,.19],.3],P=['c',[.62,.27,.33],.25],O=['c',[.62,.33,.15],.25],M=['c',[.50,.68,.62],.2])
GC=dict(W=[.60,.60,.57],B=[.03,.03,.032],N=[.16,.085,.045],R=[.34,.045,.035],D=[.17,.02,.02],O=[.44,.15,.04],G=[.27,.28,.29],S=[.36,.42,.50],E=[.52,.42,.28],T=[.05,.28,.42],V=[.10,.26,.20],M=[.30,.55,.42])
TX='''1271 ddg W k t;5563 bbb N t;103 gsg N;5739 PPP N k t;351 OOb N w k:O;352 OOb N w k:O;697 ccb N w k:R;692 ccb N w k:R t;693 ccb N w k:R t;702 cww W w k:g t;353 cce W w k:R b;354 ccb E w k:R t;694 ccb O w k:R t;346 OOb W w k:O t;347 OOb W w k:O t;355 ccb B w k:R;691 ccb N w k:R;2462 ccb N w k:R;2551 ccb N w k:g;96 www W t;342 OOb N w k:O t;343 OOb N w k:O;348 ccb S w k:R b;350 ccb N w k:R t;703 ccb W w k:g;2461 ccb N w k:R t;5816 ccb S w k:g;94 www W;344 ccb O w k:R b;349 cwb W w k:R t b;345 ccb O w k:R t;657 een W h t;658 egu N t;671 dbP W 2 b s;806 een N h t;807 een N h t;808 een N h t;5591 een W b t;5834 een N h t;809 nbn O 2 b;810 ebn N t;98 dgg W k p;99 dgg W k p;101 dgb N t p;654 ggg W s;655 ugw N t;708 csg W w k:g;709 ccb D w k:g;2552 ccb W w k:g t;659 een N h t;660 eee W h;661 eeg W h t;679 yyn N h;5578 ngv N b t;5738 eeg W h t;667 nge W 2 s t;668 eee W h;669 eee W h t;670 eee W h t;811 eee W t;812 ebg W k 2 t;662 www W h t;710 ccb B w k:g t;711 MMM W w k:M;712 ccb S w k:g;676 eeg W h t;677 eeg W h t;678 eeb S h;687 gbg N;713 ccb W w k:g;704 ccb W w k:g t;705 ccb W w k:g b;706 ccb O w k:g;707 ccb N w k:g;672 eeg R h t
673 ngg S h p;674 ngb W s h t;675 ngg W s h;595 dgb D;596 dgb D t;610 dgb W k;616 gbb W s;1074 kbb W t;5542 gbb E t;609 PPP W k 2 b t;606 nbb W t;607 nbb W;664 neg G h;665 ebg W h t;666 een W h t;1153 bbl O;663 nsn W s h;1062 bbb W;5692 gbb G t;1047 dgb O;1063 ggg O k;1264 dbb N t s;5681 bbb N t;5700 bbb G t;5846 dgb N t;1054 ggg R;1055 ggg O t;1066 dgg G p;1067 ngg W k 2;1267 dgg W t;1268 dbb O;1056 ysb W;1065 ggg V t;5750 bbb G u;1057 gbg S t;1058 ggb R p;1064 dgg W t;1075 dgb W;1269 dgb W t b;1266 bbb R;1286 dgg W t;5818 gbg N p;1072 gbg N k t;1073 nnb N k t;1154 ttb N t;1156 tbb N t;1069 wwg W k t;1070 oog W t 2;1071 cww W 2 k s k:y;1155 tbb N t;1157 ttb V;5860 tbb G t;1068 ngg G b t;1076 ggb E s k;1077 ggb E k t;1078 ccc W;1265 bbb R;1287 gbb R t;1288 gbb R t;1289 gbb G;2546 ggb G 2;1082 ngg N k b t;1084 ggg N k p f:N;1088 www W k:y s;1089 www W k:y s t;1254 ggb W t;1256 gbb T b t;1259 gbb T t b;1294 ggg G;5611 ggb W t;1253 ggb W t;1257 ggb W t;1258 ggb W;1263 ggg W t;1277 ggg W
1293 ggb W s t;5832 ggg W 2 t b;608 bbb N t;615 mgb N k p;559 gsb N t;578 jbj B;579 wbw B k k:b;1173 nne S k b;584 gbg S t;590 nnb R t p;1171 wng W k 2 s t;2467 www W;5783 wng W k 2 s;580 nbb W p;581 nbb W t p;585 jbj W t;592 gbg W t;594 cgg W p s;577 ggb B s t;785 ggb W t;794 ngn W k t;786 nbb W t;799 nbb W s t;800 nbb W s;5567 nbb W t;5850 nbb W;582 neg B;583 ggg B;593 nnb W;790 nnb W s;791 nbb W s;792 nbn R t;793 nng R t;2562 ngn W t;586 bbb N t;588 gsb W;591 nng G s;603 nnb G t;604 nnb G t;605 nnb W;795 ngg S k b t;796 ngg S k t;601 gbg N k;602 gbb W 2 t;797 dgb W t;798 dgb W k t;801 dgb W;802 dgb W k t;598 ngg W t;599 ngg W;612 cbs W 2 k p b;2469 wsw G k t;600 bbw N k;5548 gbb W;5648 gbg W t;597 ggb N t;611 ggb N t;2468 gbb N t;813 ggg W t;814 ggb V;815 gsb E t;818 bbb W t;777 sbb W;780 mgg W s k:N;781 bbb W;2472 bbb W;778 dsp W k p;779 cgg W t;2471 gsb W;783 dbb G k;787 dbb G k;788 gsb G k s;648 ggg E s;784 gbb W t;782 gbb W t
2556 een W h;2557 een W h;2559 een W h;656 ybg B p t;789 gbb W t;5754 ngg B t;803 wen R r p;804 wen R r p t;805 yyy W h t;5550 een W t h;5660 yyy W h t;100 yyy R s k:y;102 yyy R s k:y;649 een W h t;650 een W h t;651 een W h t;652 een W h t;653 een W h t;5751 ngg R t;5823 een W h t;5867 yyb R k:y;695 ccb B w k:R t;696 ccb B w k:R t b;698 ccb B w k:R;699 ccb G w k:R;700 ccb G w k:R t;701 ccb W w k:R t;4142 bbb B k t;4133 bbb V;4132 bbb N;4141 bbb N;4246 bbb N;819 bbb R t;820 gbb R t;821 gbb R t;822 bbb R t;552 ggg R k t;5651 gsg O;553 gbb V t;554 bbb V;555 bbb V;558 ggb W t;573 bbb N u p;2566 bbb N u;572 gcb N t;570 dgb N;5661 bsb W b;565 ggb R k f:W;566 ggb W;567 ggb W t;571 gwb R t s;575 cbb N t;576 cbb N t;5770 gsb N;560 nnb N;561 nsb N;1174 bbb N t;5789 wsb N t;574 gbb N t;816 gsg R k t p;817 gng R k t;5577 bbb N;526 gbb V;545 nbb W t;1026 bbb N;5633 gbb W t;525 bbb N t;529 gbb N t;530 gbb N t;543 dgw R 2;546 dgg R 2;1024 gbb N t;1025 gbb N t;5724 gbb N t;5858 gbb N t
5868 ngw V;544 gbg W;548 gbb W;541 bbb N;542 gsb R s;547 gsg R p;5784 gsb R s;549 bbb N;550 nbb E 2 p;2466 nbb E 2 p;5793 gbb R t;551 MMn R;5774 MMn R;536 gbb N 2 t;715 cbb B p;719 bbg O t;720 cee B p t 2;4255 bbb N;4257 bbb N;4253 bbb N;110 bbb N t;111 bbb N p;112 bbb N t;113 nnb N;5752 ggb W k t 2;533 gbb O t;537 ngg B s t;730 dgg R p;2575 nbb W 2 t;1032 bbb B k;1033 bbb B k;1034 gbg B k t;1045 gbg W t;1046 gbg W t;1060 ggg R t;1061 ggg W b;5618 ggg W;5747 bbb W t;967 ggb N t;2478 wwg W;5561 ngg N 2 t;5674 bbb N t;970 wwb N;1262 ggg N;1296 ggg N;2555 dgg E t;1187 een B b k;1188 een B b s;1189 gbb N t;1190 gbb N t;5551 nbb W t;5760 nbb N t;5762 ccb N w k:R t;5638 gbb W t;1184 ggb N k t b;973 ggb N;1181 ggg W t;1182 ggg W t;1183 ggg W t;5753 ggg W t;972 ggg R p;1043 dgg O p k;1044 dgg O k s;1179 nbn W 2;1180 nbn W 2;1168 gbb N t;1048 ggg N t;1049 ggg N s;1041 bbb S s p;1050 ngg T k;1051 ngg T k;1052 ngg T k s;971 ggb R t;1042 bbb R t;1053 ggb N b t
1260 ngg N t;1261 ngg N t;2558 ngg N t;5606 nbb R t;1059 ngg N t p;587 een O t;589 een N t;1185 nnn N t;1186 nnn N t b;1167 ggb W 2;557 ggb W p;1193 yyy N 2 t;925 ccc N;1194 ccc W;5731 ccc N;5737 ggb W p t;920 gbb N t;926 pgb N;935 nbb N t b;936 OOc N;5654 ccc W t;943 bbb N u;944 bbb N u;945 gbb N t;5678 ngg O t;5744 bbb N;1191 cbb W t;5537 nnn W t;2475 ggg N;954 ccb N b;955 cce B k p;956 ccb B k p b t;937 gbb N;1196 dgb W s p t;1197 dgb W t;5730 bbb N t;951 ggg N t;1192 gbb W t;938 nnn W t;939 nnn W t;965 nbb W t s;562 dgb R b;563 dgb R;564 ggg N t;568 dgb W t;569 dgb W t;1175 ggb R t;1195 nnn W t;952 gbb N;953 gbb N;962 bbb N p;963 nbb W p;964 nbb W p;5585 nbb W p;5708 nbb B;1172 bbb N t;1198 ggb N;5556 ggg G t;960 dbb N 2 t;2565 bbg N 2;961 nbb N t;1170 nbb N t;5642 nbb N t;977 ggg B;978 ggg B;1215 wwb N s;894 nbn W s;913 cce W k b;914 cce E k b;915 nne W s;1038 ggg W t;1039 wgg W;1040 ggg W k t;1203 bbb W t;895 nbn W k s
1204 bbb N t;909 een R t;910 ggg R t;929 ggg N p;930 eeg N 2 s;932 neb N 2 t;933 nee N 2 t;1031 wwg N;911 cce W k 2 s f:R;919 yss N k p t;924 nbb O 2 t;540 gbb N t;927 wwe N 2;931 ngg W t;1029 gbb N;1030 gbb N;2569 ccb W;918 ccc W k:N;923 ccc W k 2 s;916 gbg W 2 t;917 www E p;921 ggg W 2 t;922 www E p;928 ggg W 2 t s;556 bbb W;1027 yyc W k k:P;1035 yyy W k k:P;1036 yyy W k k:P;1037 dgg W s u;5628 nnb W t;2576 ggb W t;1211 yss N k;5710 bbb N t;1396 gbb N t;1398 gbb N t;1399 gbb N t;1406 gbb N t;5727 ggg W;278 cbb W b t p;1397 ggg W t;1403 ggg W t;1404 ggg W;1405 www W k:B;1407 ggw E t;1408 ggw E t;5616 www W k:B t;1014 ggg N p s;1010 dbg E t;1011 dgg E t;1012 dgg S k p b s;1411 gbb B k t;1412 gbb B t;277 ccg O k:c p t;1402 ggb N t;2541 ggb B t;5576 ggb B t;5640 gbg O t;5795 ccg O k:c p;1020 cce W;1021 cce W k;2482 bbb O p;990 ggg E k s;991 ggg E k s;992 ggg E k;1392 bbt N t;1394 ggg W t;984 ggg R p t b;988 ggg R p t s;989 ggg R t;1290 wwb R t;1001 dgb N k;1006 dgb N k;1389 osb N k t;1390 osb N k t;1000 ngg B p
5549 gbb N t;1007 ngg D k t;1008 ggG W t;2549 ggb T t b;5796 ggG D k t;1004 ggb B t f:N;1005 ggb B t f:N;1015 ggb W t s;1276 gbb B t;1415 ggG W p t;5764 bgb N 2;1018 gbb N t;1272 ggg D k 2 p s;1273 ggn W k 2 t;1274 ggg W k t b;1275 ggg S t;5569 ggn N t;1003 ggb N t;1414 ggG W t;2548 ggb N t;475 ggb D t;1388 ggg W t;1393 ggg W t;5534 gbb W t;273 gbb O k b t;274 gbb B k t;275 gbb B k t;5871 bbb N t;470 bbb N t;471 bbb N t;1432 dgb W;5658 gbb N t;1424 gbb D t;1427 www W t;1428 gbb D t;1429 gbb D b t;1431 dgb W;1387 kgg W t f:N;1391 kgg W t f:N;1420 bbb N;1422 bgb D k 2 b;1423 gbb R k p b;5625 bbb N;1430 wbb W t;2553 bbb N t;1421 gbg W t;1425 ggg W t p;999 ngg W p t;1002 ngg W t p;1410 wws B k 2 s f:B k:b;1413 www W k p s;1416 dgg W s;5564 www W k p;1400 ggg W 2 s;1409 ggg W k s;1417 ggg W s;1418 ggg W s;5594 ggg W s;1419 gbg W 2 p t;2542 gbg W 2 p t;5677 ggg D k t;1455 bbb N;1468 gbb R t;5599 nnb W t;5634 bbb N;451 ggb W t;5554 ggg N t;1467 ggg N k f:N p;1469 pbb W p t;5711 ggb G t;469 bbb R t;1472 bbb W s;5592 ggb S t;5721 ggb S;997 ngg W
1473 ngg W k p b;464 bbb N t;467 nbb O k t f:N;474 dgb W t p;1474 dgb B;473 bbb S u;472 gbb N s t;476 gbb N s;479 dgg W k p t f:N;1470 bbb N t;1471 ngb W;463 bbb N s;980 gbb W t;981 vvg E k 2 s p t;982 vvg E k 2 p t b;5763 gbb W t;1458 dgg W k f:N t;966 www W;976 ggg W 2 p;1297 ggg W s;995 ngg D k t;996 ngg B k t;1457 dgb G f:N t;993 ggb N s t;994 ggb N t;1292 dgg W k f:N t;5835 gbb N t;5861 ngb W t b;985 bbb N t;1295 gbb R t s;5665 bbb N;5782 gbg N;1395 dgg W;983 dbb R t;986 bbb N t;987 dbb R t;686 www W f:B k:b 2 s'''
FR=dict(N=[.24,.09,.035],W=[.72,.72,.70],B=[.03,.03,.032],R=[.36,.05,.04]);TR=dict(R=[.46,.15,.10],O=[.55,.24,.08],g=[.22,.27,.15],M=[.45,.62,.55],P=[.44,.18,.20],N=[.20,.10,.06],B=[.03,.03,.032],b=[.03,.03,.032],y=[.58,.34,.08],c=[.60,.52,.36])
L={};two=set();cp=lambda k:json.loads(json.dumps(MA[k]))
for a in TX.replace('\n',';').split(';'):
    i,m,g,*sw=a.split();i=int(i);q=random.Random(i);k=dict(w=cp(m[0]),s=cp(m[1]),y=cp(m[2]),yh=round(q.uniform(1.35,1.85),2),g=GC[g])
    if m[2] in'yecopkvwuPOM' and len(k['y'])>2:k['y'][2]=.45
    for s in sw:
        if s=='2':two.add(i)
        elif s=='k':k['gk']=2
        elif s=='t':k['tr']=1
        elif s=='b':k['bo']=1
        elif s=='p':k['p']=1
        elif s=='u':k.update(u=1,p=0,tr=0)
        elif s=='s':k['st']=1
        elif s=='w':k['tw']=2
        elif s=='h':k['tw']=1;k['hc']=[.36,.06,.06]      # the flared hat of red sheet metal
        elif s[:2]=='f:':k['fr']=FR[s[2]]
        elif s[:2]=='k:':k['t']=TR[s[2]];k['pp']=['c',TR[s[2]],.25]
    L[i]=k
# garages with tall doors, shut in every picture: a plain front without a board
def before(i):h=H[i];return(h[0]-math.sin(h[2])*20,h[1]+math.cos(h[2])*20)
SH={i:(before(i),0,None,w,['build']*n) for i,w,n in((686,'w',2),(977,'b',2),(978,'b',2),(1179,'w',2),(1180,'w',2),(910,'g',2)) if H[i] and i not in J['drop'] and H[i][3]>0 and not(len(H[i])>9 and H[i][9]==1)}
shut=bare=tuple(SH)
for i in SH:L.pop(i,None);two.discard(i)
SEEN=[[-274,-607],[-910,-488],[-886,-524],[-734,-473],[-806,-486],[-832,-495],[-740,-499],[-782,-506],[-848,-522],[-750,-531],[-837,-548],[-868,-552],[-757,-568],[-805,-575],[-845,-587],[-778,-592],[-630,-464],[-572,-470],[-709,-492],[-656,-497],[-599,-502],[-677,-518],[-652,-538],[-710,-564],[-674,-566],[-612,-570],[-587,-590],[-691,-591],[-721,-604],[-509,-480],[-464,-484],[-514,-511],[-426,-521],[-545,-530],[-487,-530],[-571,-532],[-435,-553],[-468,-553],[-563,-556],[-506,-566],[-451,-581],[-478,-591],[-335,-478],[-307,-480],[-420,-481],[-381,-500],[-317,-507],[-352,-513],[-330,-535],[-292,-540],[-407,-543],[-378,-556],[-345,-563],[-311,-563],[-272,-576],[-301,-590],[-350,-594],[-234,-467],[-242,-522],[-262,-547],[-929,-460],[-446,-459],[-465,-309],[-439,-339],[-489,-344],[-541,-349],[-569,-367],[-514,-368],[-470,-396],[-502,-397],[-542,-424],[-477,-434],[-550,-452],[-491,-455],[-573,-315],[-627,-324],[-599,-324],[-646,-349],[-651,-375],[-584,-393],[-617,-402],[-649,-404],[-592,-422],[-611,-440],[-681,-445],[-765,-446],[-800,-454],[-1021,-320],[-997,-357],[-978,-385],[-947,-432],[-1128,-159],[-1102,-197],[-1077,-235],[-1059,-263],[-1040,-292],[-594,-284],[-490,-159],[-501,-188],[-462,-200],[-496,-223],[-520,-249],[-550,-258],[-497,-277],[-448,-283],[-557,-289],[-475,-9],[-501,-53],[-496,-85],[-468,-101],[-441,-116],[-476,-132],[-619,-19],[-591,-30],[-1172,-92],[-1147,-130],[-672,10],[-646,-4],[-556,19],[-453,8],[-363,-464],[-261,-353],[-262,-395],[-245,-414],[-353,-312],[-317,-316],[-414,-336],[-290,-338],[-349,-351],[-325,-372],[-364,-378],[-297,-385],[-399,-392],[-385,-414],[-345,-414],[-317,-427],[-286,-429],[-399,-442],[-430,-366],[-430,-433],[-435,-183],[-415,-160],[-372,-160],[-302,-165],[-347,-169],[-278,-187],[-350,-203],[-382,-205],[-406,-226],[-330,-227],[-270,-228],[-307,-246],[-419,-248],[-364,-268],[-399,-272],[-290,-278],[-378,-294],[-245,-165],[-251,-192],[-265,-296],[-243,-54],[-358,-9],[-327,-14],[-399,-25],[-300,-30],[-375,-35],[-354,-50],[-392,-62],[-311,-76],[-409,-88],[-280,-89],[-311,-104],[-331,-129],[-404,-133],[-275,-135],[-427,-8],[-277,19],[-342,18],[-371,15],[-235,19],[-212,-798],[-76,-638],[-110,-663],[-166,-619],[-183,-647],[-216,-653],[-135,-682],[-167,-692],[-217,-704],[-179,-720],[-219,-736],[-191,-750],[-149,-458],[-182,-482],[-208,-498],[-168,-506],[-141,-521],[-207,-545],[-171,-562],[-130,-567],[-228,-578],[-149,-592],[-93,-469],[4,-482],[-69,-511],[-2,-513],[-40,-524],[-112,-533],[-9,-547],[-23,-575],[-101,-580],[-72,-592],[-42,-600],[45,-344],[36,-385],[-49,-317],[-17,-338],[-78,-355],[-39,-363],[-115,-372],[-63,-399],[-102,-414],[-34,-419],[25,-425],[-3,-435],[-77,-448],[15,-454],[-218,-320],[-155,-339],[-183,-341],[-211,-345],[-230,-370],[-145,-379],[-187,-379],[-215,-397],[-168,-404],[-127,-405],[-206,-423],[-123,-441],[-201,-454]]
drop=[]
GUESS=[]
for i,h in enumerate(H):
    if not h or i in L or i in SH or i in J['drop'] or h[3]<=0 or len(h)>15 or len(h)>14 and isinstance(h[14],dict) or len(h)>9 and h[9]==1 or min(math.hypot(h[0]-x,h[1]-z) for x,z in SEEN)>42:continue
    q=random.Random(i);near=sorted((math.hypot(h[0]-H[j][0],h[1]-H[j][1]),j) for j in L if H[j] and j not in GUESS)[:4];GUESS.append(i);k=json.loads(json.dumps(L[q.choice(near)[1]]))      # like one of its neighbours
    k['yh']=round(q.uniform(1.4,1.8),2);k['g']=GC[q.choice('WWNNRG')];k.pop('u',0);L[i]=k
CON=[.33,.34,.35]
for i,k in L.items():
    h=H[i]
    if not h or len(h)>9 and h[9]==1 or i in J['drop']:continue
    if k['w'][0] in'pbty':k.setdefault('t',CON)
    while len(h)<15:h.append([0,0,.5,None,0][len(h)-10])
    h[14]=h[14] or 0;h[8]=2 if i in two else 1
    if i in two or h[14]>5:h[14]=0
    if k['w'][0]=='t' and i not in two:   # a low byre of rubble, often under a blue sheet
        h[14]=3.2
        if k['g']==GC['T']:k['pp']=['s',[.045,.15,.36],.3]
    H[i]=h[:15]+[k]
    fg=h[4]/2-h[7]-h[6]/2
    if h[3]>0 and fg<3:m=min(3-max(fg,0),h[6]*.28);h=H[i];h[6]=round(h[6]-m,2);h[7]=round(h[7]-m/2,2)
for i,(at,k,c,w,tr) in SH.items():
    h=H[i];t=h[2];best=max(range(4),key=lambda n:-math.sin(t+n*math.pi/2)*(at[0]-h[0])+math.cos(t+n*math.pi/2)*(at[1]-h[1]));t+=best*math.pi/2;pw,pd=(h[3],h[4]) if best%2==0 else (h[4],h[3]);d=min(9.5,pd-1.6);ww=round(pw-.5,2)
    b=dict(u=[[1,a,0 if i in shut else 1,999 if i in bare else -2] for n,a in enumerate(tr)],k=k,w=dict(g=[.42,.42,.41],b=[.46,.45,.43]).get(w) or MA[w][1],h=6.8 if i in shut else 4.3)
    if c:b['c']=c;b['d']=1.9
    H[i]=[h[0],h[1],round(math.atan2(math.sin(t),math.cos(t)),3),round(pw,2),round(pd,2),ww,round(d,2),round(pd/2-1.5-d/2,2),1,1,0,0,.6,None,b]
# ── public places ──
pl=J['places'];P=lambda *a:next(q for q in pl if q['at']==list(a));c_=lambda r,g,b,d=.3,k='c':[k,[r,g,b],d]
P(-520,-548)['col']=dict(w=c_(.60,.52,.40),y=['b',None,.4],t=[.46,.15,.10])
P(-552,-868)['col']=dict(w=c_(.34,.34,.33,.5,'p'),y=['b',None,.4],t=[.34,.35,.36])
P(-250.07,-144.26)['col']=dict(w=c_(.34,.33,.31,.5,'p'),y=['b',None,.4],t=[.10,.24,.44])
P(-238,-97)['col']=dict(w=c_(.33,.33,.32,.5,'p'),y=['b',None,.4],t=[.34,.34,.33]);P(-220,-60)['col']=dict(w=c_(.33,.33,.32,.5,'p'),y=c_(.62,.60,.54),t=[.34,.34,.33])
P(-232,-270)['col']=dict(w=c_(.60,.52,.40),y=['b',None,.4],t=[.34,.33,.30]);P(-188,-143)['col']=dict(w=c_(.60,.55,.44),y=['b',None,.4],t=[.30,.12,.08])
J['parks'][3][2]['f']=2      # red bars between grey posts round the green with the curved paths
J['parks'].append(['',[[-265,-721.5],[-199,-747.5],[-192.5,-728],[-256,-703.5]],{'huts':[[-206,-741.5,7,5]],'rings':[[-229.5,-727,4]],'gate':[-224,-715.8],'line':None,'dry':None,'f':2}])
J['paths']+=[[[-233.4,-726],[-258,-714],[-250,-709.5],[-229.5,-723]],[[-229.5,-731],[-232,-734]],[[-225.6,-727.5],[-201,-737]],[[-227.5,-723.6],[-224,-716.8]]]
J['parks'].append(['',[[-404,-75],[-382.5,-86],[-359,-66],[-386,-52.5]],{'huts':[],'rings':[],'gate':[-393,-80.6],'line':None,'dry':None,'f':1}]);J['paths'].append([[-392.5,-79.8],[-383,-70],[-372,-60.5]])
# ── things ──
def far_parts():
    """a tile holds points up to 204 m from its middle: buildings of a place farther off become a place of their own"""
    for p in list(J['places']):
        mid=lambda q:(sum(a[0] for a in q['p'])/len(q['p']),sum(a[1] for a in q['p'])/len(q['p']))
        off=[(k,q) for k in('parts','pave') for q in p[k] if max(abs(mid(q)[0]-p['at'][0]),abs(mid(q)[1]-p['at'][1]))>70]
        if not off:continue
        for k,q in off:p[k].remove(q)
        for kq,q in off:
            n={k:(v if k in('front','road') else [] if isinstance(v,list) else {} if isinstance(v,dict) else None if k in('wall','name') else v) for k,v in p.items()}
            n['at']=[round(v,1) for v in mid(q)];n['name']='';n[kq]=[q]
            if 'col' in p:n['col']=p['col']
            J['places'].append(n)
B=J['bazaar'];Z=J['zip'];S=[];T=[];WL=[];CAN=[];CL=[];r1=lambda p:[round(float(v),1) for v in p]
put=lambda k,x,z,yaw=0,*a:S.append([k,round(float(x),2),round(float(z),2),round(float(yaw),3),*a]);tree=lambda k,x,z,s:T.append([k,round(float(x),1),round(float(z),1),round(float(s),2)])
def wire(p,h=1.3,style=0,k='wire',*a):
    for u,v in zip(p,p[1:]):
        l=math.hypot(v[0]-u[0],v[1]-u[1]);n=max(1,round(l/19));q=[(u[0]+(v[0]-u[0])*t/n,u[1]+(v[1]-u[1])*t/n) for t in range(n+1)]
        for e,f in zip(q,q[1:]):put(k,(e[0]+f[0])/2,(e[1]+f[1])/2,0,r1(e),r1(f),h,style,*a)
def hut(x,z,w,l,h,a,c=[.045,.13,.34]):CAN.append([0,[r1((x+u*math.cos(a)+v*math.sin(a),z-u*math.sin(a)+v*math.cos(a))) for u,v in((-w/2,-l/2),(w/2,-l/2),(w/2,l/2),(-w/2,l/2))],h,h+.25,c,15])
HW=[0,4.3,5.2,5.6,9];hw=lambda e:(e[4] if len(e)>4 and e[4] else HW[e[2]]);LS=[shapely.LineString(R[O[i]:O[i+1],:2]) if e[3]>1 else shapely.Point(R[O[i],:2]) for i,e in enumerate(E)];LN=[a.buffer(hw(e)+.15,cap_style=2) for a,e in zip(LS,E)];TR=shapely.STRtree(LN);on=lambda g:len(TR.query(g,predicate='intersects'))>0
F=list(polygonize(unary_union([a for a in LS if a.geom_type=='LineString'])));face=lambda x,z:next((f for f in F if f.contains(shapely.Point(x,z))),None)
def ring(f,d):
    g=f.buffer(-d,join_style=2);g=max(g.geoms,key=lambda a:a.area) if g.geom_type!='Polygon' else g;return [r1(p) for p in g.simplify(.5).exterior.coords]
def along(l,step,off,z0,z1,fn):
    for s in np.arange(step/2,l.length,step):
        p=l.interpolate(s);u=l.interpolate(min(s+1,l.length));v=l.interpolate(max(s-1,0));k=math.hypot(u.x-v.x,u.y-v.y) or 1;x,z=p.x-(u.y-v.y)/k*off,p.y+(u.x-v.x)/k*off
        if z0<z<z1:fn(x,z)
def side(i,want,s0=4,s1=4,off=2.4,st=1,h=1.4,k='wire'):
    a=LS[i]
    for s in np.arange(s0,a.length-s1,16):
        p,q=a.interpolate(s),a.interpolate(min(s+16,a.length-s1));l=math.hypot(q.x-p.x,q.y-p.y)
        if l<2:continue
        n=(-(q.y-p.y)/l,(q.x-p.x)/l);g=1 if n[0]*want[0]+n[1]*want[1]>0 else -1;o=hw(E[i])+off;wire([(p.x+n[0]*g*o,p.y+n[1]*g*o),(q.x+n[0]*g*o,q.y+n[1]*g*o)],h,st,k)
# the western road: wire on leaning posts of concrete before the orchards
for i in range(247,256):
    if -260<CEN(i)[1]<-80:side(i,(-.85,-.5))
side(677,(1,.1),h=1.5,k='mesh');S[:]=[q[:7]+[1]+q[8:] if q[0]=='mesh' else q for q in S]      # blue netting before the orchard in the east
for a in([(-680,4),(-664,17)],[(-634,-331),(-618,-318)],[(-476,-106),(-461,-94)]):wire(a,1.8,0,'mesh')
# kerbs of yellow and white and round clipped trees where the pavements are broad
for i in(296,301,303,312,316):
    a=LS[i]
    if a.geom_type!='LineString':continue
    for o in(-1,1):
        q=a.parallel_offset(hw(E[i])+.12,'left' if o<0 else 'right');q=max(q.geoms,key=lambda g:g.length) if q.geom_type!='LineString' else q
        if q.length<14:continue
        q=[q.interpolate(s) for s in np.linspace(6,q.length-6,max(2,round((q.length-12)/18)+1))]
        for u,v in zip(q,q[1:]):
            m=shapely.LineString([u,v])
            if not any(LN[j].intersects(m) for j in TR.query(m) if j!=i):put('kb',(u.x+v.x)/2,(u.y+v.y)/2,0,r1((u.x,u.y)),r1((v.x,v.y)),1.1)
        along(a,10,o*(hw(E[i])+.8),-900,900,lambda x,z:rng.random()<.6 and tree('olive',x,z,rng.uniform(.4,.6)))
for i in(921,):
    for o in(-1,1):along(LS[i],11,o*(hw(E[i])+.75),-900,900,lambda x,z:rng.random()<.6 and (put('cage',x,z),tree('shrub',x,z,rng.uniform(.25,.4))))
# young trees round the open green in the west
f=face(-560,-405)
if f and f.area<9000:
    r=shapely.LineString(ring(f,6));along(r,9,0,-900,900,lambda x,z:tree('oak' if rng.random()<.6 else 'shrub',x,z,rng.uniform(.3,.45)));CL.append(ring(f,7))
# the mast of red and white lattice, two cabins and a transformer on the bare lot, lorries on the gravel, a loader
put('mast',-105,-345);put('cabin',-392,-82,.5,6,2.4,2.5,[.60,.60,.58],[.34,.35,.36]);put('cabin',-384,-77,.5,6,2.4,2.5,[.60,.60,.58],[.34,.35,.36]);put('trafo',-396,-88,.5)
put('lorry',-262,-524,.9,[.10,.22,.42]);put('lorry',-270,-516,.9,[.58,.40,.06]);put('load',-258,-512,2.1)

# nothing of all this stands in a street, in a house or in a wall
bx=[]
for i,h in enumerate(H):
    if h and i not in J['drop']:
        c,s=math.cos(h[2]),math.sin(h[2]);bx.append(shapely.Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((-h[3]/2,-h[4]/2),(h[3]/2,-h[4]/2),(h[3]/2,h[4]/2),(-h[3]/2,h[4]/2))]))
TB=shapely.STRtree(bx);inh=lambda g:len(TB.query(g,predicate='intersects'))>0
S=[q for q in S if q[0] in('kb','flat') or not on(shapely.LineString(q[4:6]) if q[0] in('wire','rail','pick') else shapely.Point(q[1:3])) and not inh(shapely.Point(q[1:3]))];T=[q for q in T if not on(shapely.Point(q[1:3]).buffer(.5)) and not inh(shapely.Point(q[1:3]))]
CAN=[q for q in CAN if not (on(shapely.Polygon(q[1])) or inh(shapely.Polygon(q[1]))) or print('roof in the way',q[1][0])];WL=[q for q in WL if not on(shapely.LineString(q[:2])) or print('wall in the street',q[:2])]
Z['sc']+=S;Z['clear']+=CL;Z['conc']=sorted(set(Z['conc'])|{i for i,e in enumerate(E) if e[2]==2 and e[3]>1 and -640<CEN(i)[0]<-420 and -560<CEN(i)[1]<-420})
B['tr']+=T;B['wl']+=WL;B['can']+=CAN
C['art']=[q for q in C['art'] if math.hypot(q[0]+433.7,q[1]+616.7)>2]      # picture 0095 stands beside it: an empty green, no monument
YE=[.78,.43,.05];h=H[957];h.extend([0]*(14-len(h)));h[14:]=[h[14] if len(h)>14 else 0,{'w':['c',YE,.15],'s':['c',YE,.15],'y':['c',YE,.15],'c':[.8,.72,.55],'yh':1.8,'g':[.62,.10,.16],'gk':2,'t':[.8,.74,.6],'fr':[.8,.8,.78]}]      # picture 0270: the ochre corner house with the pink gate
C['zip3']=1;wr('map.json',M);wr('houses.json',H);wr('places.json',J)
print('things',len(S),'trees',len(T),'by the pictures',len(L)-len(GUESS)+len(SH),'guessed',len(GUESS))
