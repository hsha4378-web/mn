#!/usr/bin/env python3
"""Makes an update that reaches every phone by itself: updates/<zip> and updates/latest.txt, to be committed and pushed.
  publish.py <base.apk> <version> [keystore] [--also <a later full APK with the same versionCode>]
Everything since the APK is in the zip, because a phone may have missed the ones before. The place is public: refuses files that must not be.
The update before stays beside it for phones that still read the old latest.txt."""
import sys,os,re,glob,subprocess,zipfile
APP='https://github.com/hsha4378-web/mn/raw/claude/modest-heisenberg-7rotvf/zagros-rally/download/my-town.apk' # tools/release.py puts it there
apk,ver=sys.argv[1:3];here=os.path.dirname(os.path.abspath(__file__));d=os.path.join(here,'../updates');os.makedirs(d,exist_ok=True)
main=open(os.path.join(here,'../app/src/main/assets/www/js/main.js')).read();assert f"VER='{ver}'" in main,'main.js has another version'
name=f'drive-kurdistan-update-{ver}.zip';out=os.path.join(d,name)
last=os.path.join(d,'latest.txt');before=re.search(r'^file (.+)$',open(last).read(),re.M) if os.path.exists(last) else None
subprocess.run([sys.executable,os.path.join(here,'update.py'),apk,ver,out,*sys.argv[3:]],check=True)
z=zipfile.ZipFile(out);secret={'www/cloud.json','www/mat/saman.webp'}&set(z.namelist())
if secret:os.remove(out);sys.exit(f'not for a public place: {secret}')
base=re.search(r'^base (\d+)$',z.read('update.txt').decode(),re.M).group(1);size=os.path.getsize(out)
open(last,'w').write(f'version {ver}\nbase {base}\nsize {size}\nfile {name}\napk {APP}\n')
ios=os.path.join(d,'latest-ios.txt') # an update for iPhones alone (ios/Update.swift) is over with the next one for all
if os.path.exists(ios):os.remove(ios)
for f in glob.glob(d+'/*.zip'):
    if os.path.basename(f) not in(name,before and before.group(1)):os.remove(f)
print(open(last).read())
