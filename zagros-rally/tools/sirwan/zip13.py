# The south-east of the town as 240 pictures of 360 degrees show it (town_13 to town_16): grey plaster, bare blocks, sheet metal and rubble byres, a few painted houses, the shops on the long street, the gravel lanes, the main road with its rails and ploughed strips.
#   zip13.py <map folder>       after zip02.py. Everything happens once (map.json city.zip13); restore the map before a second run.
# Only positions, sizes, kinds and colours read off by eye are kept here; the pictures themselves are neither in the repository nor in the app. x east, z south, metres.
import sys,json,math,random,numpy as np,shapely
from shapely.ops import polygonize,unary_union
from PIL import Image,ImageDraw
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges']
wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);O=np.cumsum([0]+[e[3] for e in E]);rng=random.Random(13)
if C.get('zip13'):sys.exit('zip13 is already in the map')
# ── surfaces: pale gravel east of the long street, two roads with a brown base and new kerbs ──
sf=list(C['sf']);KERB=(466,1688);CEN=lambda i:R[O[i]:O[i+1],:2].mean(0)
for i,e in enumerate(E):
    x,z=CEN(i)
    if 120<x<1150 and 15<z<1000 and e[2]<3:
        g=x>395 and z<540 or 1651<=i<=1654
        for k in range(O[i],O[i+1]):sf[k]='9' if i in KERB else ':' if g or sf[k]=='9' else sf[k]
