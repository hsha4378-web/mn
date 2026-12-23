# The middle, the east, the south and the south-west of the town as 360 pictures of 360 degrees show them (town_07 to town_12): grey plaster and blocks around the bazaar, the salmon villas of the south-west, painted houses of the south, the public buildings, the gravel streets, the planted medians, the water towers.
#   zip07.py <map folder>       after zip13.py. Everything happens once (map.json city.zip7); restore the map before a second run.
# Only positions, sizes, kinds and colours read off by eye are kept here; the pictures themselves are neither in the repository nor in the app. x east, z south, metres.
import sys,json,math,random,numpy as np,shapely
from shapely.ops import polygonize,unary_union
from PIL import Image,ImageDraw
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges']
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);O=np.cumsum([0]+[e[3] for e in E]);rng=random.Random(7)
if C.get('zip7'):sys.exit('zip07 is already in the map')
# ── surfaces: pale gravel in the east, the west and round the sports ground; the middle and the south stay paved ──
sf=list(C['sf']);CEN=lambda i:R[O[i]:O[i+1],:2].mean(0)
for i,e in enumerate(E):
    x,z=CEN(i)
    if e[2]>2:continue
    if x>95 and -340<z<62 and x<660 or -30<x<96 and -215<z<-15 or -900<x<-490 and 20<z<420 or i in(803,804,805,799,801,2083,373,375):
        for k in range(O[i],O[i+1]):sf[k]=':'
C['sf']=''.join(sf)
# ── houses: walls front, side, yard; gate; the rest are switches ──
MA=dict(g=['p',[.275,.285,.305],.45],G=['p',[.34,.35,.365],.35],d=['p',[.19,.21,.235],.35],b=['b'],l=['b',[.56,.54,.50],.3],s=['s',[.50,.51,.52],.25],w=['c',[.68,.68,.66],.2],e=['c',[.60,.52,.40],.35],c=['c',[.66,.60,.44],.25],y=['c',[.60,.43,.17],.3],o=['c',[.55,.27,.13],.3],p=['c',[.60,.33,.29],.3],r=['y',[.30,.19,.13],.5],n=['p',[.34,.28,.20],.6],t=['t',[.20,.17,.135],.8],k=['c',[.33,.095,.06],.3],v=['c',[.40,.42,.26],.3],u=['c',[.44,.52,.58],.25],q=['t',[.52,.48,.40],.4],
    z=['y',None,.5],P=['c',[.62,.27,.33],.25],R=['y',[.30,.09,.05],.3],m=['y',[.42,.20,.11],.3],j=['y',[.42,.28,.19],.3],i=['c',[.66,.54,.50],.3],Y=['c',[.66,.60,.36],.25],X=['c',[.60,.48,.28],.25],h=['c',[.35,.20,.18],.3])
