"""8.78.0, from the player: in the row below the garden of the old men the bakery was missing. From the garden on: mobile shop, butcher, goods for the house (electric and building), bakery, lefe.
  python3 tools/sirwan/fix42.py      may be run again"""
import json,os
f=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/assets/www/map/sirwan/places.json');t=open(f).read();P=json.loads(t);h=P['add'][88];u=h[14]['u'];n=P['shops']['-89']
if 'bread' not in [q[1] for q in u]:
    i=[q[1] for q in u].index('elect');assert u[i-1][1]=='lefe' and len(u)==len(n)
    bread=next(list(q) for q in P['add'][86][14]['u'] if q[1]=='bread');w=u[i-1][0];bread[0]=3.3;bread[4]={'o':2.6};u[i-1][4]={'o':2.8};u[i-1][0]=round(w-3.3,2);u.insert(i,bread);n.insert(i,{'n':'نانەواخانە','k':'bread/red'})
    json.dump(P,open(f,'w'),ensure_ascii=False,separators=(',',':') if '": ' not in t[:400] else None)
print([(q[0],q[1],(m or {}).get('n')) for q,m in zip(u,n)])