C['sf']=''.join(sf)
# ── houses: walls front, side, yard; gate; the rest are switches ──
MA=dict(g=['p',[.275,.285,.305],.45],G=['p',[.34,.35,.365],.35],d=['p',[.19,.21,.235],.35],b=['b'],l=['b',[.56,.54,.50],.3],s=['s',[.50,.51,.52],.25],w=['c',[.68,.68,.66],.2],e=['c',[.60,.52,.40],.35],c=['c',[.66,.60,.44],.25],y=['c',[.60,.43,.17],.3],o=['c',[.55,.27,.13],.3],p=['c',[.60,.33,.29],.3],r=['y',[.30,.19,.13],.5],n=['p',[.34,.28,.20],.6],t=['t',[.20,.17,.135],.8],k=['c',[.33,.095,.06],.3],v=['c',[.40,.42,.26],.3],u=['c',[.44,.52,.58],.25],q=['t',[.52,.48,.40],.4])
GC=dict(W=[.60,.60,.57],B=[.03,.03,.032],N=[.16,.085,.045],R=[.34,.045,.035],D=[.17,.02,.02],O=[.44,.15,.04],G=[.27,.28,.29],S=[.36,.42,.50],E=[.52,.42,.28],T=[.05,.28,.42],V=[.10,.26,.20])
TX='''1872 gbn N k t;1873 gbb B;1871 bbb O t;1914 ggg W;1913 ggg N k t;1912 ggg B;2582 bbl O;1919 dgg O k t;1920 ggb G;1921 ggb G;5613 gbb G;1874 gbb G;2091 www B k t;5809 wbw B t;2093 ddd G 2;2090 cgb G k:k t;2086 rgb B s t;2107 ggg W;2108 wgw W;5621 wgw B t;2092 dgg B 2 p k;1647 bbb G u;2101 ggb G t;2102 kgb D t;2103 yye W k:k t;2109 www B m;2104 tbt S t;2105 bbb S t;2110 gnn W t b;1649 wbw W t;1650 bbb G t;1651 bbb T t;1652 wsw W
5798 tst T t;2083 gsb S;2084 gbt B t;2087 gbg E t;2088 gbb G;2096 ggg E b t;2097 cgn N p;2098 bbt G;2099 dgl R f:N;2111 ggg E t;2112 gsb T;2113 dbg W t;2221 gsb S;2222 dgw W s;2218 ggg G 2 s;2223 gbb B;2208 ebn R t;5811 gsb G t;2209 gsb G;2085 rcw W p k:c t;2204 cbc D k f:N;5600 bbb O k t
2163 gbg G;2162 dbg W b;2161 bbb G;2160 dbg W k s;1841 www W t;1842 wgn W k;1843 gnn E;1844 gbn G t;1855 ggg G;1856 ggg W s p t;1857 bbl N k t;1858 bbb D t;1859 ggn R p;1836 gbb R t;1835 www W s t;1834 ggg W p s;1833 ggg G;2526 bbb O;2498 ggg D;1837 ddn O k p t;1851 ggb G;1850 bbb N p 2;1849 lbb W t;1848 gbb R;1847 dgd W p k t;1864 gbb D t b;1865 bll W b t;1866 ggg O p t;1867 gbg G;1878 esc W s;1879 gbg W;1880 dbg W k p t;1881 gng D;1862 ggg E k f:N;1861 gbt G;1860 gdb N t
1853 gsn O s;1831 gbg O k;1954 ggg E t;1936 ddd W 2 t;5597 nnn E t;5670 gbb E;1946 bbb G t;1942 gbb G t;2589 bbl T;1863 bll E t;1845 rbn D t;1846 gbb W t;1877 rsb W 2 t;1876 gbb G;1793 yyy N;1792 yyy N t;1811 yby E t;1812 gbb T t;1813 dgg W t;1814 gnn E b t;1794 gsg G;1795 bbb B;1796 gbb G;1804 ggn W b t;1805 yye E k:y;1822 ggg W;1823 ddn W b t;1820 dge D k p t;1821 gbb D;1819 gbb W;1807 dgg D b t;1806 ybw W s k:y;1808 bbb O;1824 lbb G p b;1825 www G k t;1826 ggg B k;2157 gbb R p t;1960 bbn D t;1961 bsb G;1962 lbl G;1838 bbb G;1839 bbl R t;1840 bsl W t;2158 bbn N k t;2159 yyy E k p;2508 bbb G u;5701 cgc O k t;2060 nbn G;2061 ggg G;2062 llg B;5636 bsb G;2052 ggb B 2 s;2178 ggg G;1803 dgg O k p;1799 bgl W;2156 edc B k p s;2153 gsb G;2154 www N s;2055 ddd N s;2054 bbb G;2053 ggg W;5800 ggg G;1797 dgg N k;1798 bbb G;1815 dgg D p t;1816 gbb N t
2515 dbl N 2;2179 dgg N k;2155 gbg G;2181 bbb S t;2182 dbl S t;2516 pcb B t;2517 occ W k:o t;2180 gbb G;2171 gsg G t;1810 ggg G p;1817 ggb W k;2165 www W;2166 ggg W k s;2167 www W;2168 dbb G k p;2169 gnn G;2173 ggg D t;2172 ggn T t;2174 www W t;2175 egg W;2240 nnb G;1800 www W;2495 www W;1801 bsb G;1802 gbb G;1784 ggg E t;1783 ddd B k t;1782 gbb G;5829 ybb G;2050 dbb W m;2044 ttt T;2059 bbb G;2505 ggn R;2030 bbb G;2029 lgl W;2263 gbl R;2262 dbs G;2031 bbb W;2506 dgg E k p t;2265 bbb O;2264 bbb O;2261 gbt G;2026 nnb E k t;2025 nnn G;2042 bbb W t;2035 gbb G t;2036 ggg R k b t;2041 gbb W t;2051 dgg G t;2128 qeq N 2 k;2129 gbb G;2148 ggb G t;2141 bbb G;2142 lbl G;2137 ddb B k s b t;2017 dbb O t;2022 wdt W 2;2023 gbt R;2016 gbb G t;2145 dbb G t;2146 bbb E u;2132 www W;2133 www O;2131 wgw W;2134 www W;2135 www W k f:B;2136 ggg O k t;2037 ggg B k b t;2143 rdd N p;2144 uuu G p s;2024 ggg W t;1778 bsb G;2513 gsb G t;2038 ggg D t;2039 gbb T;1780 ggg N p;1781 ggg D k;2598 gsd G;2123 gdg G t;2127 dgg G t;2033 bbg N;2043 ttt G t;2047 wgw W t;5612 bbb G;1787 lbl W;1786 wgb B k;1785 www B k;1788 gsb R;1789 ddd O k t;1790 www W k;1775 ggg O;1776 dbd W;1777 dbb G t;1779 gbt G
2048 uuw W t;2049 www B k t;2034 ugg W 2 t;2040 ttt T;2058 bnb W t;1791 uuu G t;1989 bbb G u;1990 bbb G u;1997 bub W t;1996 bbb G u;2003 ggg W k t;2002 ggb G t;2004 rrr W 2;2008 gdb D t;2009 gbb W 2 t;2010 ggg W s t;2503 bsb G;2018 bsb G;2014 gbb G;2013 dgn E p k;2011 ggg O s t;2000 bsb G t;2001 ggg W p k;2019 bbb G t;2020 bbb D b;2021 wgg R;2005 gbb E k p;2006 gbb G;2139 btb G;2140 gbb G;2138 ggb G t;5574 gbb G t;2015 pgg W k s t;5619 gbb G k t;1976 ngn R;2501 gbn E k t;2247 ppp W t;5540 ggg E t;1969 ggg D t;1985 dgg W 2;1986 osr O s;1988 obb R t;1995 bsl O;1994 bbl G t;2502 bbb G t;2241 ggg W t;2242 gbg G t;1984 vvv E;1992 ogg G t;2286 pcc W k:o t;2285 egg G;2012 ggg B t;2274 pgp W k:o;2292 bbb W t;1998 dgb N t;2291 gbb G t;2007 gsb G;2266 bsb G;2272 gsd B;2275 gsb G;2267 ggb W k t;2268 bbb W b;2504 ggg G;2527 dgg W s
1971 ggg R t;1972 dgg O t;1973 ggg W t;1974 dgb O t;1970 nnn G;1975 dbb O k t;2500 bbb G;1967 dgg G k p;1966 opp N p;1980 gbb G k;1979 gbb R b s;1978 gbb W b;1968 gbb G t;1965 ggb G t;1963 gbb G 2 u;1983 ngg N 2 t;1982 ggg W t;1981 gbb G;1964 ggg B p t
2082 dgg N k f:N;2081 gbb G t;2216 gsn G t;2217 gbg W t;2207 ggg B p;174 dgg O k;173 bbb G t;172 bbb G t;5693 dgn D t;2215 gbb N t;2214 bbr N;181 gbb W;180 cse W;2118 gbb G;2119 wbw W;2120 gbb W;2114 dbg W t;2185 bbb D k t;2186 gbb G t;1624 dgg R p t;1625 dgg B t;1626 www B;2211 www W p f:W;2212 www W t;2210 ebq N t;2353 ggg W p s;2352 gsb G p;169 dgn W k p t;170 rgn R t;171 gbb D t;176 dgg W p t;175 bbt T;168 gbb R p;167 dsb G 2 s;177 bnb E k t;178 gbb G t;179 gbb G;2121 bbb O t;2122 cbc E s t;186 ngG W k f:N;5682 lsb V;2351 dbb B u;2349 wsw W;2350 gsb G;187 ggg G t
2393 dgw R;1593 tbt G t;1588 bnb G t;1594 tst G;1603 pep W k;2491 wgw W;1604 wgw W;1585 uoc B k:o t;1584 cbc B k t;1586 ggb G t;5614 bbb G t;5855 bbb G;1597 ttb T;5803 dnG W p k t;1606 gsb G s;1605 ggg W t;1607 ggg G k t;1589 cbc N k s;2590 bbb E;1598 ggb E p t;1599 gbb R t;1612 wng W k b p;1613 dbg W p;1614 ggb R;2197 ggG W p t;1596 gbb E k p s;1595 gbb N;2365 bsb G u;2359 bbb R u;1617 ggg D k p b;1616 ggb W p;1602 gsb G;1601 dgg G t;1622 ggb W;1621 ggg W s;1611 gbb G b;1610 ypy W k:p p t;1609 gsb G;1608 gsb G;1618 dgg O k t;1619 dgb O b t;1620 ggg W;2193 ggb G;2194 dgg W p s;2195 drn O k t;2198 bbb N;2199 gsb R t;2201 dgg R 2 k t;2202 gbb G t;2203 gsb G t
2200 vbq G k p;2196 dgw D 2 s;2224 dgg D k p t;2225 dbl B k t;2192 gbg G;2220 dng E k b t;1623 dgb G t;1627 lgl G u;1628 gbb G t;2213 gdw W k t;2205 bgb G;2206 bbb G;1562 ddb B k p t;1563 gbb G;1578 bbt G t;1579 gng G;1557 ggb W;1574 gkg O s;2232 bst G t;2233 bsb G;2234 btl O;2235 ggg R k;2518 bbb G u;2226 bbb S;2227 bbw W k;2229 bsl W;2228 gbb N;2230 gsb G t;2231 dgb G b;1561 lgb G t;1552 ggg E k t;1553 ggb W t;1555 ttt G;2418 dbb G t
1567 cbb W t;1568 wgc O t;1569 ubg B k b t;1570 gsb E t;1571 bsb G t;1572 gsg O k p;1573 dsb G;1580 gng B p;1581 csw R k:k t;1582 gsb G t;1564 gsg B k t;1565 ggb G t;1566 csc D k:k p k t;1583 ngg O b;2396 bll B k p;2408 kgb G;2405 tbt G t;2236 dbb W b;2237 dbb G t;2238 bbg W b t;1575 ttb T;1576 gsg G t;1577 gbb G;1590 cbb S t;1591 kkk D k p k:r;1592 gbt G t;2399 ugw G b k t;2400 gbb W;2398 ybw W t;2407 cbc R k:k t;2406 gbb G t;2392 gbn G b s t;2239 nnn G;1543 dgg W k p t;1544 dgg G p;1554 gsb W s;1560 bbb R 2 u;1559 bbb R;5601 ttt G;1558 bbb G;1556 bbb G t
2355 dsb G 2 s;166 tbb T t;5728 nnt G t;5697 ttt G;165 bbt G;164 ytb T 2 b;5631 ttt T;2583 bbb B b;159 bbb B;5866 gbb G k t;5653 ttt T t;158 bbt R t;5787 bbl T b t;155 ggg G;154 wwb G k:p t;156 gtb R;2416 ppw W k p t;2388 dgg R p t;2390 ggb G s t;2391 gbb G;2412 gsb G u;2524 gsb B s;2411 gsb G t;2344 bbb O b t;2347 ggg W k p s;2348 www W p;2346 ggb T t;2345 ggb W t;2341 gbb N b t;2342 bbb W t;2343 bbb W t;2361 ttt G t;162 ebb G t;161 bsb G;160 ybb G t;5617 nnn G;5666 ttt T t;5865 gbb D t;5630 btb T
2409 gbb E b;2395 gkg D t;2394 gbb D;2340 ttb T;2357 wgw B k p s t;2356 gsb W;2362 bbb G u;2363 gbb G;2366 gbb G t;2596 bdb R s t;2593 lbl G t;2404 btb G;2403 bbb G t;2401 bbl W t;2413 ccc W t;2402 ttt G;2414 bbb R t;2387 ggb T;5790 gbb G;2378 gbg D 2 p t;2377 bbb B;2376 bbb W k;2523 wuu W k f:V;2375 gbb B b t;2372 bbl T k t;2371 bbb W t;2369 bbb G t;2370 gbb W;2368 bbb R t;2373 bbb R t;2374 bbb G u;2317 dub D k b t;2316 gbb D p t;2318 bbb O t;2319 lbl N k p s;2384 gbg R p t;2385 ggb W t;2386 ggb W;2310 dgg D k p t;2311 bbb G t;2309 ggg G t;2298 gsg W t;2326 gll D k t;2325 bbl E;2324 bbb G t;2304 gbg G t;2305 gsb G k t;2420 ggg E t;2428 lbg W;2379 lbb T t;2380 bbb W t;2381 dgg D k b s t;2382 ggb O b;2383 ggl B p t;2314 bbb E 2 u;2315 gbb R b t;2313 bbb R 2 u;2323 bbl W t;2322 bbb G t;2303 bbb R t;1546 bbb G;1551 bbb G t;2367 gbb R t;2417 ttt G;5596 ttt T;5849 ttt G;5656 ttt G t;5833 tbt G;5844 dgb E t;5629 ttt T;5547 qqb N 2 u;5880 qqq G u'''
FR=dict(N=[.24,.09,.035],W=[.72,.72,.70],B=[.03,.03,.032],V=[.05,.24,.16]);TR=dict(r=[.36,.12,.08],k=[.36,.06,.06],o=[.50,.17,.06],p=[.44,.18,.20],y=[.58,.34,.08],c=[.60,.52,.36])
L={};two=set();cp=lambda k:json.loads(json.dumps(MA[k]))
for a in TX.replace('\n',';').split(';'):
    i,m,g,*sw=a.split();i=int(i);q=random.Random(i);k=dict(w=cp(m[0]),s=cp(m[1]),y=cp(m[2]),yh=round(q.uniform(1.35,1.85),2),g=GC[g])
    if m[2] in'yecopkvuw' :k['y'][2]=.45
    n=0
    for s in sw:
        if s=='2':two.add(i)
        elif s=='k':k['gk']=2
        elif s=='t':k['tr']=1
        elif s=='b':k['bo']=1
        elif s=='p':k['p']=1
        elif s=='u':k.update(u=1,p=0,tr=0)
        elif s=='s':k['st']=1
        elif s=='m':k.update(fr=FR['B'],t=MA['w'][1])
        elif s[:2]=='f:':k['fr']=FR[s[2]]
        elif s[:2]=='k:':k['t']=TR[s[2]];k['pp']=['c',TR[s[2]],.25]
    L[i]=k
