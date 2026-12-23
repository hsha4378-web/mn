# Ways that lead to plots, huts, orchards and fields and that the map lacked, read off the picture from above by eye: 80 of them, in and around the town.
#   lanes3.py <map folder>       after zip03.py. Happens once (map.json city.lanes3); restore the map before a second run.
# Every way is tied to the streets it meets; a street it meets halfway is divided there. x east, z south, metres.
import sys,json,math,numpy as np,shapely
W=sys.argv[1]+'/';rd=lambda f:json.load(open(W+f));M=rd('map.json');C=M['city'];J=rd('places.json');HO=rd('houses.json');R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);E=M['edges'];N=M['nodes'];O=np.cumsum([0]+[e[3] for e in E])
if C.get('lanes3'):sys.exit('lanes3 is already in the map')
P=[R[O[i]:O[i+1]].copy() for i in range(len(E))];S=[C['sf'][O[i]:O[i+1]] for i in range(len(E))];Q=np.fromfile(W+'h.bin','<i2').reshape(M['H'],M['W']).cumsum(1,dtype='<i2').astype(float)  # each row holds the differences
# surface (9 bare soil, : pale gravel, 0 paved), half width, points
L='''9 1.4 -795.5 -810 -803 -811.5 -816 -826 -835 -845 -858 -861 -850 -872
9 2.6 -716 -789 -700 -765 -685 -745 -673 -727
9 1.5 -197 -806 -190 -814 -176 -824 -154 -835 -163 -847 -183 -874 -200 -900
9 1.4 -231 -838 -222 -862 -206 -882 -203 -900
: 1.7 281 -719 262 -728 248 -734 243.5 -748 248 -757
9 1.4 169 -661 161 -663 158 -684 124 -722 85 -764
: 1.6 214 -647 246 -604
9 1.5 230 -664 250 -634 270 -605
9 1.6 548 -930 561 -900 550 -896 512 -887 462 -858 416 -826
9 1.6 729 -936 727 -924 699 -904 642 -860 578 -813 515 -767
9 1.5 785 -919 780 -918 740 -884 669 -837 600 -781 535 -730
9 1.5 -860 -459 -850 -440 -818 -428 -800 -418
9 2 -776 -438 -790 -430 -800 -420
9 1.3 -750 -455 -725 -430 -690 -408 -681 -395 -670 -378
9 1.5 -796 -396 -822 -348 -815 -325 -797 -300 -787 -285
: 1.7 -873 -548 -865 -553 -852 -544
: 2 584 -466 583 -447
9 1.8 611 -473 614 -463 626 -440 637 -420
9 1.3 -878 -224 -880 -200 -884 -172
9 1.3 -856 -182 -849 -158 -838 -140
: 1.8 -731 -251 -710 -245 -700 -235 -696 -219
0 2.2 53 -223 68 -228 86 -238 107 -244
: 2.4 157 -154 163 -140 168 -112 184 -90 208 -64
: 1.2 189 -260 205 -268 228 -274
9 1.8 424 -149 442 -153 475 -130 507 -92 540 -72 549 -45 546 -27
9 1.6 430 -200 436 -178 442 -153
9 2.2 -940 -4 -935 18 -890 90 -838 155 -790 210 -783 226 -768 233
: 1.8 -832 255 -808 270
9 1.4 -760 215 -747 235 -722 262
: 1.4 -222 70 -232 98 -249 119 -266 140 -266 150
9 1.3 -262 94 -249 119
: 2.2 -455 206 -463 233 -480 250 -503 266
: 1.8 513 32 522 52 528 78
: 2 296 147 324 180 342 212 347 235 345 263
9 1.8 -885 388 -850 437 -815 487 -798 507
9 1.5 -718 436 -675 404 -652 388
9 1.4 -928 420 -865 517 -815 583 -806 596 -800 609 -781 612
9 1.2 -619 343 -595 358 -573 367
9 1.8 -478 416 -470 447 -458 459
: 1.4 -1300 -1420 -1260 -1375 -1221 -1330 -1240 -1313 -1239 -1302 -1196 -1259 -1172 -1245
9 1.4 -1215 -951 -1170 -976 -1117 -1020
9 1.5 -672 -1303 -658 -1300 -635 -1274 -600 -1222
: 3 133 -1306 100 -1341 52 -1406 9 -1461 -22 -1500 -81 -1564
9 1.5 9 -1461 -11 -1439 -35 -1413
: 1.6 27 -1268 44 -1298 91 -1349 98 -1342
9 1.5 -443 -1309 -439 -1287 -446 -1274
: 2.4 366 -1474 330 -1504
9 1.6 303 -1098 283 -1074 230 -1037
: 1.6 420 -1008 365 -993 283 -1074
9 1.4 296 -1132 274 -1137 248 -1141
9 1.3 622 -957 548 -1028 476 -1102
9 1.5 750 -938 746 -970 720 -1006 682 -1045 646 -1080 583 -1117 504 -1176
9 1.8 -959 -726 -980 -709 -930 -639 -937 -628 -978 -600 -1030 -591 -1152 -526 -1176 -521
9 1.4 -913 -672 -898 -688 -889 -702 -868 -722 -850 -731
: 1.4 -893 -652 -872 -665 -850 -679
9 1.6 -1263 -663 -1217 -596 -1187 -535 -1176 -521
9 1.5 -1176 -521 -1200 -519 -1230 -500
9 1.5 -1152 -526 -1126 -480 -1091 -426 -1066 -418 -1056 -408
: 1.8 -1259 -406 -1224 -354 -1191 -304 -1146 -243 -1137 -238
9 1.6 -961 -483 -943 -470 -929 -461
9 2 -1128 -861 -1074 -774 -1017 -670 -976 -609
9 1.4 -989 -896 -937 -822 -914 -818
9 1.8 -1089 -215 -1070 -207 -1030 -174 -1015 -159 -1000 -163
9 1.6 -1015 -159 -1018 -152
: 1.7 -1143 -149 -1157 -174 -1176 -199 -1209 -198 -1239 -170
: 2.4 -1134 2 -1074 -7 -1030 -20 -1000 -32
9 1.4 -1096 -83 -1057 -85 -1017 -91 -975 -118
9 1.4 -1039 -50 -974 -59 -922 -68
9 1.3 -1083 35 -1065 43 -1048 54 -1004 94 -989 131 -943 192 -909 231 -850 296
: 1.6 -1196 495 -1152 531 -1129 543 -1120 555
9 1.5 -1130 617 -1183 570 -1237 527 -1247 578 -1247 618 -1235 632
9 1.6 -936 764 -952 752 -974 734
9 1.3 -1220 720 -1148 822 -1091 889
9 1.6 -1300 726 -1283 739 -1263 760 -1262 779
9 1.3 -1044 380 -1022 426 -991 458
9 1.5 -391 1146 -417 1145 -440 1147 -450 1132 -483 1070 -526 1007 -583 922
: 2 51 1103 43 1106 -22 1139 -96 1185
: 1.8 382 467 404 454 424 448 429 446
9 1.8 454 477 473 479 491 467 500 471
: 1.6 408 522 435 509 454 493
: 1.8 447 571 470 574 502 568
9 1.6 537 632 561 648 591 657 598 678
9 1.4 598 691 607 694 626 722 641 757 638 768
9 1.8 738 685 750 702 748 721 721 743 674 770
9 1.6 790 1 796 5 815 24 831 52 850 67 869 78
9 1.3 890 -48 908 -15 932 22
9 1.3 830 -11 852 22 874 56'''
def base(x,z):
    fx=min(max((x-M['x0'])/M['C']-.5,1),M['W']-2.01);fz=min(max((z-M['z0'])/M['C']-.5,1),M['H']-2.01);i=round(fx);j=round(fz);t=fx-i;u=fz-j;a=np.array([.5*(.5-t)**2,.75-t*t,.5*(.5+t)**2]);b=np.array([.5*(.5-u)**2,.75-u*u,.5*(.5+u)**2]);return float(b@Q[j-1:j+2,i-1:i+2]@a)*.05
