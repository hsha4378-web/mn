#!/usr/bin/env python3
"""Cuts the recordings of batch.mjs into lines and packs them for the game.
  pack.py <folder with <voice>.<batch>.mp3>        the lines of batches.json -> snd/voice.*
  pack.py <folder> more                            the lines of more.json (more.mjs) -> snd/voice2.*
  pack.py <folder> more2                           the lines of more2.json (more2.mjs) -> snd/voice3.*
Writes snd/voice.bin (one small ogg after the other) and snd/voice.json (words -> voice -> [place, size, seconds]) and tells which lines look wrong.
Needs numpy and ffmpeg. The lines are found by the quiet places that fit best to how long each line must take."""
import sys,os,json,glob,subprocess,numpy as np
from concurrent.futures import ThreadPoolExecutor
SR=16000;HERE=os.path.dirname(os.path.abspath(__file__));SND=HERE+'/../../app/src/main/assets/www/snd/'
def load(f):return np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',f,'-ac','1','-ar',str(SR),'-f','f32le','-'],capture_output=True).stdout,np.float32)
def weight(l):return len([c for c in l if c.isalpha()])+3*sum(c in '!؟.،…' for c in l)+3
def cut(a,L):
    H=160;n=len(a)//H;e=20*np.log10(np.sqrt((a[:n*H].reshape(n,H)**2).mean(1))+1e-6);e=np.convolve(e,np.ones(3)/3,'same');q=e<np.percentile(e,90)-26
    S=[];i=0
    while i<n:
        j=i
        while j<n and q[j]==q[i]:j+=1
        if q[i] and j-i>=4:S.append((i,j))
        i=j
    if not S or S[0][0]>5:S=[(0,1)]+S
    if S[-1][1]<n-3:S.append((n-1,n))
    w=np.array([weight(l) for l in L]);k=sum(b[0]-a_[1] for a_,b in zip(S,S[1:]))/w.sum();m=len(L);N=len(S)
    D=np.full((m+1,N),1e18);B=np.zeros((m+1,N),int);D[0,0]=0
    for l in range(1,m+1):
        for j in range(l,N):
            for i in range(max(l-1,j-14),j):
                d=S[j][0]-S[i][1]
                if D[l-1,i]>=1e18 or d<8:continue
                c=D[l-1,i]+np.log(d/(w[l-1]*k))**2*6-min(S[j][1]-S[j][0],90)*.035
                if c<D[l,j]:D[l,j]=c;B[l,j]=i
    j=N-1;O=[]
    for l in range(m,0,-1):i=B[l,j];O.append((S[i][1]*H/SR,S[j][0]*H/SR));j=i
    return O[::-1],k*H/SR
if __name__=='__main__':
    MORE=len(sys.argv)>2;SET=sys.argv[2] if MORE else 'batches';NAME={'batches':'voice','more':'voice2','more2':'voice3'}[SET];B={b['id']:b for b in json.load(open(HERE+'/'+SET+'.json'))};T={};J=[]
    for f in sorted(glob.glob(sys.argv[1]+'/*.*.mp3')):
        v,b=os.path.basename(f).split('.')[:2]
        if b not in B:continue
        L=[x[1] for x in B[b]['lines']];a=load(f);O,k=cut(a,L);bad=0
        for (s,e),l in zip(O,L):
            r=(e-s)/(weight(l)*k)
            if r<.5 or r>2 or e-s>9:print('  ?',v,b,f'{s:.2f}-{e:.2f} x{r:.2f}',l);bad+=1
            p=a[int(s*SR):int(e*SR)];lv=np.sqrt((p**2).mean());pk=np.abs(p).max();J.append((v,l,f,max(0,s-.05),e+.12,min(.11/lv,.93/pk)))
        print(v,b,len(L),'lines',bad,'to look at')
    def enc(j):
        v,l,f,s,e,g=j;d=e-s
        return subprocess.run(['ffmpeg','-v','error','-ss',f'{s:.3f}','-t',f'{d:.3f}','-i',f,'-ac','1','-af',f'highpass=f=80,volume={g:.3f},afade=t=in:d=0.02,afade=t=out:st={d-.08:.3f}:d=0.08','-c:a','libopus','-b:a','24k','-ar','48000','-map_metadata','-1','-fflags','+bitexact','-f','ogg','-'],capture_output=True,check=True).stdout
    o=0
    with ThreadPoolExecutor(4) as P,open(SND+NAME+'.bin','wb') as F:
        for j,b in zip(J,P.map(enc,J)):F.write(b);T.setdefault(j[1],{})[j[0]]=[o,len(b),round(j[4]-j[3],2)];o+=len(b)
    json.dump(T,open(SND+NAME+'.json','w'),ensure_ascii=False,separators=(',',':'));print(len(J),'recordings',len(T),'lines',o,'bytes')