# the shops: house number, where the buyer stands, canopy (1 cloth, 3 sheets on posts), its colour, wall, trades
SH={1911:((186,104),3,[.50,.40,.22],'g',['men','men','men']),1852:((236,193),3,[.55,.33,.05],'b',['build','market','build']),2499:((206,138),3,[.42,.07,.04],'p',['home','men','home']),2514:((288,296),3,[.55,.48,.22],'g',['market','home','barber']),2177:((302,327),3,[.45,.44,.40],'c',['build','market','home','tyre']),2155:((322,366),3,[.30,.10,.09],'g',['tea','market','phone']),2046:((357,414),3,[.52,.52,.50],'g',['tailor','tailor','home']),2063:((341,396),3,[.16,.34,.30],'e',['tailor','tailor','men']),2597:((366,441),3,[.24,.30,.26],'g',['men','tailor','estate','tailor','home']),2507:((380,461),3,[.12,.30,.32],'g',['home','pen','toy']),2497:((263,247),1,[.45,.36,.12],'g',['estate','pharm']),2164:((276,268),1,[.40,.41,.42],'g',['market','weld']),2045:((331,420),3,[.52,.40,.08],'w',['tea','kebab','tea']),1991:((290,742),0,None,'n',['weld','weld','weld']),2252:((400,722),0,None,'n',['market','weld','weld'])}
shut=(1991,2252)
SEEN=[[160,132],[181,98],[141,93],[171,64],[142,64],[202,137],[316,129],[258,128],[316,100],[284,97],[281,64],[200,49],[331,43],[248,32],[376,115],[353,82],[380,66],[386,258],[371,230],[383,205],[346,184],[369,164],[239,280],[205,253],[263,248],[233,236],[194,208],[232,192],[183,168],[217,165],[331,160],[156,267],[139,239],[167,223],[154,182],[137,432],[164,417],[134,386],[162,371],[158,325],[181,312],[327,422],[236,414],[272,405],[192,401],[301,389],[221,386],[248,371],[326,370],[285,351],[200,349],[226,336],[307,332],[255,320],[212,295],[288,294],[364,432],[348,405],[197,446],[298,438],[343,556],[391,532],[359,501],[379,461],[351,459],[211,586],[297,583],[256,557],[314,556],[284,542],[202,540],[312,526],[238,520],[276,498],[198,493],[225,478],[323,473],[262,458],[150,565],[135,538],[171,510],[137,508],[161,466],[165,592],[313,720],[278,710],[243,706],[227,677],[303,675],[254,664],[330,660],[195,647],[285,638],[315,622],[231,619],[191,609],[259,603],[391,724],[349,698],[386,678],[359,645],[349,618],[370,591],[334,591],[359,862],[365,789],[393,773],[353,745],[312,874],[292,833],[293,806],[322,793],[278,777],[316,764],[250,752],[297,747],[372,995],[357,964],[352,923],[334,887],[432,128],[453,112],[403,101],[481,99],[448,76],[422,74],[416,46],[510,135],[555,112],[582,97],[515,78],[552,58],[494,53],[526,49],[580,43],[537,26],[588,283],[534,267],[509,266],[571,247],[510,232],[483,221],[598,215],[555,207],[582,192],[506,186],[542,166],[570,152],[409,283],[437,271],[473,252],[415,235],[442,220],[468,194],[410,190],[446,170],[483,150],[397,148],[483,435],[483,389],[442,361],[471,347],[426,332],[462,306],[576,434],[525,415],[586,410],[552,400],[575,381],[519,371],[558,355],[498,333],[543,328],[601,328],[561,299],[525,292],[489,292],[569,487],[503,473],[548,449],[605,132],[633,120],[608,81],[624,58],[608,35],[658,121],[702,110],[638,85],[683,74],[667,47],[965,145],[1007,141],[1050,140],[1082,140],[852,159],[820,159],[884,158],[924,149],[690,278],[715,258],[661,243],[735,235],[689,231],[748,207],[652,203],[679,189],[769,173],[697,168],[645,156],[720,146],[676,145],[615,269],[612,242],[624,217],[618,172],[601,435],[622,409],[615,365],[628,313],[669,433],[757,432],[695,418],[649,395],[674,378],[662,342],[655,298],[837,422],[785,418],[815,403],[868,488],[835,485],[812,452],[850,450],[640,496],[667,482],[775,470],[694,467],[641,447],[731,446],[615,462]]
drop=[1774]   # the guard's hut, built below
GUESS=[]
for i,h in enumerate(H):
    if not h or i in L or i in SH or i in J['drop'] or h[3]<=0 or len(h)>15 or len(h)>14 and isinstance(h[14],dict) or len(h)>9 and h[9]==1 or min(math.hypot(h[0]-x,h[1]-z) for x,z in SEEN)>42:continue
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
    b=dict(u=[[1,a,0 if i in shut else 1,-2] for n,a in enumerate(tr)],k=k,w=dict(g=[.42,.42,.41],b=[.46,.45,.43]).get(w) or MA[w][1],h=6.8 if i in shut else 4.3)
    if c:b['c']=c;b['d']=1.9
    H[i]=[h[0],h[1],round(math.atan2(math.sin(t),math.cos(t)),3),round(pw,2),round(pd,2),ww,round(d,2),round(pd/2-1.5-d/2,2),1,1,0,0,.6,None,b]