GC=dict(W=[.60,.60,.57],B=[.03,.03,.032],N=[.16,.085,.045],R=[.34,.045,.035],D=[.17,.02,.02],O=[.44,.15,.04],G=[.27,.28,.29],S=[.36,.42,.50],E=[.52,.42,.28],T=[.05,.28,.42],V=[.10,.26,.20],M=[.30,.55,.42])
TX='''452 gtn N;455 dgb W s;457 www W;458 www W;5579 www W;468 dlb W t;1368 ppp E k:p;1369 ggg E k s;1459 ggb E t;1460 ggb E t;1461 bgb D;1462 nnb N;1465 gbb N t;5680 wbw W t;1363 PPP W k;1466 bsb G;1355 ggg W t;1359 ggg D t;1364 gbg D k;1365 ggg D s;2564 ggg W t;1356 qqg N;1357 qqg N t;1360 qqg N t;1361 ggg N;1362 ggg N;1366 Ggg R 2 k;5755 qqg N;1341 dbg N;1344 dbg N;1433 cbg N;1435 vbg W;1479 wwp W 2 s;1492 ewp W;416 gbb N;1488 gbb W s;1489 zbb N 2 u;5714 ggg W t;5799 ngb W t;413 dgb W b t;417 ggg W;418 ggg W;1484 gbg W s;1485 bbg E s t;1486 gng E t;1487 ggg W t;419 gbg W t;420 gbg R t;440 ggt E 2 k t;441 ggg E 2 k b t;5543 dgg W t;5808 gbg W;1497 egg E;1498 dgg W 2 p;1495 ewe O 2 s;1496 ywy O 2 k;2489 wgw W p s;442 ggb W t;446 ggg W;1493 dgd W 2 s k;1494 ddg R 2 t;447 qqq N;460 bbb B 2 t;456 wgw B t b;1464 bbb R t;1367 wgg W t;1456 bbb O k t;1463 gtb S t;453 bbb S t;454 bbb S t;1454 bbb W p;5643 bbb W t;5559 eee N t;405 gsb W t;406 gsb W t
407 bbb W;408 gbb W;409 bbb W b t;1702 dgg W k;1703 dgg W 2 k s;1704 geb R t;412 gbq B;429 rgw B k t;430 rgw B k s;431 bgw B k s t;1444 ooo O k:k;1506 ngn W;5683 ooo O;387 ggg N s;381 gbg N t;1707 www W k:y;1708 www W k:y;1443 eoe W k:o p;1513 ggg S;5825 eoe W k:o p t;386 nnn B;398 nnn N;1508 pgb S 2;380 owp W t;5742 ygg W 2 s;1475 egt W k;1436 gbg S s;1437 gbg S s;1441 yeG W t;1442 yeG E t;397 gbb N;425 bsg W;426 gsg W 2;1701 ggg N;1434 gbb W b t;2568 rer N k:o p k;1476 wgw B p t;1477 rbr N b t p;1478 rbr N b t p;414 ggg R t;415 ggg O t;427 dgg R t;428 dgg R t s;424 nbn W;1480 ggg O p k t;1481 ggg O p k;2488 ggg R t;1342 nbn N t 2;1343 nbn N t;1440 nbn W;1482 gbb B p;1490 ggn R p t 2;1491 dgn W 2 s;1450 gog B;1447 vvv W t;5696 vvv W t;1439 gbt R t;1438 nbt W;367 wnp W k:p;376 qbg N s;388 gbb R t;389 bbb W;390 bbb W t;391 ngg W t;1715 nnn W t;1717 wwn W;377 qbb R s;378 qbb N t;379 qbb R t;1507 pbb D t k:k;1514 bbb N u;1515 bbb N u;1516 bbb N u;1517 bbb N u;235 bbb D s
5801 ggg W k p f:N;230 dsg W p;5875 bbl W k t;231 bbb G u 2;1699 gsb W p;1700 ggb D k t;2561 tbl O;1677 dgb W t;410 bbb N u;411 qgg D;434 gsg W;421 ggb N t;422 ygg W t;439 gbb W;443 lbb N;444 lbb N;423 ngg N t;5557 tsb N;5879 bbb E 2 k;445 ggg B k;449 ggg W k s;450 ggg W k;1692 vgv W t;1693 vgv W t;1695 nsb W;1696 dgb G t b;1694 dgb W 2;232 dsb N;1697 ggg S k t;1698 ggg S k t;239 bbt N t;465 gbb N;466 gbb N;5545 bbt N t;1678 nsb G s;1752 ggg O s;1755 dgg O k s;1756 dgg E k;1757 dgg E k;1758 nsn E k;1759 nsn E;1679 nbb N t;1680 wgw N t;1681 wsw O k t;1751 gbn N t;216 dgg V k s;1748 nnb N t;1749 bsb N u;1760 bsb N s;1750 bbb N u s;1746 cpw W k:r;1747 cpw W k:r t;5815 ugw W t;217 bbb N k p;218 bsb N s;219 bbb B p s;220 bsb W t;221 bsb E b k;222 bbb N t;233 dgg S k;234 dgg S k s;2457 dgg S k b;1744 gbb N t;1745 gbb N t;1671 pbb N 2 u;1743 ggg E k;1762 ggg W t;1738 PPP W s t;1739 PPP W s t;1763 gsg W t;1764 wgw D t;1765 cpc D k:p t s;1766 cpc W k:p t k;1771 ggg W t;1772 rgr W k t
1754 nbb E t;1672 ngn W t;1669 RgR B k b;1670 RgR B k b;1673 RgR B k s;1674 RgR B k b;1675 RgR W k;1723 ggb D k b t;5817 ggb D t;5827 ggb B t;1709 ggg W t;1710 ggg B s;1711 ggg B s;1716 GGG R 2;1724 ggg N k 2;5610 ggg W t;1668 egg S k t;1726 ggg B k s p;1727 ggg B k p t;1728 ggg T t b;1712 gbb S;1713 bbb S u;1714 bbb S u;1683 mgm D k;1729 dsn S t;5820 gbb D k;1665 gbg O k s;1666 gbg O;1667 gbn O k s;1684 ggb W t;5873 gbg O s;403 jgj W k s;404 jbj W k p;1705 ypy W k:p s 2;1706 ypy W k:p;402 mmm W p;1663 bsb N;1664 bsb N;1682 gbb N t;399 gbg W k;400 dgg W k;401 dgg W t b 2;5649 ggg W;1676 ggb D k t;432 ugb W k t;433 ubt W k;382 neg N t 2;383 gbb W k;1718 ggg W t;5810 ggg N t;1725 ggg W;1719 nnn T;1720 gnn N 2;1721 nnb W 2;1722 wgw W k:v b;4072 nnb N t;4074 ggb N;4075 ggb N k;5839 nnn N t;31 nnt N t;34 ntt N t;5718 nnb R t;26 dbb N t;32 nbb W t;237 nne W t;5872 nne W k t;225 rgg W t b s;5838 dbd N s;226 bbb B t;227 cwe W t k:y;228 gsb N s;5781 gsb N s t;223 nbt N t;224 nbt N t;204 ggg E k t
209 bbb N t;210 ggG W s;208 ggb R t s;212 bbb N t;2572 bbb N u;188 wwp T t;1646 wgg N s t;1645 dgg N t;201 wgg W k;2184 bbb W t;192 dgg R k p t;193 gbb D t s;1661 gsb N;200 ngb O t k;189 bbb N u;190 dgg W;1662 bbb N u;196 bbt N t;197 dgg W k t p;5552 ttt N;202 ggb R t;203 bbb N u p;205 gbb W;206 ggg N k t;207 ggg N t;211 ggg N t;194 neb N t;1770 dsg N t s;198 gbg W t;5647 nbb W t;1658 pwp E k:o;1659 pwp E k t;1660 ggw W b;5659 bst N;1656 ntb N t;1657 ntb N t;1742 ppp W k:k 2 b;1740 bbb W u;1741 bsb W;1773 dbb N t;213 csc W s k:n;5813 gsb N;5826 hsb N;214 ggg B t k;215 ggw W t k;1767 dgg W k f:N t;1768 dbb W t;2189 gsb N t;1653 tst N;2190 tst N t;5732 ttt N t;1654 gsg N t;191 bbg W t s;195 bbg W p t;199 ggy N t;2573 ybb N t;182 qqq N;5842 qqq N u;763 nnb N s;764 nnb N t;868 ggb R t;756 nnn N t;757 ddd N p t;842 qqq W;843 nnn B 2 t;5571 eng R t b;5572 gsb N;839 qqb W;840 cqc W k:p s;841 ccc E k:p;758 qqq N;849 ggg G k p s;721 gbg W t b;5691 gbg W t;5780 ttb T t
847 ccc W;848 cmm N;844 ggb W k p;845 ggg D k p t;846 ggg D t;717 ddg W k t;722 dgg O;723 dgg W k t;724 dgg W k t;855 wwg B;856 ngn B;857 gbb W;858 gbb N;116 ttt N t;716 nnb N 2 s;718 bbg W 2 s t;725 wwg W f:B t;726 bbg W 2 s;727 ggg W t;728 gbg W k t s;729 gbg W k t p;852 bbb N;853 gbb N;854 qqq N;765 bbb N;766 bbb N t;767 bbb N t;5862 ggb R b t;514 bbb N t;2465 qqb N t;538 gbb O t;539 gbb O t;850 dqq N t;851 qqq W;830 wwb N;834 ggn N t;825 nnb W t 2;508 gsg N;5694 ttt T;503 qqq N;506 gqg N;5590 qqq N;495 wgw W f:N k:b;496 www W s;497 qqq N t;498 qqq N t;502 www W s f:N;869 gbb O;870 gbb O p;871 bbb O;752 wsg D k s t;753 ssg D k;754 rsn N s p;5698 ttt T t;743 gsg N;740 ngb W t;741 wgb V k;742 wgb W;749 ggb D t b;750 nnb W t;751 www V k 2;735 rgg E k p;736 rgg E s t;828 bbb N u;833 bbb N u p;829 gbb R t;5856 gbb R t;732 ggg W k t s;733 ggg D k p t;734 ggg D k s;827 ggg M;832 ggg M k b;492 ggg N p t;499 ggg N p s t;500 ggg N
501 ggg N;824 bbb N t b;5769 psb N;739 ggb N;748 ggb N p;5662 ttt T t;831 nnb N;867 nnb W s;5791 gsb N t;493 ggg W;494 ggg B k t;823 ggb R;5587 nsb R s;738 ggb W t s;731 nnb N;759 nnb W;760 nnb W;761 dgg W;762 dgg W;826 nbb W;118 ngg W s;119 ngg W t b s;120 nqb D b;755 ggb D t b;5604 ngg W;5819 ntb N;2587 sbb N;5644 ttt N;5655 sbb N s t;745 ggb N t;746 ggb W t;747 ggb W t;744 ssg W 2 b;737 gsb N t;132 eee W t;131 iii W k:a t w;5623 iii W k:a t w;128 eee W;127 eee W t;126 iii W k:a t w;130 iii W k:a w;125 iii W k:a b t w;480 iii W b t k:a w;481 iii O k:a t w;482 iii O k:a t w;5607 eei E t;123 iii G k:a w;873 iii S k:a w;874 iii S k:a w;122 iii W k:a t w;124 iii W k:a t w;483 iii W k:a t w;872 iie N t;5775 iii W k:a t w;5843 iii W k:a t w;4363 bbb N;4364 bbb N;505 qqq N;507 qbq N;513 YYY N p t;517 YYY N p;515 YYY W t;516 YYY W t;1223 bbb N t;521 dgn N s;522 dgn O b;523 dgn O t k;1205 ggg N t;1216 nbn N 2 t;5541 dgn O t;5558 dgn N s;5586 dgn O b;5767 nbn R t;518 ggg W t;519 ggg W t b
524 ggg W;527 ggg W;528 ggg W;534 ggg W;535 ggg N;5568 ggg W t b;5749 ggg B b t;1199 ndn B t;1200 ebb D t;1201 esb D k;5546 ndn B t;5671 gbb N 2;1386 nne N t;5725 bbb N t;5792 eee W t;520 ccb N;1224 ggg N s t;5824 ggb N t;1221 ebb N;1222 bbb N t;1225 nnv O b t;891 uuu W k f:N;901 uuu W k s f:N t;5699 bbb E k t;1202 epe W k t;1206 rne W k b;1207 rne W k t;1208 nnb W 2 s;1209 bbb N;1210 bbb N;1212 nnn R b t;1213 nnn R;1214 bbb W;1217 nnn R b;1218 nnn R b t;1219 nnn N;1220 nnn N;892 dgb W;893 ppp S;902 dgb S;903 ppp S k;904 ppp S k;905 bbb O t;1384 eee N;1518 bsn N t;1302 ebb N t b;5626 bbb W t;5641 eeb W;1303 nnb N 2 t;1304 ssb R k t;1298 qqg B k t;1307 bbb N t;1308 gsb N;1311 gnb N s;5603 qqq N u;879 XXX W;880 XXX W;1306 ggg N t;1299 dgb S k;1300 dgb S t;1309 eee N;1310 eee N;1301 ubb N 2 t;5588 nnb N t;1313 geg W;1314 ggg W;1312 eeg N;1315 bsb N 2;1316 eee N;1317 ebb O b;490 bbb R t;881 bsb N;5878 bsb N;488 bbb N t;489 bbb N
882 gbb E k;509 ntb N t;512 ntb N t;5768 ttb N;510 gsg N;511 gst W;129 eee N t;484 iii E k:a w t;485 iii E k:a w t;5624 iii E k:a w t;486 iii E k:a w t;487 iii E k:a w;362 ngq W t;361 gqg W;360 gqg N t;1501 ubg O 2;1520 bbg W;1521 bbb W t;370 bsb W;371 nsb W 2;5536 bbb W t;374 ggg B 2 t;2581 bbb W;368 ebb W t;369 ebb W t k:p;372 nbb W t;373 cce W k k:p p;1500 ggg W t;1502 bbb W t;1522 bgg N;5580 ebb W t;5864 nbb W t;365 ggg N k p s;366 ggg N k p s;392 egg W;394 wbg W;396 gsg W;5804 ogg N;375 wgw W;5777 bbb W t;364 ooo R k:k;393 wsw W 2;5772 dgg W k b;363 bbb N t;1891 ggn O k p t;1923 www S 2 k t;5598 bbb N t;1922 www S 2;5745 nbt N;385 bbb B t;1731 ggg W k 2 t p;1732 dgg W k p 2;5773 bbb W t;384 ggg B k;1733 ggg W t 2;1735 ggg W;1736 ggg W t;1737 ggg W t;1924 cnw W t;1925 www D k t;1926 www W k t;1943 pgn R 2 t;1944 ngn W t;1945 uuu W s 2;1902 www B t k:b;1903 www B t f:B;1904 gbb W u p;1905 gbb W t u;1937 dgg N 2 s u;1938 gbn S t b;1939 gbn S t;1898 bbb E k t;1899 dgb O t b;1900 dgg O k s t;1901 gge W 2 s
1940 dgg R k s t;1887 gbg S t;1888 dgg S;1889 dgg W k p;1890 gsg W 2 t;1910 dzg N k p;1897 dgg W t;1884 bbb R s;1885 nnn W t 2;1886 ogo S t;1908 bbb W p;1882 ccc W k;1883 ccc W k s;1906 ggg S;1907 ggg S k;1868 bbb W;1917 cge W k:k s;1918 dgg W t b;1892 dgg S 2 k;1893 bbb S u p t;1305 nnb N 2 t;5719 eew W;1894 ccc D k p t;1895 dbb S s;1896 bsb N t;1955 tsb N t;1956 ttb N;1957 obg W t;1947 wwq O k 2 t;1928 ggg W 2;1929 dgn O t s;1930 dgd O t;1948 wsb O 2 t;1949 ebb O;1931 uwq E k p;1932 uww D k p t;1950 gbg E k t p;5582 gbb W t'''
FR=dict(N=[.24,.09,.035],W=[.72,.72,.70],B=[.03,.03,.032],V=[.05,.24,.16]);TR=dict(r=[.36,.12,.08],k=[.36,.06,.06],o=[.50,.17,.06],p=[.44,.18,.20],y=[.58,.34,.08],c=[.60,.52,.36],v=[.12,.24,.10],n=[.20,.10,.06],b=[.03,.03,.032],a=[.50,.24,.17])
L={};two=set();cp=lambda k:json.loads(json.dumps(MA[k]))
for a in TX.replace('\n',';').split(';'):
    i,m,g,*sw=a.split();i=int(i);q=random.Random(i);k=dict(w=cp(m[0]),s=cp(m[1]),y=cp(m[2]),yh=round(q.uniform(1.35,1.85),2),g=GC[g])
    if m[2] in'yecopkvuwiPYX' and len(k['y'])>2:k['y'][2]=.45
    for s in sw:
        if s=='2':two.add(i)
        elif s=='k':k['gk']=2
        elif s=='t':k['tr']=1
        elif s=='b':k['bo']=1
        elif s=='p':k['p']=1
        elif s=='u':k.update(u=1,p=0,tr=0)
        elif s=='s':k['st']=1
        elif s=='w':k['tw']=2
        elif s[:2]=='f:':k['fr']=FR[s[2]]
        elif s[:2]=='k:':k['t']=TR[s[2]];k['pp']=['c',TR[s[2]],.25]
    L[i]=k
