"""The clouds of a photographed sky, apart from its colour: red = how thick, green = how light, blue = how light their finest detail is.
python3 -I tools/sky.py <kloofendal_48d_partly_cloudy_puresky as .npy, float32 1024x2048x3, linear> <www/mat/sky.webp> [preview.png]
Picture: Greg Zaal and Jarod Guest, Poly Haven, CC0. The upper half is kept: top row = straight up, bottom row = horizon."""
import sys,numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter,label
a=np.load(sys.argv[1])[:512].astype(np.float64);H,W=a.shape[:2]
el=(1-(np.arange(H)+.5)/H)*np.pi/2;az=(np.arange(W)+.5)/W*2*np.pi;E,A=np.meshgrid(el,az,indexing='ij')
s0,s1=np.radians(48),(1218.5/2048)*2*np.pi;cs=np.sin(E)*np.sin(s0)+np.cos(E)*np.cos(s0)*np.cos(A-s1);ang=np.degrees(np.arccos(np.clip(cs,-1,1)))
l=a@[.25,.6,.15];q=np.clip(a[...,0]/np.maximum(a[...,2],1e-6),0,1.2)
# clear sky gets whiter towards the sun and the horizon: take the bluest value found at the same angle and height
b=np.zeros_like(q);ai=np.clip(ang/6,0,24).astype(int);ei=np.clip(np.degrees(E)/6,0,14).astype(int);T=np.full((25,15),np.nan)
for i in range(25):
    for j in range(15):
        m=(ai==i)&(ei==j)
        if m.sum()>200:T[i,j]=np.percentile(q[m],12)
for i in range(25):
    r=T[i];k=~np.isnan(r);T[i]=np.interp(np.arange(15),np.flatnonzero(k),r[k]) if k.any() else .55
T=gaussian_filter(T,.8,mode='nearest');from scipy.ndimage import map_coordinates
b=map_coordinates(T,[np.clip(ang/6-.5,0,24),np.clip(np.degrees(E)/6-.5,0,14)],order=1,mode='nearest')
c=np.clip((q-b-.05)/np.maximum(.93-b-.05,.12),0,1);c=c*c*(3-2*c)
# the inside of a cloud is solid, even where it is as dark and blue as the sky
c=np.maximum(c,np.clip((gaussian_filter((c>.22).astype(float),6,mode=['nearest','wrap'])-.62)/.33,0,1))
# three clouds against the light have a bright rim and a grey-blue inside that looks like clear sky: fill them by their outline (x0,x1,y0,y1 in the picture, how dark still counts, widest gap)
from scipy.ndimage import binary_closing,binary_fill_holes
for x0,x1,y0,y1,th,r in((1195,1385,318,424,.18,17),(935,1040,368,448,.09,12),(1070,1165,376,432,.22,8)):
    yy,xx=np.mgrid[-r:r+1,-r:r+1];k=np.pad(c[y0:y1,x0:x1]>th,r);k=binary_fill_holes(binary_closing(k,xx**2+yy**2<=r*r))[r:-r,r:-r];lb_=label(k)[0];k=lb_==np.bincount(lb_.ravel())[1:].argmax()+1
    c[y0:y1,x0:x1]=np.maximum(c[y0:y1,x0:x1],np.clip((gaussian_filter(k.astype(float),2.2)-.5)*2.6,0,1))
# haze that covers everything just above the horizon is left to the sky itself
c*=np.clip((np.degrees(E)+1.0)/5.5,0,1)
L=np.log(np.maximum(l,1e-3));w=np.maximum(c,1e-3);g=lambda x,s:gaussian_filter(x,s,mode=['nearest','wrap'])
m=g(L*w,60)/g(w,60);v=(L-m)/.62;lt=np.clip(.62+.40*v,0,1);n=np.clip((9-ang)/5,0,1);lt=lt*(1-n)+.95*n;c=c*(1-n)+gaussian_filter(np.where(ang<5,.5,c),9)*n;d=np.clip(.5+(L-g(L*w,5)/g(w,5))*1.6,0,1)
# nothing may jump at the edge of a cloud, or the packed picture draws a thin line around it
k=np.clip((gaussian_filter(np.maximum(c-.03,0),1.5,mode=['nearest','wrap']))/.25,0,1);c=np.clip((c-.03)/.97,0,1);o=np.dstack([c,.7+(lt-.7)*k,.5+(d-.5)*k]);Image.fromarray((np.clip(o,0,1)*255+.5).astype(np.uint8)).save(sys.argv[2],quality=93,method=6,use_sharp_yuv=True)
import os;print(os.path.getsize(sys.argv[2])//1024,'KB cover',round(float(c.mean()),3))
if len(sys.argv)>3:Image.fromarray((np.clip(np.vstack([np.dstack([c]*3),np.dstack([lt*c+(1-c)*.2]*3)]),0,1)*255).astype(np.uint8)).save(sys.argv[3])