# ── public places ──
pl=J['places'];P=lambda *a:next(q for q in pl if q['at']==list(a))
CR=['c',[.66,.54,.33],.3];WH=['c',[.70,.70,.67],.2];q=P(345,345);q['col']=dict(w=CR,y=CR,t=[.62,.50,.30],o=1);q['wh']=1.5
q=P(302,228);q['col']=dict(w=['c',[.62,.60,.54],.3],y=['c',[.70,.71,.70],.3],t=[.60,.58,.52])
q=P(255,172);q['col']=dict(w=WH,y=['b',[.50,.51,.52],.2],t=[.60,.56,.46])
q=P(200,-5);q['col']=dict(w=['c',[.64,.52,.36],.3],y=['c',[.62,.52,.38],.35],t=[.60,.52,.38],k=[.36,.05,.06])
q=P(360,382)
for a in q['parts']:a['s']='u';a['h']=3.6
J['parks'][2][2]['f']=1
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
# the median of the main road: kerb painted yellow and white; rails and clipped trees but for the open middle part
wl=[204,205,206,207,208,406,411,521];lane=[(i,LS[i]) for i in wl];pts=[]
for i,a in lane:
    for s in np.arange(0,a.length,2.):
        p=a.interpolate(s);u=a.interpolate(min(s+1,a.length));v=a.interpolate(max(s-1,0));l=math.hypot(u.x-v.x,u.y-v.y) or 1;n=(-(u.y-v.y)/l,(u.x-v.x)/l)
        for g in(-1,1):
            ray=shapely.LineString([(p.x+n[0]*g*4,p.y+n[1]*g*4),(p.x+n[0]*g*16,p.y+n[1]*g*16)]);o=[b.intersection(ray) for j,b in lane if j!=i];o=[b for b in o if b.geom_type=='Point']
            if o:
                b=min(o,key=p.distance);d=p.distance(b);pts.append(((p.x+b.x)/2,(p.y+b.y)/2,d))
