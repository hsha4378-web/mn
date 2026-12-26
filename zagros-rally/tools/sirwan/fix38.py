# The game may be sold: nothing in it may lean on the footprints of GlobalBuildingAtlas (CC BY-NC) any more, which the first version of the town began with. Since then every house was measured
# on the satellite picture, moved into its row and corrected after street pictures; the houses that still lay close to one of those footprints (NEAR) are measured here once more, from the
# picture alone: the back and both sides of a house go where the edge of its roof is plainest. The front stays on the line of its row, the house stays inside its plot and off its neighbours.
#   fix38.py <map folder> <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300>       after fix37.py. Happens once (map.json city.fix38).
import sys,json,math,numpy as np,shapely
from scipy import ndimage as ni
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');H=rd('houses.json')
NEAR=[6,10,21,34,37,56,58,69,82,87,95,96,99,109,111,112,116,117,119,146,147,160,174,186,193,206,208,214,220,231,232,234,235,244,264,266,268,278,289,290,291,316,317,340,346,360,363,375,397,401,408,426,440,447,458,460,476,477,479,491,502,510,516,535,557,564,565,573,575,589,591,610,680,847,905,924,964,967,976,996,1000,1015,1018,1041,1043,1047,1060,1083,1148,1156,1174,1193,1196,1240,1253,1277,1289,1290,1296,1304,1311,1313,1315,1317,1341,1344,1391,1394,1404,1412,1465,1471,1484,1486,1506,1552,1557,1579,1581,1590,1592,1600,1603,1605,1622,1623,1625,1649,1653,1677,1680,1683,1688,1716,1741,1742,1745,1746,1748,1751,1772,1783,1786,1790,1896,1944,1946,1964,1971,1997,2003,2031,2061,2062,2110,2120,2137,2154,2168,2170,2178,2184,2199,2201,2204,2206,2208,2217,2238,2249,2259,2274,2293,2295,2296,2328,2335,2372,2384,2398,2402,2403,2405,2417,2441,2442,2445,2446,2447,2450,2530,5551,5597,5618,5639]
if C.get('fix38'):sys.exit('fix38 is already in the map')
C['fix38']=1;I=ni.gaussian_filter(np.load(sys.argv[2],mmap_mode='r').astype('f4'),(1,1,0));D=set(J['drop'])
def body(h,w=None,d=None,v=None,u=None):
    w,d,v,u=(h[5],h[6],h[7],h[10]) if w is None else(w,d,v,u);c,s=math.cos(h[2]),math.sin(h[2]);return shapely.Polygon([(h[0]+c*a-s*b,h[1]+s*a+c*b) for a,b in((u-w/2,v-d/2),(u+w/2,v-d/2),(u+w/2,v+d/2),(u-w/2,v+d/2))])
B=[body(h) if h and i not in D else shapely.Point(0,1e7) for i,h in enumerate(H)];T=shapely.STRtree(B)
def at(h,a,b):
    c,s=math.cos(h[2]),math.sin(h[2]);x=h[0]+c*a-s*b;z=h[1]+s*a+c*b;return np.stack([ni.map_coordinates(I[...,k],[(z+1300)/.4,(x+1000)/.4],order=1,mode='nearest') for k in range(3)],-1)
def edge(f,p,lo,hi):
    """where between lo and hi a line across the picture parts two different grounds best; p: where it lies now"""
    o=np.arange(lo,hi+.01,.2)
    if len(o)<2:return p
    e=np.array([np.abs(np.median(f(q-.8)-f(q+.8),0)).sum() for q in o]);return float(o[int((e*np.exp(-((o-p)/3.2)**2)).argmax())])
n=0;mv=[]
for i in NEAR:
    h=H[i]
    if not h or i in D or h[3]<=0 or str(i) in J['shops'] or len(h)>15 and h[15] and h[15].get('x') or len(h)>14 and isinstance(h[14],dict):continue # shops and houses the owner of the game corrected by hand are theirs
    w,d,v,u=h[5],h[6],h[7],h[10];L,R,K,F=u-w/2,u+w/2,v-d/2,v+d/2;pw,pd=h[3]/2,h[4]/2;t=np.linspace(K+1,F-1,16);r=2.6
    l=edge(lambda q:at(h,np.full(16,q),t),L,max(-pw+.1,L-r),L+r);g=edge(lambda q:at(h,np.full(16,q),t),R,R-r,min(pw-.1,R+r));t=np.linspace(l+1,g-1,16);k=edge(lambda q:at(h,t,np.full(16,q)),K,max(-pd+.1,K-r),K+r)
    if g-l<5.5 or F-k<5:continue
    # a side that would cut into a neighbour goes back to where it was
    was=sum(B[i].intersection(B[j]).area for j in T.query(B[i]) if j!=i);ok=None
    for a,b,c in((l,g,k),(l,g,K),(l,R,k),(L,g,k),(L,R,k),(l,R,K),(L,g,K)):
        if not .87<(b-a)*(F-c)/(w*d)<1.3:continue # yards and trees beside a roof can look like its edge
        p=body(h,b-a,F-c,(F+c)/2,(a+b)/2)
        if sum(p.intersection(B[j]).area for j in T.query(p) if j!=i)<=was+.05:ok=(a,b,c,p);break
    if not ok:continue
    a,b,c,p=ok;h[5],h[6],h[7],h[10]=round(b-a,2),round(F-c,2),round((F+c)/2,2),round((a+b)/2,2);B[i]=p;T=shapely.STRtree(B);n+=1;mv.append((abs(a-L)+abs(b-R)+abs(c-K))/3)
print('measured again',n,'of',len(NEAR),'a side moved on average',round(float(np.mean(mv)),2),'m')
for f,o in(('map.json',M),('houses.json',H)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
