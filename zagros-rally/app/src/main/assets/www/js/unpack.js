// The big files of the map are packed closer for an update (tools/pack.mjs makes name.pk out of name.bin, tools/update.py puts it into the zip and its name into map/pk.json). Here they become again what they were.
//  1 a grid of steps (h.bin, open.bin): each row against the one above it   2 columns of numbers (roads.bin, trees.bin): each against the one before it, its bytes side by side
//  3 two values of four bits (ground.bin): range coding (rANS), the chances of each value known from its neighbours to the left and above
const wait=()=>new Promise(r=>setTimeout(r,0));
export const PACKS=/(^|\/)(h|open|roads|trees|ground)\.bin$/;
export async function unpack(b){const u=new Uint8Array(b),v=new DataView(b),t=u[0],np=u[1],n=v.getUint32(4,true),w=v.getUint32(8,true);let o=16;
  if(t===1){const N=n*w,a=new Int16Array(N);for(let j=0;j<n;j++)for(let i=0;i<w;i++){const k=j*w+i;let z=0;for(let p=0;p<np;p++)z|=u[o+p*N+k]<<8*p;a[k]=(z>>>1^-(z&1))+(j?a[k-w]:0)}return a.buffer}
  if(t===2){const f=u[2],a=f?new Float32Array(n*w):new Int16Array(n*w);for(let c=0;c<w;c++){const q=u[o++];let s=0;for(let i=0;i<n;i++){let z=0;for(let p=0;p<q;p++)z|=u[o+p*n+i]<<8*p;s+=z>>>1^-(z&1);a[i*w+c]=f?s/1000:s}o+=q*n}return a.buffer}
  const F=new Uint16Array(b.slice(o,o+(256+4096)*32));o+=F.byteLength;const C=new Uint16Array(F.length);for(let c=0;c<4352;c++){let s=0;for(let k=0;k<16;k++){C[c*16+k]=s;s+=F[c*16+k]}}
  const D=new Uint16Array(b.slice(o,o+(u.length-o&~1))),a=new Uint8Array(n*w);let q=0,x=D[q++]*65536;x+=D[q++];
  for(let j=0;j<n;j++){let W=0;for(let i=0;i<w;i++){const k=j*w+i,N=j?a[k-w]:0;let c=((W>>4)*16+(N>>4))*16,s=x&4095,y=0;while(s>=C[c+y]+F[c+y])y++;x=F[c+y]*(x>>>12)+s-C[c+y];if(x<65536)x=x*65536+D[q++];
      c=(256+((W&15)*16+(N&15))*16+y)*16;s=x&4095;let g=0;while(s>=C[c+g]+F[c+g])g++;x=F[c+g]*(x>>>12)+s-C[c+g];if(x<65536)x=x*65536+D[q++];a[k]=W=y<<4|g}
    if(j%16===15)await wait()}
  return a.buffer}