pts=sorted({(round(x),round(y)):(x,y,d) for x,y,d in pts if 440<y<1050 and 8<d<16}.values(),key=lambda p:p[1]);ME=[]
for x,z,d in pts:
    if not ME or z-ME[-1][1]>3.4:ME.append((x,z,d))
print('median',len(ME),[r1(p) for p in ME[::25]])
cross=[LN[i] for i,e in enumerate(E) if e[2]<4 and i not in wl]
for a,b in zip(ME,ME[1:]):
    dx,dz=b[0]-a[0],b[1]-a[1];l=math.hypot(dx,dz)
    if l>12 or l<1:continue
    seg=shapely.LineString([a[:2],b[:2]])
    if any(g.intersects(seg.buffer(3)) for g in cross):continue
    n=(-dz/l,dx/l);w=min(a[2],b[2])/2-3.7-.3
    if w<.4:continue
    rail=not 655<a[1]<835
    for g in(-1,1):
        f=lambda q,o:(q[0]+n[0]*g*o,q[1]+n[1]*g*o)
        put('kb',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,w)),r1(f(b,w)),1.1)
        if rail:put('rail',(a[0]+b[0])/2,(a[1]+b[1])/2,0,r1(f(a,w-.35)),r1(f(b,w-.35)),1.)
    if rail and rng.random()<.6:tree('olive',a[0],a[1],rng.uniform(.6,.85))
    elif rail and rng.random()<.35:tree('cyp' if rng.random()<.3 else 'shrub',a[0],a[1],rng.uniform(.45,.7))
