# Told by the owner of the game: the U-turn in the main road at code 373-371 (x -359, z -384) was too narrow to turn in: the opening in the median becomes about 14 m wide.
#   fix22.py <map folder>       after fix21.py. Happens once (map.json city.fix22).
import sys,json,math
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json')
if C.get('fix22'):sys.exit('fix22 is already in the map')
C['fix22']=1;X,Z=-358.6,-383.9;dx,dz=.4866,.8736      # the middle of the opening, the way the road runs
NEW,TH,END=4.5,6.5,21.                                 # each head goes back by NEW; up to TH it keeps its shape, from there to END the pieces get shorter
at=lambda p:((p[0]-X)*dx+(p[1]-Z)*dz,(p[1]-Z)*dx-(p[0]-X)*dz)
def go(p):
    t,q=at(p);a=abs(t)
    if abs(q)>4 or a>=END:return p
    b=a+NEW if a<TH else TH+NEW+(a-TH)*(END-TH-NEW)/(END-TH);k=(b-a)*(1 if t>0 else -1);return[round(p[0]+dx*k,3),round(p[1]+dz*k,3)]
n=0
for s in J['zip']['sc']:
    if s[0] in('kb','rail') and isinstance(s[4],list) and isinstance(s[5],list) and math.hypot(s[1]-X,s[2]-Z)<40:
        a,b=go(s[4]),go(s[5])
        if a!=s[4] or b!=s[5]:s[4],s[5]=a,b;s[1]=round((a[0]+b[0])/2,2);s[2]=round((a[1]+b[1])/2,2);n+=1
e=M['edges'][877];assert e[:3]==[948,955,4];e[4]=7.
B=J['bazaar'];k=len(B['tr'])
B['tr']=[t for t in B['tr'] if not(abs(at(t[1:3])[0])<9.5 and abs(at(t[1:3])[1])<3.5)]      # the olives that stood where one now turns
print('fix22: pieces',n,'trees taken away',k-len(B['tr']))
for f,o in(('map.json',M),('places.json',J)):json.dump(o,open(W+f,'w'),ensure_ascii=False,separators=(',',':'))
