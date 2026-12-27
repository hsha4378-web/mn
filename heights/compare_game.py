"""Compares the heights of the game's joined map (Sirwan + Halabja) with Copernicus GLO-30.
usage: compare_game.py <sirwan h.bin> <halabja h.bin> <cop N35E045.tif> <cop N35E046.tif>"""
import sys,math,numpy as np,rasterio
from scipy.ndimage import map_coordinates as mc,gaussian_filter,label
a,b,c,d=sys.argv[1:5];H,W=1024,768
rd=lambda f,h,w:np.fromfile(f,'<i2').reshape(h,w).astype('i4').cumsum(1)*.05
G=rd(b,H,W);G[:512,:512]=rd(a,512,512)
KX=math.cos(math.radians(35.254))*111320;KY=110850
x,z=np.meshgrid(-4096+(np.arange(W)+.5)*16,-4096+(np.arange(H)+.5)*16);lo=45.94+x/KX;la=35.254-z/KY
C=np.hstack([rasterio.open(f).read(1) for f in(c,d)]);R=gaussian_filter(mc(C,[(36-la)*3600,(lo-45)*3600],order=1),2.6)
D=G-R;off=np.median(D[:512,:512]);E=D-off;print('offset (game minus real)',round(off,2))
for n,s in(('Sirwan square',np.s_[:512,:512]),('Halabja square',np.s_[512:,256:]),('all',np.s_[:,:])):
    e=E[s];print(n,'median',e.mean().round(2),np.median(e).round(2),'abs p50/p90/p99/max',np.percentile(abs(e),[50,90,99,100]).round(1))
at=lambda q,la_,lo_:mc(q,[[(-(la_-35.254)*KY+4096)/16-.5],[((lo_-45.94)*KX+4096)/16-.5]],order=1)[0]
for n,p,q in(('Sirwan',35.25417,45.93994),('Halabja',35.17921,45.98737)):print(n,'game y',at(G,p,q).round(1),'copernicus',at(R,p,q).round(1),'same frame',(at(R,p,q)+off).round(1))
L,n=label(abs(E)>15);s=np.bincount(L.ravel());s[0]=0
for k in s.argsort()[::-1][:8]:
    if s[k]>20:j,i=np.where(L==k);m=abs(E[j,i]).argmax();print('patch',s[k]*256//10000,'ha at x,z',int(x[j[m],i[m]]),int(z[j[m],i[m]]),'lat,lon',la[j[m],i[m]].round(4),lo[j[m],i[m]].round(4),'game-real',E[j[m],i[m]].round(1))