F=list(polygonize(unary_union([a for a in LS if a.geom_type=='LineString'])));face=lambda x,z:next((f for f in F if f.contains(shapely.Point(x,z))),None)
def ring(f,d):
    g=f.buffer(-d,join_style=2);g=max(g.geoms,key=lambda a:a.area) if g.geom_type!='Polygon' else g;return [r1(p) for p in g.simplify(.5).exterior.coords]
def along(l,step,off,z0,z1,fn):
    for s in np.arange(step/2,l.length,step):
        p=l.interpolate(s);u=l.interpolate(min(s+1,l.length));v=l.interpolate(max(s-1,0));k=math.hypot(u.x-v.x,u.y-v.y) or 1;x,z=p.x-(u.y-v.y)/k*off,p.y+(u.x-v.x)/k*off
        if z0<z<z1:fn(x,z)
# the fenced green between the main road and the street beside it, young trees in guards before it; farther south ploughed earth with a row of trees
f=face(180,565);print('green',f and round(f.area))
if f is not None:
    g=ring(f,8);CL.append(g[:-1]);wire(g,1.3)
    for i in(518,519,520,522):
        for o in(-5.4,5.4):along(LS[i],7,o,430,630,lambda x,z:f.contains(shapely.Point(x,z)) and (put('cage',x,z),tree('shrub',x,z,rng.uniform(.3,.5))))
    gp=shapely.Polygon(g)
    for k in range(260):
        x=rng.uniform(60,210);z=rng.uniform(385,630)
        if gp.buffer(-1).contains(shapely.Point(x,z)):tree('shrub' if rng.random()<.8 else 'olive',x,z,rng.uniform(.3,.6))
