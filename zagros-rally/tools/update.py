#!/usr/bin/env python3
"""Makes an update file for the game: every file of the game that differs from the ones in a finished APK, signed with the key of that APK.
  update.py <base.apk> <version> <out.zip> [keystore] [--since <the update before.zip>]
With --also <another.apk> of the same versionCode the update serves both: it holds what differs from either.
Instead of an APK the base may be a list of its files (tools/base-39.json, made with --list <out.json> in place of <version> <out.zip>), so that the APKs need not be at hand.
With --since the zip holds only what the update before did not have already; the phone takes the rest from there.
Refuses when something outside the game's own files (assets/www) has to change: that needs a new APK. The app side is Update.java."""
import sys,os,re,zipfile,hashlib,subprocess,tempfile
import json
since=None;also=[]
while '--also' in sys.argv:i=sys.argv.index('--also');also.append(sys.argv[i+1]);del sys.argv[i:i+2]
if '--since' in sys.argv:i=sys.argv.index('--since');since=sys.argv[i+1];del sys.argv[i:i+2]
lst=None
if '--list' in sys.argv:i=sys.argv.index('--list');lst=sys.argv[i+1];del sys.argv[i:i+2];sys.argv[2:2]=['-','-']
apk,ver,out=sys.argv[1:4];ks=sys.argv[4] if len(sys.argv)>4 else os.path.expanduser('~/.android/debug.keystore')
here=os.path.dirname(os.path.abspath(__file__));www=os.environ.get('WWW') or os.path.join(here,'../app/src/main/assets/www');sdk=os.environ.get('ANDROID_HOME','/opt/asdk');bt='' if apk.endswith('.json') else sorted(os.listdir(sdk+'/build-tools'))[-1]
run=lambda *a,**k:subprocess.run(a,check=True,capture_output=True,**k).stdout
code=lambda a:re.search(r"versionCode='(\d+)'",run(f'{sdk}/build-tools/{bt}/aapt2','dump','badging',a).decode()).group(1)
sha=lambda b:hashlib.sha256(b).hexdigest()
if apk.endswith('.json'):J=json.load(open(apk));base,same=J['base'],J['files']
else:
    base=code(apk);assert all(code(a)==base for a in also),'the APKs have not the same code'
    olds=list(map(zipfile.ZipFile,[apk,*also]));same={n[11:]:sha(olds[0].read(n)) for n in olds[0].namelist() if n.startswith('assets/www/') and not n.endswith('/')}
    for z in olds[1:]:N=set(z.namelist());same={n:h for n,h in same.items() if 'assets/www/'+n in N and sha(z.read('assets/www/'+n))==h} # only what all of them have alike
if lst:json.dump({'base':base,'files':same},open(lst,'w'),separators=(',',':'));sys.exit()
files=[]
for d,_,fs in os.walk(www):
    for f in fs:
        p=os.path.join(d,f);n=os.path.relpath(p,www).replace(os.sep,'/');b=open(p,'rb').read()
        if same.get(n)==sha(b):continue
        assert re.fullmatch(r'[A-Za-z0-9_./-]+',n),n
        files.append((n,b))
# the big files of the map go packed closer (tools/pack.mjs, js/unpack.js); map/pk.json tells the game which
pk=[]
for i,(n,b) in enumerate(files):
    if re.fullmatch(r'map/(\w+/)?(h|open|roads|trees|ground)\.bin',n):
        with tempfile.NamedTemporaryFile(suffix='.pk') as t:print(run('node',os.path.join(here,'pack.mjs'),os.path.join(www,n),t.name).decode().strip());files[i]=(n[:-3]+'pk',open(t.name,'rb').read());pk.append(n[4:])
files=[(n,b) for n,b in files if n!='map/pk.json']+([('map/pk.json',json.dumps(pk).encode())] if pk else [])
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