# the shops: house number, where the buyer stands, canopy (1 cloth, 3 sheets on posts), its colour, wall, trades
SH={5535:((-157,-179),3,[.40,.07,.05],'b',['market','men','home','build','market']),5765:((-150,-180),3,[.40,.07,.05],'g',['tailor','men','home','tea']),1499:((-120,-198),1,[.45,.40,.30],'n',['market','phone','barber']),448:((5,-260),3,[.40,.41,.42],'g',['build','tyre','build','home']),2464:((20,-272),3,[.40,.41,.42],'g',['tyre','weld','build']),1483:((-8,-227),0,None,'w',['market','home']),836:((-532,69),3,[.58,.50,.26],'n',['market','home','market']),837:((-543,74),0,None,'n',['market','market']),838:((-553,80),0,None,'n',['home','market'])}
shut=(836,837,838);bare=(836,837,838,1483,5765)      # shutters down; no board over the door
SEEN=[[7,-315],[-138,-310],[-186,-165],[-157,-179],[-120,-198],[-139,-218],[-142,-251],[-120,-264],[-168,-273],[-183,-300],[-101,-156],[-48,-159],[2,-161],[-28,-180],[9,-196],[-94,-208],[-72,-221],[-8,-227],[-32,-241],[5,-260],[-71,-264],[-96,-275],[-71,-294],[42,-280],[40,-86],[44,-129],[-97,-11],[-23,-19],[21,-25],[-70,-27],[-96,-48],[-37,-48],[-8,-57],[-53,-75],[-114,-85],[-18,-95],[-89,-103],[17,-116],[-27,-124],[-84,-130],[-117,-131],[-73,-155],[-169,-15],[-227,-28],[-189,-54],[-207,-92],[-183,-98],[-155,-112],[-234,-112],[-209,-118],[-231,-138],[-208,-149],[-155,13],[-124,4],[-112,32],[-42,23],[-76,12],[-15,7],[30,4],[-50,-4],[259,-326],[182,-347],[207,-358],[240,-363],[157,-306],[108,-314],[156,-337],[174,-163],[108,-164],[151,-178],[82,-182],[47,-185],[135,-206],[170,-206],[64,-219],[97,-230],[133,-236],[50,-245],[109,-253],[181,-262],[101,-288],[180,-293],[79,-300],[52,-304],[229,-172],[261,-174],[216,-200],[273,-200],[197,-221],[257,-226],[234,-239],[227,-280],[208,-304],[241,-12],[224,-38],[254,-45],[225,-70],[202,-85],[221,-106],[261,-117],[199,-117],[207,-145],[139,-17],[175,-26],[76,-29],[48,-40],[124,-43],[83,-61],[110,-76],[135,-92],[84,-93],[100,-116],[123,-128],[177,-133],[72,-144],[55,15],[122,5],[80,-2],[217,31],[272,23],[1086,-644],[992,-626],[1023,-636],[1054,-640],[569,-458],[602,-466],[636,-474],[680,-483],[723,-492],[756,-501],[805,-516],[842,-531],[870,-545],[897,-560],[931,-584],[956,-604],[502,-442],[535,-450],[356,-407],[386,-415],[427,-424],[469,-434],[274,-383],[325,-399],[286,-172],[317,-215],[303,-244],[287,-270],[273,-298],[343,-171],[485,-15],[533,-20],[373,-11],[345,-12],[460,-19],[391,-35],[360,-38],[418,-49],[346,-66],[400,-73],[429,-84],[342,-98],[367,-126],[401,-137],[283,-7],[319,-27],[298,-70],[278,-91],[311,-127],[285,-139],[318,3],[451,32],[368,30],[478,18],[395,14],[432,-5],[505,20],[575,19],[557,-6],[645,31],[-583,135],[-640,127],[-603,109],[-576,93],[-629,91],[-658,82],[-603,75],[-576,62],[-629,60],[-674,56],[-592,40],[-556,120],[-532,69],[-551,45],[-505,282],[-571,281],[-543,267],[-516,252],[-488,237],[-567,237],[-486,160],[-547,146],[-660,287],[-616,273],[-679,251],[-623,244],[-635,215],[-579,208],[-697,204],[-646,187],[-610,182],[-583,167],[-704,166],[-628,160],[-673,150],[-808,281],[-785,260],[-751,221],[-723,192],[-941,426],[-921,402],[-894,371],[-865,340],[-828,304],[-643,313],[-597,298],[-527,428],[-547,404],[-483,398],[-563,377],[-502,373],[-555,351],[-519,331],[-541,312],[-505,445],[-1013,501],[-975,464],[-1085,577],[-1063,556],[-1042,533],[-466,133],[-438,119],[-431,64],[-478,37],[-448,37],[-285,135],[-314,131],[-279,109],[-410,99],[-301,97],[-384,86],[-318,71],[-348,63],[-328,46],[-407,36],[-304,35],[-197,123],[-253,93],[-121,77],[-227,77],[-200,62],[-135,50],[-219,45],[-165,40],[-251,285],[-206,258],[-178,242],[-241,229],[-150,225],[-213,222],[-186,208],[-215,197],[-253,188],[-159,186],[-188,181],[-132,178],[-269,162],[-152,161],[-180,150],[-125,146],[-381,293],[-404,258],[-417,197],[-391,181],[-357,158],[-421,233],[-454,216],[-444,187],[-460,160],[-478,429],[-437,394],[-450,367],[-464,340],[-480,314],[-395,369],[-367,352],[-341,337],[-314,321],[-367,320],[-287,305],[22,135],[-39,135],[-78,122],[-12,120],[-50,108],[13,102],[-93,89],[-27,85],[-68,71],[23,60],[-96,52],[-31,50],[-68,38],[-4,34],[74,123],[104,120],[86,100],[40,85],[114,85],[65,70],[51,42],[101,35],[83,276],[111,260],[50,245],[88,224],[38,204],[115,199],[66,188],[94,173],[121,158],[46,150],[-3,260],[25,249],[-28,243],[-31,206],[1,202],[-105,199],[-69,178],[-19,173],[9,171],[-104,164],[-79,151],[-6,151],[30,351],[6,306],[96,441],[73,431],[115,414],[59,404],[100,387],[55,365],[102,361],[130,346],[76,342],[93,318],[119,303],[52,296],[109,497],[94,469]]
drop=[1318,5566]   # no houses: the legs of the tall water tower, built below
GUESS=[]
for i,h in enumerate(H):
    if not h or i in L or i in SH or i in J['drop'] or i in drop or h[3]<=0 or len(h)>15 or len(h)>14 and isinstance(h[14],dict) or len(h)>9 and h[9]==1 or min(math.hypot(h[0]-x,h[1]-z) for x,z in SEEN)>42:continue
    q=random.Random(i);GUESS.append(i);L[i]=dict(w=cp(q.choice('ggGbd')),s=cp(q.choice('bgsb')),y=cp(q.choice('bbgl')),yh=round(q.uniform(1.4,1.8),2),g=GC[q.choice('NGWBRSD')])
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
pl=J['places'];P=lambda *a:next(q for q in pl if q['at']==list(a));c_=lambda r,g,b,d=.3,k='c':[k,[r,g,b],d];cen=lambda a:(sum(q[0] for q in a['p'])/len(a['p']),sum(q[1] for q in a['p'])/len(a['p']))
P(-270,-45)['col']=dict(w=c_(.33,.33,.32,.5,'p'),y=['b',None,.4],t=[.30,.30,.29])
P(-202,14)['col']=dict(w=c_(.60,.58,.53),y=c_(.68,.68,.66),t=[.56,.55,.52])
q=P(-265,42);q['col']=dict(w=c_(.52,.38,.27),y=c_(.52,.36,.24,.4),t=[.40,.28,.20]);q['wh']=1.8
for a in q['parts']:
    if math.hypot(cen(a)[0]+290,cen(a)[1]-51)<4:a['h']=7.6      # the one block of two storeys