f=face(248,690);print('ploughed',f and round(f.area))
if f is not None:
    g=ring(f,6.2);CL.append(g[:-1]);c=shapely.Polygon(g).centroid;S.append(['flat',round(c.x,1),round(c.y,1),0.,g[:-1],'soil',[.115,.078,.054],.05])
    along(LS[411],6.5,7.4,640,825,lambda x,z:f.contains(shapely.Point(x,z)) and rng.random()<.75 and tree('oak',x,z,rng.uniform(.5,.7)));along(LS[411],6.5,-7.4,640,825,lambda x,z:f.contains(shapely.Point(x,z)) and rng.random()<.75 and tree('oak',x,z,rng.uniform(.5,.7)))
# old trees along the west side of the main road
for i in(208,406):
    for o in(-7.5,7.5):along(LS[i],8,o,440,1040,lambda x,z:min(math.hypot(x-m[0],z-m[1]) for m in ME)>9 and rng.random()<.8 and tree(rng.choice(['oak','oak','oak','pine','cyp']),x,z,rng.uniform(.6,.95)))
# the guard's pink hut and two shelters for those who wait for a car
put('cabin',145,484,-.47,3.6,3.6,2.5,[.50,.24,.20],[.56,.26,.23]);hut(143,494,5,1.8,2.4,-.47+1.57,[.22,.25,.28]);hut(158.5,599.5,5.4,1.8,2.4,-.47+1.57,[.40,.46,.50])
# new kerbs of the two brown roads
for i in KERB:
    a=LS[i]
    for o in(-1,1):
        q=a.parallel_offset(hw(E[i])+.25,'left' if o<0 else 'right');n=max(1,round(q.length/18));c=[q.interpolate(k/n,normalized=True) for k in range(n+1)]
        for u,v in zip(c,c[1:]):
            m=shapely.LineString([u,v])
            if not any(LN[j].intersects(m) for j in range(len(E)) if j!=i and abs(CEN(j)[0]-u.x)<150 and abs(CEN(j)[1]-u.y)<150):put('kb',(u.x+v.x)/2,(u.y+v.y)/2,0,r1((u.x,u.y)),r1((v.x,v.y)),1.1)
