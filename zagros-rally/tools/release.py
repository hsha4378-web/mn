#!/usr/bin/env python3
"""Puts the finished public game at its lasting address, download/my-town.apk of the working branch (publish.py APP), to be committed and pushed.
  release.py <my-town.apk>
Only when a whole new app is needed: every one stays in the history of the repository. Takes only com.mn.mytown signed with the usual key:
another signature could not be installed over the app that people have."""
import sys,os,re,shutil,subprocess
CERT='355eabfc244cc006634ca2da1bc302ea396aacfaea0b3744501424ce653f5387'
apk=sys.argv[1];sdk=os.environ.get('ANDROID_HOME','/opt/asdk');bt=sdk+'/build-tools/'+sorted(os.listdir(sdk+'/build-tools'))[-1]
run=lambda *a:subprocess.run(a,check=True,capture_output=True,text=True).stdout
b=run(bt+'/aapt2','dump','badging',apk)
assert "name='com.mn.mytown'" in b,'not the public game'
assert CERT in run(bt+'/apksigner','verify','--print-certs',apk),'another key'
assert os.path.getsize(apk)<95e6,'too big for GitHub (100 MB)'
d=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../download');os.makedirs(d,exist_ok=True);shutil.copyfile(apk,d+'/my-town.apk')
print(re.search("versionName='[^']+'",b).group(0),re.search("versionCode='[^']+'",b).group(0))