q=P(-158,92);q['col']=dict(w=c_(.70,.70,.68,.2),y=c_(.70,.70,.68,.25),t=[.62,.63,.63]);q['wh']=1.9
P(-143,141)['col']=dict(w=c_(.62,.38,.25),y=['b',None,.4],t=[.34,.52,.62])
P(-190,-240)['col']=dict(w=c_(.34,.29,.23,.5,'p'),y=['b',None,.4],t=[.36,.32,.27])
P(-104,-250)['col']=dict(w=c_(.66,.67,.66,.3),y=c_(.66,.66,.63),t=[.20,.34,.46])
P(-232,150)['col']=dict(w=c_(.62,.53,.38,.5),y=['b',None,.4],t=[.44,.38,.30])
P(-28,-172)['col']=dict(w=c_(.32,.31,.29,.5,'p'),y=c_(.31,.30,.28,.5,'p'),t=[.38,.37,.35])
P(-524,92)['col']=dict(w=c_(.36,.31,.25,.4,'p'),y=c_(.37,.32,.26,.4,'p'),t=[.22,.12,.07])
P(74,-247)['col']=dict(w=c_(.70,.60,.40,.2),y=c_(.70,.61,.42,.3),t=[.58,.32,.30])
P(-342,285)['col']=dict(w=c_(.60,.42,.31,.4),y=['b',None,.4],t=[.44,.34,.27])
P(-398,326)['col']=dict(w=c_(.32,.28,.22,.7,'p'),y=['b',None,.6],t=[.30,.27,.22])
for a in P(-398,326)['parts']:a['h']=3.2
P(-364,378)['col']=dict(w=['b',[.60,.58,.52],.25],y=['b',None,.4],t=[.40,.36,.32])
P(-114,5)['col']=dict(w=c_(.30,.30,.30,.45,'p'),y=['b',None,.4],t=[.62,.62,.60]);P(-94,24)['col']=dict(w=c_(.29,.30,.31,.4,'p'),y=['b',None,.4],t=[.34,.35,.36])
P(-163,-98)['col']=dict(w=c_(.30,.30,.30,.5,'p'),y=['b',None,.4],t=[.10,.24,.44]);P(-259,-140)['col']=dict(w=c_(.33,.31,.28,.5,'p'),y=['b',None,.4],t=[.30,.29,.27])
q=P(590,-400);q['col']=dict(w=c_(.20,.21,.23,.35,'p'),y=['b',None,.35],t=[.34,.35,.36])
J['parks'][0][2]['f']=3;J['parks'][4][2]['f']=2      # cream bars between stone posts; red bars between grey posts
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
B=J['bazaar'];Z=J['zip'];J['drop']=sorted(set(J['drop'])|set(drop));far_parts();S=[];T=[];WL=[];CAN=[];CL=[];r1=lambda p:[round(float(v),1) for v in p]
put=lambda k,x,z,yaw=0,*a:S.append([k,round(float(x),2),round(float(z),2),round(float(yaw),3),*a]);tree=lambda k,x,z,s:T.append([k,round(float(x),1),round(float(z),1),round(float(s),2)])
def wire(p,h=1.3,style=0,k='wire',*a):
    for u,v in zip(p,p[1:]):
        l=math.hypot(v[0]-u[0],v[1]-u[1]);n=max(1,round(l/19));q=[(u[0]+(v[0]-u[0])*t/n,u[1]+(v[1]-u[1])*t/n) for t in range(n+1)]
        for e,f in zip(q,q[1:]):put(k,(e[0]+f[0])/2,(e[1]+f[1])/2,0,r1(e),r1(f),h,style,*a)
