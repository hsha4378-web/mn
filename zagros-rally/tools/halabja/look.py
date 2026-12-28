#!/usr/bin/env python3
"""What the satellite picture tells about Halabja: green and pale ground, every tree, the tone of each roof, paved or bare streets. Uses the scripts made for Sirwan.

  python3 tools/halabja/look.py fetch <work>     the picture of the whole square (0.4 m per pixel, 1.2 GB, not kept in the project)
  python3 tools/halabja/look.py read <work>      ground.bin and trees.bin, two columns more in houses.json, city.sf in map.json - all in <work>/out, before join.py put
"""
import sys,os,json,math,io,threading
CMD,WK=sys.argv[1],os.path.abspath(sys.argv[2]);TL=os.path.dirname(os.path.dirname(os.path.abspath(__file__)));os.environ['CITY_TMP']=WK+'/city';sys.argv=['city.py','halabja','none'];sys.path[:0]=[TL,TL+'/sirwan']
import numpy as np,city;from PIL import Image;from scipy import ndimage as ni;import concurrent.futures as cf
# tools/khurmal/join.py: the same for Khurmal's square, whose middle is given in metres from the middle of Halabja's
if os.environ.get('LOOK_AT'):_x,_z=map(float,os.environ['LOOK_AT'].split(','));city.LON0+=_x/city.KX;city.LAT0-=_z/city.KY
BIG,AIR,W=WK+'/big.npy',WK+'/air.npy',WK+'/out';SHIFT=(0,0);ST=.4;N=20480
def fetch(z=18):
    n=2**z;tx=lambda x:(city.LON0+x/city.KX+180)/360*n;ty=lambda q:(1-np.arcsinh(np.tan(np.radians(city.LAT0-q/city.KY)))/math.pi)/2*n
    A=np.lib.format.open_memmap(BIG,'w+','u1',(N,N,3));miss=[]
    def tile(p):
        u=f'https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{p[1]}/{p[0]}'
        for k in range(4):
            try:r=city.S().get(u,timeout=30);r.raise_for_status();return np.asarray(Image.open(io.BytesIO(r.content)).convert('RGB'))
            except Exception:pass
        miss.append(p);return np.full((256,256,3),120,'u1')
    def block(b):
        i,j=b;s=1024;gx=-4096+(i*s+np.arange(s)+.5)*ST-SHIFT[0];gz=-4096+(j*s+np.arange(s)+.5)*ST-SHIFT[1];fx,fy=tx(gx),ty(gz);x0,x1,y0,y1=int(fx[0]-.01),int(fx[-1]+.01),int(fy[0]-.01),int(fy[-1]+.01);T=np.zeros(((y1-y0+1)*256,(x1-x0+1)*256,3),'u1')
        for x in range(x0,x1+1):
            for y in range(y0,y1+1):T[(y-y0)*256:(y-y0+1)*256,(x-x0)*256:(x-x0+1)*256]=tile((x,y))
        yy,xx=np.meshgrid((fy-y0)*256-.5,(fx-x0)*256-.5,indexing='ij');A[j*s:(j+1)*s,i*s:(i+1)*s]=np.stack([ni.map_coordinates(T[...,c].astype('f4'),[yy,xx],order=1,mode='nearest') for c in range(3)],-1)
    with cf.ThreadPoolExecutor(24) as ex:list(ex.map(block,[(i,j) for j in range(20) for i in range(20)]))
    A.flush();print('picture',A[::97,::97].mean((0,1)).round(),'missing',len(miss))
def read():
    import around;H=json.load(open(W+'/houses.json'))
    hs=[]
    for h in H:c,s=math.cos(h[2]),math.sin(h[2]);hs.append([h[0]-s*h[7]+c*h[10],h[1]+c*h[7]+s*h[10],h[2],h[5],h[6]])
    json.dump(hs,open(WK+'/hs.json','w'));around.IN=(0,0,0,0);around.air(BIG,AIR,*([12] if os.environ.get('LOOK_AT') else []));around.fields(BIG,AIR,W,WK+'/hs.json',W)
    p=TL+'/sirwan/tones.py';sys.argv=['tones.py',BIG,W];exec(compile(open(p).read().replace('.4,-1000,-1300','.4,-4096,-4096'),p,'exec'),{'__name__':'tones'})
if __name__=='__main__':{'fetch':fetch,'read':read}[CMD]()