# the lane to the east: a long wall of blocks on its south, wire, orchard trees and poplars on its north
a=LS[1654];sg=1
for s in np.arange(14,a.length-1,16):
    e=min(s+16,a.length);p,q=a.interpolate(s),a.interpolate(e);l=math.hypot(q.x-p.x,q.y-p.y);n=(-(q.y-p.y)/l,(q.x-p.x)/l);g=1 if n[1]>0 else -1;o=hw(E[1654])+1.3
    if not 112<s<128:WL.append([r1((p.x+n[0]*g*o,p.y+n[1]*g*o)),r1((q.x+n[0]*g*o,q.y+n[1]*g*o)),1.7,'block',None])
    wire([(p.x-n[0]*g*o,p.y-n[1]*g*o),(q.x-n[0]*g*o,q.y-n[1]*g*o)],1.5,1)
    for k in range(3):
        t=(k+rng.random())/3;x=p.x+(q.x-p.x)*t-n[0]*g*(o+1.6);z=p.y+(q.y-p.y)*t-n[1]*g*(o+1.6);tree(rng.choice(['oak','fruit','fruit','poplar']),x,z,rng.uniform(.5,.9))
a=LS[1652]
for s in np.arange(6,a.length-8,16):
    p,q=a.interpolate(s),a.interpolate(min(s+16,a.length-4));l=math.hypot(q.x-p.x,q.y-p.y);n=(-(q.y-p.y)/l,(q.x-p.x)/l);g=1 if n[1]>0 else -1;o=hw(E[1652])+1.4;wire([(p.x+n[0]*g*o,p.y+n[1]*g*o),(q.x+n[0]*g*o,q.y+n[1]*g*o)],1.5,1)
    if rng.random()<.7:tree(rng.choice(['olive','poplar','oak']),p.x+n[0]*g*(o+1.5),p.y+n[1]*g*(o+1.5),rng.uniform(.45,.75))
# blue sheets over haystacks, carts and byres; tents of the street sellers
BLU=[.045,.15,.36]
for x,z,w,l,h_ in((722,262,8,5,3.),(566,372,5.5,3,1.9),(702,99,6,4,2.),(664,62,8,5,2.3),(298,281,6,4,2.4),(306,300,4,3,2.2)):hut(x,z,w,l,h_,.48,BLU)
# the street's open meadow stays open
for p in([[395,268],[372,226],[352,236],[330,190],[312,200],[345,262],[384,335],[420,392],[448,440],[492,520],[508,512],[455,405],[430,358],[410,320]],):CL.append(p)

# nothing of all this stands in a street, in a house or in a wall
bx=[]
for i,h in enumerate(H):
    if h and i not in J['drop'] and 40<h[0]<1160 and 0<h[1]<1100:
        c,s=math.cos(h[2]),math.sin(h[2]);bx.append(shapely.Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((-h[3]/2,-h[4]/2),(h[3]/2,-h[4]/2),(h[3]/2,h[4]/2),(-h[3]/2,h[4]/2))]))
TB=shapely.STRtree(bx);inh=lambda g:len(TB.query(g,predicate='intersects'))>0
S=[q for q in S if q[0] in('kb','flat') or not on(shapely.LineString(q[4:6]) if q[0] in('wire','rail','pick') else shapely.Point(q[1:3])) and not inh(shapely.Point(q[1:3]))];T=[q for q in T if not on(shapely.Point(q[1:3]).buffer(.5)) and not inh(shapely.Point(q[1:3]))]
CAN=[q for q in CAN if not (on(shapely.Polygon(q[1])) or inh(shapely.Polygon(q[1]))) or print('roof in the way',q[1][0])];WL=[q for q in WL if not on(shapely.LineString(q[:2])) or print('wall in the street',q[:2])]
Z['sc']+=S;Z['clear']+=CL;Z['conc']=sorted(set(Z['conc'])|{i for i,e in enumerate(E) if e[2]==2 and e[3]>1 and 120<LS[i].centroid.x<395 and 30<LS[i].centroid.y<760})
B['tr']+=T;B['wl']+=WL;B['can']+=CAN
G_=Image.open(W+'green.jpg');qt=G_.quantization;d=ImageDraw.Draw(G_)
for c in CL:
    if len(c)>2:d.polygon([((x+1000)/2,(z+1300)/2) for x,z in c],fill=215)
G_.save(W+'green.jpg',qtables=qt);C['zip13']=1;wr('map.json',M);wr('houses.json',H);wr('places.json',J)
print('things',len(S),'trees',len(T),'clear',len(CL),'by the pictures',len(L)-len(GUESS)+len(SH),'guessed',len(GUESS),['%d-%d'%((H[i][0]+4096)//10,(H[i][1]+4096)//10) for i in GUESS])
