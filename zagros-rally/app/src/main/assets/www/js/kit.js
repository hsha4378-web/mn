// The pieces modelled in Blender (tools/blender/kit.py), read from mat/kit.glb: name.0 for close by, name.1 for further away.
import * as T from './three.module.min.js';
export const KIT={};
const AT={POSITION:'position',NORMAL:'normal',_U:'aU',_C:'aC',_X:'aX',_O:'aO'},CT={5120:Int8Array,5121:Uint8Array,5123:Uint16Array,5125:Uint32Array,5126:Float32Array},SZ={SCALAR:1,VEC2:2,VEC3:3,VEC4:4};
export async function loadKit(){if(KIT.win)return;try{const a=await(await fetch('mat/kit.glb')).arrayBuffer(),v=new DataView(a);if(v.getUint32(0,true)!==0x46546C67)return;const n=v.getUint32(12,true),j=JSON.parse(new TextDecoder().decode(new Uint8Array(a,20,n))),B=28+n;
  /* normals are three bytes with one to spare: they go to the card as four */
  const acc=i=>{const q=j.accessors[i],b=j.bufferViews[q.bufferView],w=b.byteStride?b.byteStride/CT[q.componentType].BYTES_PER_ELEMENT:SZ[q.type];return new T.BufferAttribute(new CT[q.componentType](a,B+(b.byteOffset||0)+(q.byteOffset||0),q.count*w),w,!!q.normalized)};
  for(const o of j.nodes){const m=j.meshes[o.mesh].primitives[0],g=new T.BufferGeometry(),[k,l]=o.name.split('.');for(const t in m.attributes)g.setAttribute(AT[t],acc(m.attributes[t]));g.setIndex(acc(m.indices));g.computeBoundingSphere();(KIT[k]||(KIT[k]=[]))[+l]=g}}
  catch(e){console.warn('kit',e)}}
