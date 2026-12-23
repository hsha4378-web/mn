# Rectangles in the frame of a house: s=[u0,u1,v0,v1] around (x,z), turned by t. Shared by fit.py and yards.py.
import math,shapely
def quad(x,z,t,s):c,q=math.cos(t),math.sin(t);return shapely.Polygon([(x+c*u-q*v,z+q*u+c*v) for u,v in((s[0],s[2]),(s[1],s[2]),(s[1],s[3]),(s[0],s[3]))])
own=lambda h:[h[10]-h[5]/2,h[10]+h[5]/2,h[7]-h[6]/2,h[7]+h[6]/2]
ar=lambda s:(s[1]-s[0])*(s[3]-s[2])
def over(f,s,obst):p=quad(*f,s);return sum(q.intersection(p).area for q in obst)
def shrink(f,s,obst,lim,goal=.5,step=.4):
    """pull the sides of s in until no more than goal of the others is left inside, but never past lim"""
    k=over(f,s,obst)
    for _ in range(90):
        if k<goal:break
        best=None
        for e in range(4):
            d=min(step,abs(lim[e]-s[e]))
            if d<.02:continue
            n=list(s);n[e]+=d if e in(0,2) else -d;v=over(f,n,obst);r=(k-v)/max(.02,ar(s)-ar(n))
            if best is None or r>best[0]+1e-6:best=(r,n,v)
        if best is None:break
        if best[0]<.02:
            # nothing at the edges: something stands in the middle; cut off the end that costs least, and only as far as needed
            c=[]
            for e in range(4):
                n=list(s);n[e]=lim[e];v=over(f,n,obst)
                if v>k-.3:continue
                a,b=0.,1.
                for _ in range(7):
                    m=list(s);m[e]=s[e]+(lim[e]-s[e])*(a+b)/2
                    if over(f,m,obst)>v+.2:a=(a+b)/2
                    else:b=(a+b)/2
                m=list(s);m[e]=s[e]+(lim[e]-s[e])*b;c.append(((ar(s)-ar(m))/(k-v),m,v))
            if not c:break
            _,s,k=min(c,key=lambda q:q[0]);continue
        s,k=best[1],best[2]
    return s,k
