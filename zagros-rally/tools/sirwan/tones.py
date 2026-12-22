# Reads two things from the traced satellite picture: the tone of every roof and whether a street is paved.
#   python3 tones.py <img.npy: 0.4 m per pixel, first pixel at x -1000, z -1300> <map folder>
# Only the resulting numbers are stored: houses.json gets two more columns, map.json gets city.sf (one digit for each road sample, 0 paved … 9 bare soil).
import sys,json,numpy as np
A=np.load(sys.argv[1],mmap_mode='r');W=sys.argv[2].rstrip('/')+'/';ST,X0,Z0=.4,-1000,-1300
def at(x,z):
    i=((np.asarray(x)-X0)/ST).astype(int);j=((np.asarray(z)-Z0)/ST).astype(int);ok=(i>=0)&(j>=0)&(i<A.shape[1])&(j<A.shape[0]);v=np.full(i.shape+(3,),np.nan);v[ok]=A[j[ok],i[ok]];return v
H=json.load(open(W+'houses.json'));cnt=[0]*7
for h in H:
    x,z,t,pw,pd,w,d,dz=h[:8];dx=h[10] if len(h)>10 else 0;c,s=np.cos(t),-np.sin(t);hx=x+s*dz+c*dx;hz=z+c*dz-s*dx
    a,b=np.meshgrid(np.linspace(-.34,.34,9)*w,np.linspace(-.34,.34,9)*d);v=at(hx+c*a+s*b,hz-s*a+c*b).reshape(-1,3);k,l=0,.5
    if np.isfinite(v).all():
        L=v.mean(1);u=v[L>np.percentile(L,35)];m=np.median(u,0);lum=m.mean();rg=m[0]/m[1];bl=m[2]/m[0]
        k=4 if bl>1.03 else 5 if bl>.955 and lum<222 else 2 if lum>209 else 3 if rg>1.112 else 6 if lum<169 else 1 if rg>1.078 else 0
        l=float(np.clip((lum-90)/140,0,1))
    cnt[k]+=1;h[:]=(h+[0]*11)[:11]+[k,round(l,2)]
json.dump(H,open(W+'houses.json','w'),separators=(',',':'),ensure_ascii=False);print('roofs',cnt)
M=json.load(open(W+'map.json'));R=np.fromfile(W+'roads.bin','<f4').reshape(-1,4);o=0;S=[]
for e in M['edges']:
    a,b,k,n,hw=e[:5];hw=hw or [0,4.3,5.2,5.6,9][k];p=R[o:o+n,:2].astype(float);o+=n;d=np.gradient(p,axis=0) if n>1 else np.ones((n,2));l=np.hypot(d[:,0],d[:,1])+1e-6;nx,nz=-d[:,1]/l,d[:,0]/l
    v=np.stack([at(p[:,0]+nx*u*hw,p[:,1]+nz*u*hw) for u in np.linspace(-.5,.5,7)],1);L=v.mean(2);r=np.where((L>122)&(L<235),v[...,0]/v[...,1],np.nan)
    with np.errstate(all='ignore'):
        q=np.nanmedian(r,1);g=np.nanmedian(r) if np.isfinite(r).any() else 1.08
    q=np.where(np.isfinite(q),q,g);f=np.array([np.median(q[max(0,i-7):i+8]) for i in range(n)]);f=.45*f+.55*g;S.append(np.clip((f-1.108)/.022,0,1)*(0 if k>2 else 1) if k>1 else np.full(n,1.))
S=np.concatenate(S);M['city']['sf']=''.join(str(int(round(v*9))) for v in S);json.dump(M,open(W+'map.json','w'),separators=(',',':'),ensure_ascii=False);print('samples',len(S),'bare',int((S>.5).sum()))
np.save('/tmp/claude-0/s/317637451749/scratchpad/sir/sf.npy',S) if len(sys.argv)>3 else None
