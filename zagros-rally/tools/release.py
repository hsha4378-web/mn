#!/usr/bin/env python3
"""Puts the finished public game at its lasting address (release "my-town" of the repository), in place of the one before.
  release.py <my-town.apk>
Takes only com.mn.mytown signed with the usual key: another signature could not be installed over the app that people have."""
import sys,os,re,json,subprocess,hashlib
R='repos/hsha4378-web/mn/releases';NAME='my-town.apk';CERT='355eabfc244cc006634ca2da1bc302ea396aacfaea0b3744501424ce653f5387'
apk=sys.argv[1];sdk=os.environ.get('ANDROID_HOME','/opt/asdk');bt=sdk+'/build-tools/'+sorted(os.listdir(sdk+'/build-tools'))[-1]
run=lambda *a:subprocess.run(a,check=True,capture_output=True,text=True).stdout
b=run(bt+'/aapt2','dump','badging',apk);ver=re.search(r"versionName='([^']+)'",b).group(1);code=re.search(r"versionCode='(\d+)'",b).group(1)
assert "name='com.mn.mytown'" in b,'not the public game';assert CERT in run(bt+'/apksigner','verify','--print-certs',apk),'another key'
gh=lambda *a:json.loads(run('gh','api',*a) or 'null')
rel=next((r for r in gh(R+'?per_page=100') if r['tag_name']=='my-town'),None)
f={'name':f'My Town {ver}','body':f'My Town {ver} (Android 8+)'}
args=[x for k,v in f.items() for x in('-f',f'{k}={v}')]
if not rel:rel=gh('-X','POST',R,'-f','tag_name=my-town','-f','target_commitish='+run('git','rev-parse','HEAD').strip(),*args)
# the new one arrives whole under another name before the old one goes
for a in rel['assets']:
    if a['name']!=NAME:run('gh','api','-X','DELETE',f"{R}/assets/{a['id']}")
new=gh('-X','POST',f"https://uploads.github.com/{R}/{rel['id']}/assets?name=new.apk",'-H','Content-Type: application/vnd.android.package-archive','--input',apk)
assert new['state']=='uploaded' and new['size']==os.path.getsize(apk),new
for a in rel['assets']:
    if a['name']==NAME:run('gh','api','-X','DELETE',f"{R}/assets/{a['id']}")
new=gh('-X','PATCH',f"{R}/assets/{new['id']}",'-f','name='+NAME);gh('-X','PATCH',f"{R}/{rel['id']}",*args)
print(ver,code,new['browser_download_url'],new['size'],hashlib.sha256(open(apk,'rb').read()).hexdigest())
