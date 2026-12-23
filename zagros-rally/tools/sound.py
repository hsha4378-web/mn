"""Cuts the recorded sounds of the game out of free recordings (see README) and packs them small.
python3 sound.py <folder "Sounds" of the package com.mavrodiev.asset-library> <www/snd> <folder "files" of the package @storytype/sounds-earshot>
fx.ogg holds short sounds one after the other, snd.json says where each begins; the others are loops without a seam."""
import sys,subprocess,json,os
import numpy as np
S,W,E=sys.argv[1:4];R=48000
def load(f):
    b=subprocess.run(['ffmpeg','-v','error','-i',os.path.join(S,f),'-ac','1','-ar',str(R),'-f','f32le','-'],capture_output=True,check=True).stdout;return np.frombuffer(b,np.float32).copy()
def hp(a,f):
    """away with rumble below f"""
    k=np.fft.rfft(a);q=np.fft.rfftfreq(len(a),1/R);return np.fft.irfft(k*(1/(1+(f/np.maximum(q,1e-3))**6)),len(a)).astype(np.float32)
def save(a,name,rate):
    subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(R),'-ac','1','-i','-','-c:a','libopus','-b:a',str(rate)+'k','-application','audio','-map_metadata','-1',os.path.join(W,name+'.ogg')],input=a.astype(np.float32).tobytes(),check=True)
def rms(a):return float(np.sqrt(np.mean(a*a))+1e-9)
fx=[];tab={};pos=0
def slot(name,a,peak=.9,fade=.06,low=0):
    """one short sound: rounded at both ends, brought to one loudness"""
    global pos
    if low:a=hp(a,low)
    a=a.copy();n=int(.003*R);a[:n]*=np.linspace(0,1,n);n=min(len(a)//2,int(fade*R));a[-n:]*=np.linspace(1,0,n)**2
    a*=peak/max(1e-6,abs(a).max());gap=np.zeros(int(.12*R),np.float32);tab[name]=[round(pos/R,4),round(len(a)/R,4)];fx.append(np.concatenate([a,gap]));pos+=len(a)+len(gap)
cut=lambda a,t,l:a[int(t*R):int((t+l)*R)]
c=load('Effects/Footsteps/Footsteps-Concrete-Corridor.ogg')
for i,t in enumerate((3.14,3.75,5.56,6.16,7.93,8.51,10.26,11.42)):slot(f'c{i}',cut(c,t-.03,.3),.8,.12,60)
g=load('Effects/Footsteps/Footsteps-Grass-Boots.ogg')
for i,t in enumerate((.1,.8,1.49,2.28,3.06,3.8)):slot(f'g{i}',cut(g,t-.03,.36),.8,.12,60)
slot('thud',cut(load('Effects/Impacts/Thud-Heavy-Dirt.ogg'),.33,1.1),.9,.4)
slot('metal',load('Effects/Impacts/Metal-Hit.ogg'),.9,.2)
slot('glass',cut(load('Effects/Impacts/Glass-Break-Bottle.ogg'),.49,1.6),.9,.5)
slot('debris',cut(load('Effects/Impacts/Rubble-Debris-Crash.ogg'),0,2.3),.9,.9)
slot('wood',cut(load('Effects/Impacts/Wood-Crack.ogg'),.09,.9),.9,.3)
d=load('Effects/Doors/Door-Metal-Slam.ogg');slot('latch',cut(d,.02,.4),.7,.15);slot('door',cut(d,.45,.7),.9,.35)
slot('whoosh',load('Effects/Moments/Whoosh-Stick.ogg'),.6,.15)
slot('thunder',cut(load('Effects/Weather/Thunder-Distant-Rumble.ogg'),1.5,11),.9,4)
t=load('Effects/Weather/Thunder-Mid-Crack-Rumble.ogg');slot('thunder2',cut(t,0,9),.9,4)
# voices of the animals
for n,f,p,fd,lo in(('sheep','sheep-bleat',.8,.08,120),('goat','goat-bleat',.8,.1,120),('cow','cow-moo',.85,.3,60),('donkey','donkey-bray',.85,.4,90),('dog','dog-bark',.9,.1,90),('cat','cat-meow',.7,.12,150),('hen','chicken-cluck',.7,.08,200),('cock','rooster-crow',.8,.15,200),('wings','wings-flap',.7,.5,120)):slot('z_'+n,load(os.path.join(os.path.abspath(E),f+'.mp3')),p,fd,lo)
a=np.concatenate(fx);save(a,'fx',72);print('fx',round(len(a)/R,1),'s')
def loop(name,f,L,rate,low=0,target=.06,calm=True):
    """the calmest stretch of a recording, its end led into its beginning"""
    a=load(f)
    if low:a=hp(a,low)
    x=1.2;n=int((L+x+.12)*R);h=R//2;best=None
    for o in range(h,max(h+1,len(a)-n-h),h):
        s=a[o:o+n];m=np.sqrt(np.add.reduceat(s*s,np.arange(0,n,h//2))/(h//2));v=float(np.std(np.log(m+1e-6))) if calm else -float(np.mean(m))
        if best is None or v<best[0]:best=(v,o)
    o=best[1];s=a[o:o+n];l=int(L*R);k=int(x*R);p=np.linspace(0,np.pi/2,k);q=s[:l].copy();q[:k]=s[:k]*np.sin(p)+s[l:l+k]*np.cos(p);m=int(.05*R);q=np.concatenate([q[-m:],q,q[:m]]);q*=target/rms(q);q=np.tanh(q*1.05)/1.05
    save(q,name,rate);tab[name]=[.05,round(l/R,4)];print(name,'from',o/R,'peak',round(float(abs(q).max()),2),os.path.getsize(os.path.join(W,name+'.ogg'))//1024,'KB')
loop('birds','Soundscape/Bed/Bed-Forest-Birds-Wind.ogg',16,56,180,.05,False)
loop('night','Soundscape/Bed/Bed-Crickets-Night.ogg',10,48,200)
loop('wind','Soundscape/Bed/Bed-Wind.ogg',14,40,40)
loop('rain','Soundscape/Mid/Mid-Rain-Steady-Close.ogg',9,64,80)
loop('roof','Soundscape/Mid/Mid-Rain-On-Canopy.ogg',8,56,60)
loop('stream','Soundscape/Bed/Bed-Stream.ogg',8,56,60)
json.dump(tab,open(os.path.join(W,'snd.json'),'w'),separators=(',',':'));print(sum(os.path.getsize(os.path.join(W,f)) for f in os.listdir(W))//1024,'KB',tab)
