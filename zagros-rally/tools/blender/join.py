"""python join.py arms.bin part.bin …   one file for the game; its head says where everything is"""
import sys,json,struct
h={};B=bytearray()
for f in sys.argv[2:]:
    b=open(f,'rb').read();n=struct.unpack('<I',b[:4])[0];q=json.loads(b[4:4+n]);o=len(B);B+=b[4+n:];B+=b'\0'*(-len(B)%4)
    for k,v in q.items():
        for g in v['g'].values():g[0]+=o;g[2]+=o
        h[k]=v
j=json.dumps(h,separators=(',',':')).encode();j+=b' '*(-len(j)%4);open(sys.argv[1],'wb').write(struct.pack('<I',len(j))+j+B);print(len(B)//1024,'KB')
