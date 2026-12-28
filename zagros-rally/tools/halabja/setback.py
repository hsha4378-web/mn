#!/usr/bin/env python3
"""Puts shops of Halabja in one row away from the road, all of one size, and takes houses beside them away, as the owner of the game described the place.
Can be run again and again. After tools/straight.py, which would bring them to the pavement."""
import json,math,os
P=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/assets/www/map/halabja/houses.json')
# road: two points on the middle of the carriageway in front, its half width; gap: from the asphalt to the shops; shops from north to south; mid: where the row has its middle
ROWS=[dict(road=[(2958.3,6926.4),(2969.2,6953.0)],hw=4.5,gap=12.5,w=6.5,shops=[19929,19666,19667,1696],mid=(2972.0,6936.0),out=[18953,18954])]
H=json.load(open(P))
for r in ROWS:
    (ax,az),(bx,bz)=r['road'];l=math.hypot(bx-ax,bz-az);ux,uz=(bx-ax)/l,(bz-az)/l;turn=math.atan2(uz,ux) # the front looks along (-sin,cos)
    fx,fz=-math.sin(turn),math.cos(turn);t=(r['mid'][0]-ax)*ux+(r['mid'][1]-az)*uz
    for k,i in enumerate(r['shops']):
        h=H[i];d=h[6];o=r['hw']+r['gap']+d/2;s=t+(k-(len(r['shops'])-1)/2)*(r['w']+.1)
        h[0]=round(ax+ux*s-fx*o,2);h[1]=round(az+uz*s-fz*o,2);h[2]=round(turn,3);h[3]=round(r['w']+.1,2);h[5]=r['w'];h[14]['u']=[[r['w'],*h[14]['u'][0][1:]]];h[14].update(h=4.4,pp=.75) # one height as well
    for i in r['out']:H[i]=None
json.dump(H,open(P,'w'),ensure_ascii=False,separators=(',',':'))
