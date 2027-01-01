/* The model of a thing the owner has added from the control app: one packed file, made there from a GLB (src/coins/www/js/pack.js), read here and in its preview.
   "MTM1", length of the head, head (JSON), then the numbers. Metres, feet on y = 0; a car looks to -z, a house and a person to +z.
   head: {k, box:[min, max], prims:[{w: wheel or -1, m: material, v:[from, count], i:[from, count], l:[from, count] few triangles, b: 2 or 4 bytes}], mats:[{r, m, o, t, s, a}], tex:[[from, length]], wheels:[[x,y,z,r]], solid:[[x0,z0,x1,z1,y0,y1]], fr:[frames, seconds]} */
import * as T from './three.module.min.js';
const bad=()=>{throw Error('model')};
export async function unpack(buf){
  const v=new DataView(buf);if(buf.byteLength<12||v.getUint32(0,true)!==0x314d544d)bad();const n=v.getUint32(4,true);if(n>2e5||8+n>buf.byteLength)bad();const H=JSON.parse(new TextDecoder().decode(new Uint8Array(buf,8,n))),O=8+n;
  const at=(A,o,c)=>{const q=O+o;if(!(o>=0)||q%A.BYTES_PER_ELEMENT||q+c*A.BYTES_PER_ELEMENT>buf.byteLength)bad();return new A(buf,q,c)};
  const[x0,y0,z0,x1,y1,z1]=H.box,S=[(x1-x0)/65535,(y1-y0)/65535,(z1-z0)/65535],N=H.fr?H.fr[0]:1;
  const tex=await Promise.all(H.tex.map(async([o,l])=>{const b=await createImageBitmap(new Blob([at(Uint8Array,o,l)],{type:'image/webp'})),t=new T.Texture(b);t.flipY=false;t.colorSpace=T.SRGBColorSpace;t.wrapS=t.wrapT=T.RepeatWrapping;t.anisotropy=4;t.needsUpdate=true;return t}));
  const u={uMix:{value:0}},mats=H.mats.map(q=>{const m=new T.MeshStandardMaterial({vertexColors:true,roughness:q.r,metalness:q.m,side:q.s?T.DoubleSide:T.FrontSide});if(q.t>=0)m.map=tex[q.t];if(q.a)m.alphaTest=.45;if(q.o<1){m.transparent=true;m.opacity=q.o;m.depthWrite=false}
    if(N>1){m.onBeforeCompile=s=>{s.uniforms.uMix=u.uMix;s.vertexShader='attribute vec3 pB;uniform float uMix;\n'+s.vertexShader.replace('#include <begin_vertex>','vec3 transformed=mix(position,pB,uMix);')};m.customProgramCacheKey=()=>'mtm'}m.userData.keep=1;return m});
  const prims=H.prims.map(q=>{const[o,c]=q.v,F=[];if(!(c>0&&c<3e5)||!mats[q.m])bad();let p=o;for(let f=0;f<N;f++){const P=at(Uint16Array,p,c*3),A=new Float32Array(c*3);for(let i=0;i<c*3;i+=3){A[i]=x0+P[i]*S[0];A[i+1]=y0+P[i+1]*S[1];A[i+2]=z0+P[i+2]*S[2]}F.push(new T.BufferAttribute(A,3));p+=Math.ceil(c*6/4)*4}
    const nr=new T.BufferAttribute(at(Int8Array,p,c*4),4,true);p+=c*4;const uv=new T.BufferAttribute(at(Float32Array,p,c*2),2);p+=c*8;const C4=at(Uint16Array,p,c*4),cl=new T.BufferAttribute(C4,4,true);/* of a car: what every corner is made of (js/skin.js), written in the fourth number */let aR=null;if(H.k==='car'){aR=new T.BufferAttribute(new Uint8Array(c),1);if(H.ro)for(let i=0;i<c;i++){aR.array[i]=Math.round(C4[i*4+3]/4369);C4[i*4+3]=65535}}
    const geo=([a,l])=>{const g=new T.BufferGeometry();g.setAttribute('position',F[0]);g.setAttribute('normal',nr);g.setAttribute('uv',uv);g.setAttribute('color',cl);if(aR)g.setAttribute('aR',aR);if(N>1)g.setAttribute('pB',F[1]);const I=at(q.b===4?Uint32Array:Uint16Array,a,l);for(const e of I)if(e>=c)bad();g.setIndex(new T.BufferAttribute(I,1));g.computeBoundingSphere();if(N>1)g.boundingSphere.radius*=1.3;g.userData.shared=1;return g};
    return{w:q.w,q:H.mats[q.m],cl:C4,aR,m:mats[q.m],F,hi:geo(q.i),lo:geo(q.l)}});
  return{H,prims,mats,tex,u,size:buf.byteLength,
    /* the same model once more, sharing everything; lo: few triangles. body: what stands still, wheels[i]: turning round their own middle */
    make(lo,mt){/* mt: other materials, one for every line of H.mats */const o=new T.Group(),W=H.wheels.map(w=>{const s=new T.Group();s.userData.c=w;return s}),L=[];for(const q of prims){const e=new T.Mesh(lo?q.lo:q.hi,mt?mt[mats.indexOf(q.m)]:q.m);e.castShadow=!(q.m.opacity<1);e.receiveShadow=true;e.userData.keep=1;e.userData.q=q;if(q.m.opacity<1)e.renderOrder=3;L.push(e);if(q.w>=0&&W[q.w]){const c=H.wheels[q.w];e.position.set(-c[0],-c[1],-c[2]);W[q.w].add(e)}else o.add(e)}
      return{o,W,L,lod(l){if(this.l===l)return;this.l=l;for(const e of L)e.geometry=l?e.userData.q.lo:e.userData.q.hi}}},
    /* somebody who moves: t in seconds */
    play(t){if(N<2)return;const f=((t/H.fr[1])%1+1)%1*N,i=Math.floor(f)%N;u.uMix.value=f-Math.floor(f);if(this.i===i)return;this.i=i;for(const q of prims)for(const g of[q.hi,q.lo]){g.setAttribute('position',q.F[i]);g.setAttribute('pB',q.F[(i+1)%N])}},
    free(){for(const q of prims){q.hi.dispose();q.lo.dispose()}for(const m of mats)m.dispose();for(const t of tex){t.dispose();t.image.close&&t.image.close()}}}}