def hut(x,z,w,l,h,a,c=[.045,.13,.34]):CAN.append([0,[r1((x+u*math.cos(a)+v*math.sin(a),z-u*math.sin(a)+v*math.cos(a))) for u,v in((-w/2,-l/2),(w/2,-l/2),(w/2,l/2),(-w/2,l/2))],h,h+.25,c,15])
HW=[0,4.3,5.2,5.6,9];hw=lambda e:(e[4] if len(e)>4 and e[4] else HW[e[2]]);LS=[shapely.LineString(R[O[i]:O[i+1],:2]) if e[3]>1 else shapely.Point(R[O[i],:2]) for i,e in enumerate(E)];LN=[a.buffer(hw(e)+.15,cap_style=2) for a,e in zip(LS,E)];TR=shapely.STRtree(LN);on=lambda g:len(TR.query(g,predicate='intersects'))>0
# the medians: the main road has kerbs of yellow and white, grey rails and trees clipped to balls; the dual streets of the east have grass, young trees and iron guards; the one of the south is full of shrubs already
def median(wl,far,rail,fill,lo=8,hi=16,hwid=3.7):
    lane=[(i,LS[i]) for i in wl];pts=[]
    for i,a in lane:
        for s in np.arange(0,a.length,2.):
            p=a.interpolate(s);u=a.interpolate(min(s+1,a.length));v=a.interpolate(max(s-1,0));l=math.hypot(u.x-v.x,u.y-v.y) or 1;n=(-(u.y-v.y)/l,(u.x-v.x)/l)
            for g in(-1,1):
                o=[b.intersection(shapely.LineString([(p.x+n[0]*g*4,p.y+n[1]*g*4),(p.x+n[0]*g*hi,p.y+n[1]*g*hi)])) for j,b in lane if j!=i];o=[b for b in o if b.geom_type=='Point']
                if o:
                    b=min(o,key=p.distance);d=p.distance(b)
                    if lo<d<hi and far(p.x,p.y):pts.append(((p.x+b.x)/2,(p.y+b.y)/2,d))
    pts=list({(round(x),round(y)):(x,y,d) for x,y,d in pts}.values());pts.sort(key=lambda p:p[1]*.88+p[0]*.47);ME=[]
    for q in pts:
        if not ME or math.hypot(q[0]-ME[-1][0],q[1]-ME[-1][1])>3.4:ME.append(q)
    cross=[LN[i] for i,e in enumerate(E) if e[2]<4 and i not in wl];n_=0
    for a,b in zip(ME,ME[1:]):
        dx,dz=b[0]-a[0],b[1]-a[1];l=math.hypot(dx,dz)
        if l>12 or l<1:continue
        g_=shapely.LineString([a[:2],b[:2]])
        if any(g.intersects(g_.buffer(3)) for g in cross) or any(LN[i].intersects(g_) for i in wl):continue
        n=(-dz/l,dx/l);w=min(a[2],b[2])/2-hwid-.3
        if w<.4:continue
        n_+=1;f=lambda q,o:(q[0]+n[0]*o,q[1]+n[1]*o)
        for g in(-1,1):
            put('kb',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,w*g)),r1(f(b,w*g)),1.1)
            if rail and w>.6:put('rail',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,(w-.35)*g)),r1(f(b,(w-.35)*g)),1.)
        fill(a)
    print('median',len(ME),'laid',n_)
