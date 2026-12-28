"""The last look over the houses of Halabja: a house that a corner puts on a street goes back from it, and of two that stand in each other only one stays. Its number stays empty (null) for a later one."""
import math,numpy as np
def base(h):                                                   # the walls of a house on the ground
    from shapely.geometry import Polygon
    c,s=math.cos(h[2]),math.sin(h[2]);w,d=h[5]/2,h[6]/2;dx=h[10] if len(h)>10 else 0;x,z=h[0]+c*dx-s*h[7],h[1]+s*dx+c*h[7]
    return Polygon([(x+c*a-s*b,z+s*a+c*b) for a,b in((-w,-d),(w,-d),(w,d),(-w,d))])
def clear(H,net,old=0,share=.25):
    """old: how many numbers were published before; they stay before new ones do"""
    from scipy.spatial import cKDTree
    from shapely.strtree import STRtree
    T=cKDTree(net.R[:,:2]);moved=0
    for h in H:
        if not h:continue
        for _ in range(4):
            b=None
            for x,z in list(base(h).exterior.coords)[:4]:
                d,i=T.query((x,z));g=d-net.hw[i]
                if b is None or g<b[0]:b=(g,x-net.R[i,0],z-net.R[i,1])
            if b[0]>=-.5:break
            q=base(h).centroid;d,i=T.query((q.x,q.y));v=np.array([q.x-net.R[i,0],q.y-net.R[i,1]]);n=np.hypot(*v)
            if n<1:break
            h[0]=round(h[0]+v[0]/n*(.3-b[0]),2);h[1]=round(h[1]+v[1]/n*(.3-b[0]),2);moved+=1
    L=[(i,base(h)) for i,h in enumerate(H) if h];t=STRtree([p for _,p in L]);gone=set()
    # a row of shops first, then what was published, then the larger one
    rank=lambda i,p:(not H[i][9],i>=old,-p.area,i)
    for k in sorted(range(len(L)),key=lambda k:rank(*L[k])):
        i,p=L[k]
        if i in gone:continue
        for j in t.query(p):
            o,r=L[j]
            if o!=i and o not in gone and rank(o,r)>rank(i,p) and p.intersection(r).area>share*min(p.area,r.area) and not (H[o][9] and H[i][9]):gone.add(o)
    for i in gone:H[i]=None
    return moved,len(gone)
