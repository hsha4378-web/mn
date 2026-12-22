// fewer triangles for people seen from afar.   node lod.mjs <in.bin> <out.bin> <path of meshoptimizer> target error [target error ...]
// in: u32 nv, u32 ni, f32 pos[3nv], f32 attr[8nv] (normal 3, uv 2, spare 3), u32 idx[ni] → out: per target u32 ni, u32 idx[ni]
import fs from 'fs';import {pathToFileURL} from 'url';
const [, ,i,o,lib,...t]=process.argv,{MeshoptSimplifier:S}=await import(pathToFileURL(lib+'/meshopt_simplifier.js'));await S.ready;
const b=fs.readFileSync(i),u=new Uint32Array(b.buffer.slice(b.byteOffset,b.byteOffset+8)),nv=u[0],ni=u[1],at=(q,n,T)=>new T(b.buffer.slice(b.byteOffset+q,b.byteOffset+q+n*4)),P=at(8,nv*3,Float32Array),A=at(8+nv*12,nv*8,Float32Array),I=at(8+nv*44,ni,Uint32Array),L=at(8+nv*44+ni*4,nv,Uint32Array),out=[];
const lock=new Uint8Array(nv).map((_,k)=>L[k]);
for(let k=0;k<t.length;k+=2){const [r,e]=S.simplifyWithAttributes(I,P,3,A,8,[.35,.35,.35,.6,.6,0,0,0],lock,Math.min(ni,t[k]*3),+t[k+1],[]);out.push(Buffer.from(new Uint32Array([r.length]).buffer),Buffer.from(r.buffer,r.byteOffset,r.byteLength));console.log('lod',r.length/3,'error',e.toFixed(4))}
fs.writeFileSync(o,Buffer.concat(out));