main=[i for i,e in enumerate(E) if e[2]==4 and len(e)>5 and e[5]==1 and -520<CEN(i)[0]<190 and -660<CEN(i)[1]<460]
def balls(a):
    u=rng.random()
    if u<.6:tree('olive',a[0],a[1],rng.uniform(.6,.85))
    elif u<.75:tree('cyp' if rng.random()<.3 else 'shrub',a[0],a[1],rng.uniform(.45,.7))
median(main,lambda x,z:-600<z<441,1,balls)
def young(a):
    u=rng.random()
    if u<.34:tree('oak',a[0],a[1],rng.uniform(.3,.45))
    elif u<.6:put('cage',a[0],a[1]);tree('shrub',a[0],a[1],rng.uniform(.25,.4))
median([554,580,581,582,656,657,658,661,662,663],lambda x,z:True,0,young,6,16,3.6)
median([542,544,557,558,742,743,748,752],lambda x,z:True,0,lambda a:None,6,16,3.6)
F=list(polygonize(unary_union([a for a in LS if a.geom_type=='LineString'])));face=lambda x,z:next((f for f in F if f.contains(shapely.Point(x,z))),None)
def ring(f,d):
    g=f.buffer(-d,join_style=2);g=max(g.geoms,key=lambda a:a.area) if g.geom_type!='Polygon' else g;return [r1(p) for p in g.simplify(.5).exterior.coords]
