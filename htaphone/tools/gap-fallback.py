#!/usr/bin/env python3
"""flex `gap` لە WebView ی کۆن (< Chrome 84) کار ناکات. ئەمە css/nogap.css لە app.css دروست دەکات.
دوای گۆڕینی app.css: python3 tools/gap-fallback.py"""
import re, pathlib
css = pathlib.Path(__file__).resolve().parent.parent / 'app/src/main/assets/css'
src = re.sub(r'/\*.*?\*/', '', (css / 'app.css').read_text(), flags=re.S)
src = re.sub(r'@(media|keyframes|font-face)[^{]*\{(?:[^{}]*\{[^{}]*\})*[^{}]*\}', '', src)
out = ['/* دروستکراوە بە tools/gap-fallback.py — دەستکاری مەکە */']
for sel, body in re.findall(r'([^{}]+)\{([^{}]*)\}', src):
    g = re.search(r'(?<![-\w])gap:([^;]+)', body)
    if not g or 'grid' in body or not re.search(r'flex', body): continue
    v = g[1].split()[-1]
    if v == '0': continue
    def r(suffix, decl): out.append(','.join('.nogap ' + s.strip() + suffix for s in sel.split(',')) + '{' + decl + '}')
    if 'column' in body: r('>*+*', f'margin-top:{v}')
    elif 'wrap' in body.replace('white-space:nowrap', ''): r('>*', f'margin-inline-end:{v};margin-bottom:{v}')
    else:
        r('>*+*', f'margin-inline-start:{v}')
        # ئایکۆن + دەقی ڕووت: دەق توخم نییە، بۆیە بۆشایی دەدرێتە ئایکۆنەکە
        r('>svg:first-child:last-child', f'margin-inline-end:{v}')
out += ['.nogap .pl:before{margin-inline-end:6px}', '.nogap .bt.ib>svg,.nogap .ib>svg{margin:0!important}']
(css / 'nogap.css').write_text('\n'.join(out) + '\n')
print(len(out), 'rules')
