#!/usr/bin/env python3
"""Makes an update file for the game: every file of the game that differs from the ones in a finished APK, signed with the key of that APK.
  update.py <base.apk> <version> <out.zip> [keystore] [--since <the update before.zip>]
With --also <another.apk> of the same versionCode the update serves both: it holds what differs from either.
With --since the zip holds only what the update before did not have already; the phone takes the rest from there.
Refuses when something outside the game's own files (assets/www) has to change: that needs a new APK. The app side is Update.java."""
import sys,os,re,zipfile,hashlib,subprocess,tempfile
since=None;also=[]
while '--also' in sys.argv:i=sys.argv.index('--also');also.append(sys.argv[i+1]);del sys.argv[i:i+2]
if '--since' in sys.argv:i=sys.argv.index('--since');since=sys.argv[i+1];del sys.argv[i:i+2]
apk,ver,out=sys.argv[1:4];ks=sys.argv[4] if len(sys.argv)>4 else os.path.expanduser('~/.android/debug.keystore')
here=os.path.dirname(os.path.abspath(__file__));www=os.environ.get('WWW') or os.path.join(here,'../app/src/main/assets/www');sdk=os.environ.get('ANDROID_HOME','/opt/asdk');bt=sorted(os.listdir(sdk+'/build-tools'))[-1]
run=lambda *a,**k:subprocess.run(a,check=True,capture_output=True,**k).stdout
code=lambda a:re.search(r"versionCode='(\d+)'",run(f'{sdk}/build-tools/{bt}/aapt2','dump','badging',a).decode()).group(1)
base=code(apk);assert all(code(a)==base for a in also),'the APKs have not the same code'
olds=[(z,set(z.namelist())) for z in map(zipfile.ZipFile,[apk,*also])]
files=[]
for d,_,fs in os.walk(www):
    for f in fs:
        p=os.path.join(d,f);n=os.path.relpath(p,www).replace(os.sep,'/');b=open(p,'rb').read()
        if all('assets/www/'+n in N and z.read('assets/www/'+n)==b for z,N in olds):continue
        assert re.fullmatch(r'[A-Za-z0-9_./-]+',n),n
        files.append((n,b))
files.sort()
if not files:sys.exit('nothing has changed')
text=(f'version {ver}\nbase {base}\n'+''.join(f'file {hashlib.sha256(b).hexdigest()} {len(b)} {n}\n' for n,b in files)).encode()
have=set()
if since:
    head=zipfile.ZipFile(since).read('update.txt').decode();assert f'\nbase {base}\n' in head,'the update before is for another APK'
    have={tuple(l.split(' ')[1::2]) for l in head.split('\n') if l.startswith('file ')}
new=[(n,b) for n,b in files if (hashlib.sha256(b).hexdigest(),n) not in have]
with tempfile.TemporaryDirectory() as t:
    q=lambda n:os.path.join(t,n);open(q('t'),'wb').write(text)
    run('keytool','-importkeystore','-srckeystore',ks,'-srcstorepass','android','-destkeystore',q('k'),'-deststoretype','PKCS12','-deststorepass','android')
    open(q('p'),'wb').write(run('openssl','pkcs12','-in',q('k'),'-nodes','-nocerts','-passin','pass:android'));sig=run('openssl','dgst','-sha256','-sign',q('p'),q('t'))
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    z.writestr('update.txt',text);z.writestr('update.sig',sig)
    for n,b in new:z.writestr('www/'+n,b)
print(ver,'for APK',base,':',len(new),'of',len(files),'files',round(os.path.getsize(out)/1e6,2),'MB',[n for n,_ in new])