assert Q is not None
def curve(p,st=7.):
    p=np.array(p,float);q=np.vstack([2*p[0]-p[1],p,2*p[-1]-p[-2]]);o=[]
    for i in range(1,len(q)-2):
        a,b,c,d=q[i-1:i+3];t0=0;t1=np.hypot(*(b-a))**.5;t2=t1+np.hypot(*(c-b))**.5;t3=t2+np.hypot(*(d-c))**.5
        for t in np.linspace(t1,t2,16,endpoint=False):
            A1=(t1-t)/t1*a+t/t1*b;A2=(t2-t)/(t2-t1)*b+(t-t1)/(t2-t1)*c;A3=(t3-t)/(t3-t2)*c+(t-t2)/(t3-t2)*d;B1=(t2-t)/t2*A1+t/t2*A2;B2=(t3-t)/(t3-t1)*A2+(t-t1)/(t3-t1)*A3;o.append((t2-t)/(t2-t1)*B1+(t-t1)/(t2-t1)*B2)
    o=np.array(o+[p[-1]]);s=np.r_[0,np.cumsum(np.hypot(*np.diff(o,axis=0).T))];n=max(2,round(s[-1]/st));g=np.linspace(0,s[-1],n+1);return np.c_[np.interp(g,s,o[:,0]),np.interp(g,s,o[:,1])]
