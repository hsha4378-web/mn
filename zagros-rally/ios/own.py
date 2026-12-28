#!/usr/bin/env python3
"""own.py <my-town.ipa> <out.ipa> : makes the owner's own app out of the public one, without a Mac. Its result never goes into the repository.
Only the version (x.y.0 -> x.y.00, read by js/ios.js), the name, and the files js/ios.js and mat/saman.webp change; Sideloadly signs the app anew anyway."""
import os, plistlib, re, sys, zipfile

src, out = sys.argv[1:3]
www = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/assets/www')
A = 'Payload/MyTown.app/'
new = {A + 'www/' + n: open(os.path.join(www, n), 'rb').read() for n in ('js/ios.js', 'mat/saman.webp')}
with zipfile.ZipFile(src) as z, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as o:
    for i in z.infolist():
        b = new.pop(i.filename, None)
        if b is None:
            b = z.read(i)
        if i.filename == A + 'Info.plist':
            p = plistlib.loads(b)
            v = p['CFBundleShortVersionString']
            assert re.fullmatch(r'\d+\.\d+\.0', v), v
            p['CFBundleShortVersionString'] = p['CFBundleVersion'] = v + '0'
            p['CFBundleDisplayName'] = p['CFBundleName'] = 'گەڕانی من'
            b = plistlib.dumps(p, fmt=plistlib.FMT_BINARY)
        o.writestr(i, b)  # keeps the rights of the file: the program must stay executable
    for n, b in new.items():
        o.writestr(n, b)
