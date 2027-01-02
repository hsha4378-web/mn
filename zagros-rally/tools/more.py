"""Puts the bodies made by tools/men.py where the phones fetch them (updates/more/, js/more-list.js).   python3 tools/more.py <folder with *.bin>"""
import sys,os,gzip,hashlib,json,glob
H=os.path.dirname(os.path.abspath(__file__));O=H+'/../updates/more';os.makedirs(O,exist_ok=True);L={}
for f in sorted(glob.glob(sys.argv[1]+'/*.bin')):
    k=os.path.basename(f)[:-4];b=gzip.compress(open(f,'rb').read(),9,mtime=0);h=hashlib.sha256(b).hexdigest();n=f'{k}-{h[:8]}.gz';open(f'{O}/{n}','wb').write(b);L[k]=dict(f=n,n=len(b),h=h);print(n,len(b))
for f in os.listdir(O):# the files of the version before stay for phones that have not updated yet; older ones go by hand
    if f not in [q['f'] for q in L.values()]:print('old:',f)
open(H+'/../app/src/main/assets/www/js/more-list.js','w').write('/* written by tools/more.py */\nexport const LIST='+json.dumps(L,separators=(',',':'))+';\n')