conc=set(J['zip']['conc'])
def split(i,s):     # edge i divided at the distance s; gives the new node
    p=P[i];at=np.r_[0,np.cumsum(np.hypot(*np.diff(p[:,:2],axis=0).T))];q=np.array([np.interp(s,at,p[:,k]) for k in range(4)],'f4');q[3]=0;j=int(np.searchsorted(at,s));lo=j-1 if s-at[j-1]<2.5 and j>1 else j;hi=j+1 if at[j]-s<2.5 and j<len(p)-1 else j
    n=len(N);N.append([round(float(q[0]),2),round(float(q[1]),2),round(float(q[2]),2)]);a,b,k,_,hw,one=E[i];S_=S[i];E.append([n,b,k,0,hw,one]);P.append(np.vstack([q,p[hi:]]));S.append(S_[max(hi-1,0)]+S_[hi:]);P[i]=np.vstack([p[:max(lo,1)],q]);S[i]=S_[:max(lo,1)]+S_[min(lo,len(S_)-1)];E[i][1]=n
    for c in C['cross']:
        if c[0]==i and c[1]>s:c[0]=len(E)-1;c[1]=round(c[1]-s,1)
    if i in conc:conc.add(len(E)-1)
    return n
def tie(x,z,far):
    b=None
    for i,p in enumerate(P):
        if len(p)<2 or p[:,0].min()>x+far or p[:,0].max()<x-far or p[:,1].min()>z+far or p[:,1].max()<z-far:continue
        l=shapely.LineString(p[:,:2]);d=l.distance(shapely.Point(x,z))
        if d<far and (b is None or d<b[0]):b=(d,i,l.project(shapely.Point(x,z)),l.length)
    if not b:return None
    d,i,s,le=b
    if s<9:return E[i][0]
    if le-s<9:return E[i][1]
    return split(i,s)
def node(x,z):N.append([round(float(x),2),round(float(z),2),round(base(x,z),2)]);return len(N)-1
def lay(a,b,p,hw,c):
    q=curve(p);q[0]=N[a][:2];q[-1]=N[b][:2];y=np.array([base(*v) for v in q]);y=np.convolve(np.r_[y[0],y[0],y,y[-1],y[-1]],np.ones(5)/5,'valid');s=np.r_[0,np.cumsum(np.hypot(*np.diff(q,axis=0).T))];w=lambda d:np.clip(1-d/22,0,1);y=y+(N[a][2]-y[0])*w(s)+(N[b][2]-y[-1])*w(s[-1]-s);y[0]=N[a][2];y[-1]=N[b][2]
    E.append([a,b,1,len(q),hw,0]);P.append(np.c_[q,y,np.zeros(len(q))].astype('f4'));S.append(c*len(q))
