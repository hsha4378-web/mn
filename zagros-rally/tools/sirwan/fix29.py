# fix29.py : the fronts of the houses as the street pictures show them (fronts.txt, read by eye, one house to a line): form and colour of the edge of the roof, the gate, a door beside it, canopies, lines,
# rails, trees. Houses that no picture shows get the front of a house seen near by, so that every quarter has the forms that belong to it.
import json,math,random,os
import numpy as np
A=os.path.dirname(os.path.abspath(__file__))+'/';W=A+'../../app/src/main/assets/www/map/sirwan/'
H=json.load(open(W+'houses.json'));D=set(json.load(open(W+'places.json'))['drop']);rnd=random.Random(29)
# material, colour, dirt
C=dict(g=[.285,.293,.305],d=[.24,.25,.27],l=[.50,.52,.54],w=[.72,.71,.68],c=[.66,.58,.40],y=[.60,.43,.17],o=[.62,.40,.10],p=[.60,.33,.30],s=[.60,.44,.28],n=[.27,.11,.07],r=[.42,.12,.10],b=[.30,.42,.56],t=[.45,.62,.56],e=[.36,.45,.27],k=[.045,.045,.05],u=[.42,.36,.27])
GC=dict(C,g=[.38,.40,.41],w=[.66,.66,.63],r=[.36,.05,.035],n=[.24,.06,.04],b=[.34,.44,.56],o=[.44,.17,.05],y=[.56,.42,.18],e=[.20,.34,.22],t=[.40,.60,.50],l=[.46,.44,.60])
def mat(q):
    m,c=q[0],q[1]
    if m=='b':return['b',None if c in'gu'else C[c],.45]
    if m=='S':return['s',[.56,.57,.58],.3]
    if m=='s':return['t',{'n':[.135,.062,.045],'g':[.25,.255,.26],'r':[.16,.05,.04]}.get(c,C[c]),.3]
    if m=='y':return['y',None if c in'yu'else [.17,.045,.03]if c in'rn'else C[c],.3]
    return[m,C[c],.45 if m=='p'else .25]
def col(q):return C[q[1]]
def read():
    R={}
    for l in open(A+'fronts.txt'):
        if l[0]=='#'or not l.strip():continue
        q=l.split()
        if q[1]!='x':R[int(q[0])]=(q[1:]+['-'])[:5]
    return R
def dist(a,b):return max(abs(u-v)for u,v in zip(a,b))
R=read();KEEP=('x','wc','ws','gd','bk');look=lambda h:h[15] if len(h)>15 and h[15] else {}
def put(i,k):
    h=H[i]
    while len(h)<15:h.append(0)
    if len(h)<16:h.append({})
    h[15]={**look(h),**k}
two=[];n=[0,0,0]
def front(q,k,strict):
    """what a reading says of forms"""
    w,e,y,g,x=q;o={'e':int(e[0])}
    if len(e)>1 and e[1]!=w[1]:o['pp']=['c'if e[1]in'wcyoprbtes'else'p',C[e[1]],.3]
    if g!='-':o['gi']=int(g[0]);o['g']=GC[g[1]]
    o['q']=''.join(c for c in x if c in'ahDQRPzsvt')
    return o
for i,q in R.items():
    h=H[i]
    if i in D or any(a in look(h) for a in KEEP):continue
    k=look(h);o=front(q,k,1);w=mat(q[0]);old=k.get('w')
    # the older reading of the colours stays where it says the same
    if not old or q[0]in('yr','sn') or old[0]!=w[0] and not(old[0]in'pcr'and w[0]in'pc') or (w[1] and len(old)>1 and old[1] and dist(old[1],w[1])>.2):
        o['w']=w;n[0]+=1
        if not k.get('s'):o['s']=['b']
    if q[2]!='-':
        y=mat(q[2]);oy=k.get('y')
        if not oy or q[2]in('yr','sn') or oy[0]!=y[0] and not(oy[0]in'pcr'and y[0]in'pc') or (y[1] and len(oy)>1 and oy[1] and dist(oy[1],y[1])>.2):o['y']=y
    if 'g'in o and k.get('g') and dist(k['g'],o['g'])<.22:del o['g']
    if q[1][0]=='8'and k.get('pp'):o.pop('pp',None)
    x=q[4];o['p']=1 if 'P'in x else 0;o['st']=1 if 's'in x else 0;o['tr']=1 if 't'in x else .1
    if 'v'in x:o['bo']=1
    if 'u'in x:o['u']=1
    if not k.get('yh'):o['yh']=1.7
    put(i,o);n[1]+=1
    if '2'in x and h[8]<2 and not k.get('tw'):h[8]=2;h[14]=max(h[14] or 0,7.2);two.append(i)
print('read',n[1],'new colours',n[0],'second storeys',two)
# the houses between and beyond
S=[i for i in R if i not in D and look(H[i]).get('e') is not None and R[i][3]!='-'and R[i][1][0]!='0'];est=lambda i:R[i][1][0]=='8'or bool(look(H[i]).get('tw'))
SE=[i for i in S if est(i)];SO=[i for i in S if not est(i)];XY=lambda L:np.array([[H[i][0],H[i][1]]for i in L]);PE,PO=XY(SE),XY(SO);last=None;m=[0,0]
order=sorted((i for i,h in enumerate(H) if h and i not in D and h[3]>0 and not h[9] and i not in R),key=lambda i:(round(H[i][2],1),H[i][0]//60,H[i][1]//60,H[i][0]))
for i in order:
    h=H[i];k=look(h)
    if any(a in k for a in KEEP):continue
    L,P_=(SE,PE)if k.get('tw')else(SO,PO);d=np.hypot(P_[:,0]-h[0],P_[:,1]-h[1]);near=[L[j]for j in np.argsort(d)[:16]if L[j]!=last]
    if k.get('w'):
        same=[j for j in near if (R[j][0][0]=='b')==(k['w'][0]=='b')];near=same or near
    j=rnd.choice(near[:12]);last=j;src=look(H[j]);q=R[j];o=front(q,k,0)
    o['q']=''.join(c for c in o['q']if c not in'P'and(c!='t'))
    if k.get('w'):
        # its own colours are known: only the forms
        if k.get('pp') or k.get('tw'):o.pop('pp',None)
        elif 'pp'in o and dist((k['w']+[None])[1]or C['g'],mat(q[0])[1]or C['g'])>.15:o.pop('pp')
        if k.get('g'):o.pop('g',None)
        if 'st'in k:o['q']=o['q'].replace('s','')
        m[0]+=1
    else:
        for a in('w','s','y','t','fr','yh','pp','g'):
            if a in src:o[a]=src[a]
        # not a copy: the tone is a little different, plain houses more often than painted ones
        if len(o['w'])>2 and o['w'][1]and o['w'][0]!='b':f=rnd.uniform(.88,1.1);o['w']=[o['w'][0],[round(v*f,3)for v in o['w'][1]],o['w'][2]]
        o['p']=1 if'P'in q[4]else 0;o['st']=1 if's'in q[4]else 0
        m[1]+=1
    put(i,o)
print('forms given',m[0],'whole fronts given',m[1])
json.dump(H,open(W+'houses.json','w'),ensure_ascii=False,separators=(',',':'))
