#!/usr/bin/env python3
"""A number for every house with a plot: map/sirwan/numbers.json {"h": [...houses.json], "a": [...places.json 'add']}, 0 = none.
Street by street, up one side and down the other, beginning with the owner's house (1). Numbers that were given
once stay for ever (people remember them and names are kept by them): only houses without one get the next free ones."""
import json,math,os,struct,sys
W=sys.argv[1].rstrip('/')+'/';f=W+'numbers.json'
H=json.load(open(W+'houses.json'));J=json.load(open(W+'places.json'));A=J['add'];M=json.load(open(W+'map.json'));drop=set(J['drop'])
R=struct.unpack('<%df'%(os.path.getsize(W+'roads.bin')//4),open(W+'roads.bin','rb').read())
old=json.load(open(f)) if os.path.exists(f) else {'h':[],'a':[]}
out={'h':(old['h']+[0]*len(H))[:len(H)],'a':(old['a']+[0]*len(A))[:len(A)]}
top=max(out['h']+out['a']+[0])
ok=lambda h:bool(h) and h[3]>0 and h[9]!=1
L=[('h',i,h) for i,h in enumerate(H) if i not in drop and ok(h)]+[('a',i,h) for i,h in enumerate(A) if ok(h)]
new=[q for q in L if not out[q[0]][q[1]]]
# the streets: edges that go on straight through a crossing belong together
E=[];o=0;at={}
for a,b,k,n,*_ in M['edges']:
    E.append([(R[(o+i)*4],R[(o+i)*4+1]) for i in range(n)]);at.setdefault(a,[]).append((len(E)-1,0));at.setdefault(b,[]).append((len(E)-1,1));o+=n
def away(e,s):
    p=E[e] if s==0 else E[e][::-1];q=p[min(2,len(p)-1)];l=math.hypot(q[0]-p[0][0],q[1]-p[0][1]) or 1;return((q[0]-p[0][0])/l,(q[1]-p[0][1])/l)
nxt={}
for L_ in at.values():
    P=sorted((sum(x*y for x,y in zip(away(*a),away(*b))),a,b) for i,a in enumerate(L_) for b in L_[i+1:])
    for c,a,b in P:
        if c<-.86 and a not in nxt and b not in nxt and a[0]!=b[0]:nxt[a]=b;nxt[b]=a
S=[];seen=set()
for e in range(len(E)):
    if e in seen:continue
    c=(e,0);vis={e}
    while c in nxt and nxt[c][0] not in vis:q=nxt[c];vis.add(q[0]);c=(q[0],1-q[1])
    line=[];cur=c;done=set()
    while True:
        e_,s=cur;done.add(e_);line+=E[e_] if s==0 else E[e_][::-1];q=nxt.get((e_,1-s))
        if not q or q[0] in done:break
        cur=q
    seen|=done;S.append(line)
G={}
for si,l in enumerate(S):
    d=0
    for i in range(len(l)-1):
        (x,z),(u,v)=l[i],l[i+1];s=math.hypot(u-x,v-z)
        if s>.01:
            for gx in range(int(min(x,u)//40)-1,int(max(x,u)//40)+2):
                for gz in range(int(min(z,v)//40)-1,int(max(z,v)//40)+2):G.setdefault((gx,gz),[]).append((si,d,x,z,u,v,s))
        d+=s
row={}
for q in new:
    h=q[2];c,s=math.cos(h[2]),-math.sin(h[2]);D=h[4]/2+1.5;x,z=h[0]+s*D,h[1]+c*D;b=(1e9,)
    for si,d,a,e,u,v,l in G.get((int(x//40),int(z//40)),[]):
        t=max(0,min(1,((x-a)*(u-a)+(z-e)*(v-e))/l/l));r=math.hypot(a+(u-a)*t-x,e+(v-e)*t-z)
        # the street the gate looks at
        if r>3:r*=1.6-.6*max(0,((a+(u-a)*t-x)*s+(e+(v-e)*t-z)*c)/r)
        if r<b[0]:b=(r,si,d+l*t,(u-a)*(z-e)-(v-e)*(x-a)>0)
    if b[0]>80:b=(0,'far%d_%d'%(x//150,z//150),x,False)
    row.setdefault(b[1],[]).append((b[2],b[3],x,z,q))
me=[-201.05,-714.92]
if not top and new:
    q=min(new,key=lambda q:max(0,abs((me[0]-q[2][0])*math.cos(q[2][2])+(me[1]-q[2][1])*math.sin(q[2][2]))-q[2][3]/2)*9+math.hypot(q[2][0]-me[0],q[2][1]-me[1]))
    pos=(q[2][0],q[2][1]);first=q
else:pos=(-38.8,-57.3);first=None
def order(l,rev,side):
    a=sorted([r for r in l if r[1]==side],key=lambda r:r[0],reverse=rev);b=sorted([r for r in l if r[1]!=side],key=lambda r:r[0],reverse=not rev);return a+b
n=top
while row:
    b=None
    for k,l in row.items():
        for rv in(False,True):
            for sd in(False,True):
                m=order(l,rv,sd) if first and any(r[4] is first for r in l) else None
                if first and m is None:continue
                if m:c=[r[4] is first for r in m].index(True)
                else:
                    e=[r for r in l if r[1]==sd]
                    if not e:continue
                    e=(max if rv else min)(e,key=lambda r:r[0]);c=math.hypot(e[2]-pos[0],e[3]-pos[1])
                if b is None or c<b[0]:b=(c,k,rv,sd)
    m=order(row.pop(b[1]),b[2],b[3])
    if first:i=[r[4] is first for r in m].index(True);m=m[i:]+m[:i];first=None
    for r in m:n+=1;out[r[4][0]][r[4][1]]=n
    pos=(m[-1][2],m[-1][3])
json.dump(out,open(f,'w'),separators=(',',':'))
print('numbers: %d new, highest %d'%(n-top,n))
