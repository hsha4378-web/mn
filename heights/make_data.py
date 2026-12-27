import numpy as np,rasterio,json,gzip,base64,requests,concurrent.futures as cf
from scipy.ndimage import label,uniform_filter,maximum_filter,minimum_filter,binary_dilation
C=np.hstack([rasterio.open(f'dl/cop{e}.tif').read(1) for e in('045','046')])
t,l=36.00013888888889,44.99986111111111
r0,c0=2160,2700;H=C[r0:r0+1260,c0:c0+1800]
top=t-r0/3600;left=l+c0/3600 # outer edge of the first cell
flat=maximum_filter(H,3)-minimum_filter(H,3)<1e-3;L,n=label(flat);s=np.bincount(L.ravel());s[0]=0;w=binary_dilation(s[L]>150,iterations=1)
print('water share',w.mean(),'min max',H.min(),H.max(),top,left)
v=np.round(H*2).astype(np.int32)*2+w;d=np.diff(v,axis=1,prepend=0);d[1:,0]=np.diff(v[:,0])
raw=d.astype('<i2');raw=raw.view('u1').reshape(-1,2).T.tobytes()
hb=base64.b64encode(gzip.compress(raw,9)).decode()
E=json.load(open('dl/osm.json'))['elements']
P=lambda e:[round(q) for g in e['geometry'] for q in((g['lon']-45.75)*1e5,(35.4-g['lat'])*1e5)]
K={'trunk':0,'primary':0,'secondary':1,'tertiary':2}
R=[[] for _ in range(5)]
for e in E:
    if e['type']=='way':
        g=e['tags']
        if 'highway' in g:R[K[g['highway']]].append(P(e))
        elif g.get('waterway'):R[4].append(P(e))
R[3]=json.load(open('dl/streets.json')) # residential streets of both towns, fetched before
fix=lambda s:s.replace('ھ','ه').replace('ه\u200c','ە')
ov={'Halabja':'هەڵەبجە','Hewraman Mountain':'شاخی هەورامان'}
N=[]
for e in E:
    g=e['tags'];p=g.get('place');k=0 if p in('city','town') else 1 if g.get('natural')=='peak' else 2
    if e['type']!='node':continue
    nm=ov.get(g.get('name:en')) or g.get('name:ckb') or (g.get('name') if k<2 or any(c in g.get('name','') for c in 'ەێۆڵڕھ') else None)
    if nm:N.append([k,round((e['lon']-45.75)*1e5),round((35.4-e['lat'])*1e5),fix(nm)])
json.dump(dict(),open('dl/x','w'))
open('site/data.js','w').write('// Heights: Copernicus GLO-30, 1800x1260 cells of 1 arc second (unit: half metres*2 + water bit; row deltas, bytes split, gzip, base64)\n// Lines and names: OpenStreetMap; pairs of 1e-5 degrees east of 45.75 and south of 35.40\nwindow.HEIGHTS="'+hb+'";\nwindow.LINES='+json.dumps(R,separators=(',',':'))+';\nwindow.NAMES='+json.dumps(N,ensure_ascii=False,separators=(',',':'))+';\n')
print(len(hb),[len(x) for x in R],len(N))
