#!/usr/bin/env python3
"""The same as publish.py for the owner's control app (src/coins): updates/control/<zip> and latest.txt, to be committed and pushed.
  publish_control.py <base.apk> <version> [keystore]"""
import sys,os,re,glob,shutil,subprocess,tempfile,zipfile
apk,ver=sys.argv[1:3];here=os.path.dirname(os.path.abspath(__file__));app=os.path.join(here,'../app/src');d=os.path.join(here,'../updates/control');os.makedirs(d,exist_ok=True)
assert f"VER='{ver}'" in open(app+'/coins/www/index.html').read(),'the page has another version'
name=f'control-update-{ver}.zip';out=os.path.join(d,name)
with tempfile.TemporaryDirectory() as t:
    w=t+'/www';shutil.copytree(app+'/coins/www',w);m=app+'/main/assets/www/'
    # as in app/build.gradle.kts
    for p in['js/cloud.js','js/bank.js','js/model.js','js/three.module.min.js','js/three-LICENSE.txt','cloud.json','fonts/marhey-700.ttf',*(os.path.relpath(f,m)for f in glob.glob(m+'fonts/vazirmatn-*.ttf'))]:os.makedirs(os.path.dirname(w+'/'+p),exist_ok=True);shutil.copy(m+p,w+'/'+p)
    subprocess.run([sys.executable,os.path.join(here,'update.py'),apk,ver,out,*sys.argv[3:]],check=True,env={**os.environ,'WWW':w})
z=zipfile.ZipFile(out)
if 'www/cloud.json' in z.namelist():os.remove(out);sys.exit('not for a public place: cloud.json')
base=re.search(r'^base (\d+)$',z.read('update.txt').decode(),re.M).group(1)
open(d+'/latest.txt','w').write(f'version {ver}\nbase {base}\nsize {os.path.getsize(out)}\nfile {name}\n')
for f in sorted(glob.glob(d+'/*.zip'),key=os.path.getmtime)[:-2]:os.remove(f)
print(open(d+'/latest.txt').read())
