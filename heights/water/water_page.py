"""water.geojson -> page/water.js, in the units of data.js (1e-5 degrees east of 45.75 and south of 35.40)"""
import json,sys
F=json.load(open(sys.argv[1]))['features'];P=lambda g:[round(v) for a,b in g for v in((a-45.75)*1e5,(35.4-b)*1e5)]
W=dict(river=[],stream=[],drain=[],path=[],poly=[],pts=[]);M={'river':'river','stream':'stream','ditch':'drain','drain':'drain','drainage_path':'path'}
for f in F:
    p,g=f['properties'],f['geometry'];k=p['kind'];c=g['coordinates']
    if k in M:W[M[k]].append(P(c))
    elif k in('water','wetland'):
        for q in(c if g['type']=='MultiPolygon' else [c] if g['type']=='Polygon' else []):W['poly'].append([P(r) for r in q])
    else:
        a,b=(p['game'][0],p['game'][2]);import math
        lo=45.94+a/(math.cos(math.radians(35.254))*111320);la=35.254-b/110850
        k={'water_works':'waterfall'}.get(k,k)
        if 45.7505<lo<46.2495 and 35.0505<la<35.3995:W['pts'].append([k,round(lo,6),round(la,6),p.get('name','')])
open(sys.argv[2],'w').write('// Water: OpenStreetMap; path = where rain water runs, computed from the heights\nwindow.WATER='+json.dumps(W,ensure_ascii=False,separators=(',',':'))+';\n');print({k:len(v) for k,v in W.items()})