def along(l,step,off,z0,z1,fn):
    for s in np.arange(step/2,l.length,step):
        p=l.interpolate(s);u=l.interpolate(min(s+1,l.length));v=l.interpolate(max(s-1,0));k=math.hypot(u.x-v.x,u.y-v.y) or 1;x,z=p.x-(u.y-v.y)/k*off,p.y+(u.x-v.x)/k*off
        if z0<z<z1:fn(x,z)
# wire on leaning posts of concrete along the road at the south, half dead conifers and olives behind it
def side(i,want,s0=4,s1=4,off=2.4,st=1,h=1.4):
    a=LS[i]
    for s in np.arange(s0,a.length-s1,16):
        p,q=a.interpolate(s),a.interpolate(min(s+16,a.length-s1));l=math.hypot(q.x-p.x,q.y-p.y)
        if l<2:continue
        n=(-(q.y-p.y)/l,(q.x-p.x)/l);g=1 if n[0]*want[0]+n[1]*want[1]>0 else -1;o=hw(E[i])+off;wire([(p.x+n[0]*g*o,p.y+n[1]*g*o),(q.x+n[0]*g*o,q.y+n[1]*g*o)],h,st);yield p,q,(n[0]*g,n[1]*g),o,l
for i in(771,399):
    for p,q,n,o,l in side(i,(.5,.87)):
        for k in range(5):
            t=rng.random();d=o+rng.uniform(1.5,13);x=p.x+(q.x-p.x)*t+n[0]*d;z=p.y+(q.y-p.y)*t+n[1]*d;u=rng.random()
            if u<.12:put('dead',x,z,0,round(rng.uniform(4,6.5),1))
            else:tree('cyp' if u<.4 else 'pine' if u<.6 else 'olive',x,z,rng.uniform(.5,.95))
for p,q,n,o,l in side(399,(-.5,-.87),104):
    for k in range(3):t=rng.random();d=o+rng.uniform(1.5,8);tree(rng.choice(['pine','pine','cyp']),p.x+(q.x-p.x)*t+n[0]*d,p.y+(q.y-p.y)*t+n[1]*d,rng.uniform(.5,.9))
# the road to the east: wire on both sides as far as the first fields
for i in(638,639):
    for w in((0,-1),(0,1)):
        for _ in side(i,w,off=5):pass
