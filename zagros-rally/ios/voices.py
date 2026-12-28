"""voices.py <snd folder>: the recordings in voice*.bin (Opus, which iPhones before iOS 18.4 do not know) become MP3, place and size in voice*.json follow."""
import json, os, subprocess, sys
from concurrent.futures import ThreadPoolExecutor

D = sys.argv[1]


def mp3(b):
    r = subprocess.run(['ffmpeg', '-v', 'error', '-i', 'pipe:0', '-ac', '1', '-c:a', 'libmp3lame', '-b:a', '48k', '-f', 'mp3', 'pipe:1'],
                       input=b, capture_output=True, check=True)
    return r.stdout


for n in ('voice', 'voice2', 'voice3'):
    table, sound = json.load(open(os.path.join(D, n + '.json'), encoding='utf-8')), open(os.path.join(D, n + '.bin'), 'rb').read()
    places = [e for who in table.values() for e in who.values()]
    with ThreadPoolExecutor() as pool:
        new = list(pool.map(lambda e: mp3(sound[e[0]:e[0] + e[1]]), places))
    at = 0
    for e, b in zip(places, new):
        e[0], e[1] = at, len(b)
        at += len(b)
    open(os.path.join(D, n + '.bin'), 'wb').write(b''.join(new))
    json.dump(table, open(os.path.join(D, n + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    print(n, len(places), at)
