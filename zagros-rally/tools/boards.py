# Packs the picture painted by boards.mjs: ASTC 6x6 with all its smaller sizes (mat/boards.bin) and a small copy for devices without ASTC (mat/boards.webp).
#   python3 tools/boards.py <painted.png> <www/mat>     needs Pillow, numpy, astc_encoder_py
import sys,json,struct,numpy as np
from concurrent.futures import ProcessPoolExecutor
from PIL import Image
Image.MAX_IMAGE_PIXELS=None
lin=lambda c:np.where(c<=.04045,c/12.92,((c+.055)/1.055)**2.4);srgb=lambda c:np.where(c<=.0031308,c*12.92,1.055*np.maximum(c,1e-9)**(1/2.4)-.055)
def enc(d):
    from astc_encoder import ASTCConfig,ASTCContext,ASTCImage,ASTCProfile,ASTCSwizzle,ASTCType
    h,w=d.shape[:2];return ASTCContext(ASTCConfig(ASTCProfile.LDR_SRGB,6,6,1,85)).compress(ASTCImage(ASTCType.U8,w,h,1,d.tobytes()),ASTCSwizzle.from_str('RGBA'))
if __name__=='__main__':
    a=np.asarray(Image.open(sys.argv[1]).convert('RGB'),np.float32)[::-1]/255;q=lin(a);q=(q[::2,::2]+q[1::2,::2]+q[::2,1::2]+q[1::2,1::2])/4;M=[]  # painted at twice the size; upside down, so that v goes up
    while 1:
        h,w=q.shape[:2];d=np.full((h,w,4),255,np.uint8);s=srgb(np.clip(q,0,1));d[...,:3]=np.clip(s,0,1)*255+.5;M.append(d)
        if h<=4:break
        q=(q[::2,::2]+q[1::2,::2]+q[::2,1::2]+q[1::2,1::2])/4
    # the largest size in strips of whole blocks
    H=M[0].shape[0];S=6*86;J=[M[0][y:y+S] for y in range(0,H,S)]+M[1:]
    with ProcessPoolExecutor(4) as ex:E=list(ex.map(enc,J))
    n=len(range(0,H,S));B=[b''.join(E[:n])]+E[n:];h=json.dumps(dict(w=M[0].shape[1],h=H,levels=len(M),block=6)).encode();h+=b' '*(-len(h)%4)
    for m,b in zip(M,B):assert len(b)==-(-m.shape[0]//6)*-(-m.shape[1]//6)*16
    open(sys.argv[2]+'/boards.bin','wb').write(struct.pack('<I',len(h))+h+b''.join(B));Image.fromarray(M[1][::-1,:,:3]).save(sys.argv[2]+'/boards.webp',quality=84,method=6);print(len(M),'sizes',sum(map(len,B))//1024,'KB')