n0=len(E);tot=0;dead=0
for r in L.split('\n'):
    c,hw,*v=r.split();hw=float(hw);p=[(float(v[k]),float(v[k+1])) for k in range(0,len(v),2)];line=shapely.LineString(p);tot+=line.length;ends=[]
    for x,z in(p[0],p[-1]):
        n=tie(x,z,16);ends.append(n)
    if ends[0] is None and ends[1] is None:print('leads nowhere',p[0]);continue
    # crossings on the way
    stops=[(0,ends[0] if ends[0] is not None else node(*p[0]))];fin=ends[1] if ends[1] is not None else node(*p[-1]);dead+=None in ends
    if stops[0][1]==fin:print('loop',p[0]);continue
    for i in range(len(P)):
        if len(P[i])<2:continue
        q=shapely.LineString(P[i][:,:2])
        if q.intersects(line):
            for g in shapely.get_coordinates(q.intersection(line)):
                s=line.project(shapely.Point(g))
                if 14<s<line.length-14 and all(abs(s-t)>12 for t,_ in stops):
                    l=shapely.LineString(P[i][:,:2]);
                    if l.distance(shapely.Point(g))>1:continue
                    t=l.project(shapely.Point(g));stops.append((s,E[i][0] if t<7 else E[i][1] if l.length-t<7 else split(i,t)))
    stops=sorted(stops)+[(line.length,fin)];at=[line.project(shapely.Point(q)) for q in p]
    for (s,a),(t,b) in zip(stops,stops[1:]):
        if a!=b:lay(a,b,[N[a][:2]]+[q for q,u in zip(p,at) if s+4<u<t-4]+[N[b][:2]],hw,c)
# do they run through a house?
D=set(J['drop'])
new=[(i,shapely.LineString(P[i][:,:2]).buffer(E[i][4])) for i in range(n0,len(E)) if E[i][2]==1]
for k,h in enumerate(HO):
    if h and k not in D and abs(h[0])<1400 and abs(h[1])<1700:
        co,si=math.cos(h[2]),math.sin(h[2]);w,d=(h[3],h[4]) if h[3]>0 else (h[5],h[6]);b=shapely.Polygon([(h[0]+co*u-si*v,h[1]+si*u+co*v) for u,v in((-w/2,-d/2),(w/2,-d/2),(w/2,d/2),(-w/2,d/2))])
        for i,g in new:
            if g.intersection(b).area>1.5:print('house',k,[round(v) for v in h[:2]],'in the way of',[round(float(v)) for v in P[i][0][:2]],round(g.intersection(b).area))
for e,p,s in zip(E,P,S):e[3]=len(p);assert len(p)==len(s)
assert all(np.hypot(*(p[0,:2]-N[e[0]][:2]))<.1 and np.hypot(*(p[-1,:2]-N[e[1]][:2]))<.1 for e,p in zip(E[n0:],P[n0:]))
ad=lambda x,z,t,w,d:J['add'].append([x,z,t,0,0,w,d,0,1,1,0,0,.7])
ad(-453.5,464,.55,9.5,11);ad(-702,287.5,.9,9,4.4);ad(-871,-907.5,.6,8,6)      # three huts that had been left out
for h in J['add']:
    co,si=math.cos(h[2]),math.sin(h[2]);w,d,o=h[5],h[6],h[7];b=shapely.Polygon([(h[0]+co*u-si*v,h[1]+si*u+co*v) for u,v in((-w/2,o-d/2),(w/2,o-d/2),(w/2,o+d/2),(-w/2,o+d/2))])
    for i,g in new:
        if g.intersection(b).area>1.5:print('building',[round(v) for v in h[:2]],'in the way of',[round(float(v)) for v in P[i][0][:2]],round(g.intersection(b).area))
# nothing stands in the new ways
TB=shapely.STRtree([g for _,g in new]);free=lambda g:not len(TB.query(g,predicate='intersects'));B=J['bazaar'];pt=lambda x,z,r=.5:shapely.Point(x,z).buffer(r);n1=[len(B['tr']),len(J['zip']['sc']),len(B['wl'])]
B['tr']=[q for q in B['tr'] if free(pt(q[1],q[2]))];B['wl']=[q for q in B['wl'] if free(shapely.LineString(q[:2]))];J['zip']['sc']=[q for q in J['zip']['sc'] if q[0] in('kb','flat') or free(shapely.LineString(q[4:6]) if q[0] in('wire','rail','pick') else pt(q[1],q[2]))]
print('out of the way',[a-b for a,b in zip(n1,[len(B['tr']),len(J['zip']['sc']),len(B['wl'])])])
C['sf']=''.join(S);C['lanes3']=1;J['zip']['conc']=sorted(conc);np.vstack(P).astype('<f4').tofile(W+'roads.bin');wr=lambda f,o:json.dump(o,open(W+f,'w'),separators=(',',':'),ensure_ascii=False);wr('map.json',M);wr('places.json',J)
print('ways',len(L.split('\n')),round(tot),'m, edges',n0,'→',len(E),'one end free',dead)