a=LS[1584]
for s in np.arange(4,a.length-4,18):
    p,q=a.interpolate(s),a.interpolate(s+min(18,a.length-4-s))
    if p.x>620:continue
    l=math.hypot(q.x-p.x,q.y-p.y);n=(-(q.y-p.y)/l,(q.x-p.x)/l)
    for g in(-1,1):o=hw(E[1584])+5;wire([(p.x+n[0]*g*o,p.y+n[1]*g*o),(q.x+n[0]*g*o,q.y+n[1]*g*o)],1.4,1)
# water towers: the tall one on a pale blue frame behind its fence, the one of the playground, the small cream one at the road
put('wt',-101.6,143.,-.5,9.,8.6,[.36,.52,.62],[.60,.60,.57],2.6);wire([(-113,146),(-105.5,132),(-90,140.5)],1.3,0,'pick')
put('wt',-128.5,-246.5,-.5,4.4,7.,[.38,.37,.34],[.40,.39,.36],2.4);put('wt',-336,357,-.5,3.,4.6,[.62,.52,.38],[.62,.52,.38],2.3,1);put('trafo',-327.5,340.5,1.05)
CL.append([[-343,340],[-331,337],[-326,356],[-333,366],[-343,364]]);tw=[q[1:3] for q in S if q[0]=='wt'];T[:]=[q for q in T if min(math.hypot(q[1]-a,q[2]-b) for a,b in tw)>8 and not shapely.Polygon(CL[-1]).contains(shapely.Point(q[1:3]))]
# the fire engine under its roof
put('lorry',-166,29.5,-.49,[.42,.03,.025])
# green netting round the pink court; blue cloth round the goats' yard, blue sheets over the byres
g=[[-242,178.6],[-211,161.6],[-202,173.2],[-230.6,193.4]];wire(g+g[:1],3.4,0,'mesh')
BLU=[.045,.15,.36]
for at in((374.7,-143.5),(-711.3,257.5),(-739.8,190.2),(-717.5,97.9),(-155.4,-196.9)):
    for a in P(*at)['parts']:
        r=shapely.Polygon(a['p']).minimum_rotated_rectangle.buffer(.35,join_style=2);CAN.append([0,[r1(p) for p in list(r.exterior.coords)[:4]],a['h']+.25,a['h']+.55,BLU,15])
f=shapely.Polygon(P(-711.3,257.5)['parts'][0]['p']).minimum_rotated_rectangle.buffer(5,join_style=2);wire([r1(p) for p in f.exterior.coords],1.3,1,'mesh')
# young trees in guards along the two paved streets beside the park
for i in(807,366,795):
    for o in(-1,1):along(LS[i],12,o*(hw(E[i])+.75),0,200,lambda x,z:rng.random()<.6 and (put('cage',x,z),tree('shrub',x,z,rng.uniform(.25,.4))))
# round clipped trees on the pavements of the south
for i,e in enumerate(E):
    x,z=CEN(i)
    if e[2]==2 and e[3]>1 and -25<x<210 and 150<z<420:
        for o in(-1,1):along(LS[i],11,o*(hw(e)+.8),0,500,lambda x,z:rng.random()<.45 and tree('olive',x,z,rng.uniform(.4,.6)))
# the meadows in the middle stay open
for x,z in((62,52),(-60,-70)):
    f=face(x,z);print('meadow',f and round(f.area))

# nothing of all this stands in a street, in a house or in a wall
bx=[]
for i,h in enumerate(H):
    if h and i not in J['drop']:
        c,s=math.cos(h[2]),math.sin(h[2]);bx.append(shapely.Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((-h[3]/2,-h[4]/2),(h[3]/2,-h[4]/2),(h[3]/2,h[4]/2),(-h[3]/2,h[4]/2))]))
TB=shapely.STRtree(bx);inh=lambda g:len(TB.query(g,predicate='intersects'))>0
S=[q for q in S if q[0] in('kb','flat') or not on(shapely.LineString(q[4:6]) if q[0] in('wire','rail','pick') else shapely.Point(q[1:3])) and not inh(shapely.Point(q[1:3]))];T=[q for q in T if not on(shapely.Point(q[1:3]).buffer(.5)) and not inh(shapely.Point(q[1:3]))]
CAN=[q for q in CAN if not (on(shapely.Polygon(q[1])) or inh(shapely.Polygon(q[1]))) or print('roof in the way',q[1][0])];WL=[q for q in WL if not on(shapely.LineString(q[:2])) or print('wall in the street',q[:2])]
Z['sc']+=S;Z['clear']+=CL;Z['conc']=sorted(set(Z['conc'])|{i for i,e in enumerate(E) if e[2]==2 and e[3]>1 and (-30<LS[i].centroid.x<215 and 60<LS[i].centroid.y<430 or -500<LS[i].centroid.x<-300 and 0<LS[i].centroid.y<200)})
B['tr']+=T;B['wl']+=WL;B['can']+=CAN
G_=Image.open(W+'green.jpg');qt=G_.quantization;d=ImageDraw.Draw(G_)
for c in CL:
    if len(c)>2:d.polygon([((x+1000)/2,(z+1300)/2) for x,z in c],fill=215)
if CL:G_.save(W+'green.jpg',qtables=qt)
C['zip7']=1;wr('map.json',M);wr('houses.json',H);wr('places.json',J)
print('things',len(S),'trees',len(T),'by the pictures',len(L)-len(GUESS)+len(SH),'guessed',len(GUESS),['%d-%d'%((H[i][0]+4096)//10,(H[i][1]+4096)//10) for i in GUESS])
