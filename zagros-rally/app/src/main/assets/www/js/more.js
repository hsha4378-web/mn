/* Finer bodies for people that are too big for an update (an update must stay below 15 MB): fetched one after the other from the folder of the updates once the game runs,
   checked against the sum written here, kept on the phone, and put in place of the old ones at once. Until then, or without a net, the old bodies stay. Made by tools/men.py and tools/more.py. */
import {LIST} from './more-list.js';
const DB={db:null,open(){return this.db||(this.db=new Promise((y,n)=>{const r=indexedDB.open('zr-more',1);r.onupgradeneeded=()=>r.result.createObjectStore('f');r.onsuccess=()=>y(r.result);r.onerror=()=>n(r.error)}))},
  async do(w,f){const d=await this.open();return new Promise((y,n)=>{const r=f(d.transaction('f',w?'readwrite':'readonly').objectStore('f'));r.onsuccess=()=>y(r.result);r.onerror=()=>n(r.error)})}};
const FROM='https://raw.githubusercontent.com/hsha4378-web/mn/claude/modest-heisenberg-7rotvf/zagros-rally/updates/more/';
const hex=async b=>[...new Uint8Array(await crypto.subtle.digest('SHA-256',b))].map(v=>v.toString(16).padStart(2,'0')).join(''),open=b=>new Response(new Blob([b]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer();
export const MORE={have:new Set,busy:false,
  /* what is on the phone already, or null */
  async get(k){const q=LIST[k];if(!q)return null;try{const b=await DB.do(0,s=>s.get(q.f));if(!b||b.byteLength!==q.n)return null;const r=await open(b);this.have.add(k);return r}catch(e){return null}},
  async fetch(P,log){if(this.busy||!P.astc)return;this.busy=true;try{const F=new Set(Object.values(LIST).map(q=>q.f));for(const k of await DB.do(0,s=>s.getAllKeys()))if(!F.has(k))await DB.do(1,s=>s.delete(k));
      for(const k in LIST){if(this.have.has(k))continue;const q=LIST[k],r=await fetch(FROM+q.f);if(!r.ok)throw Error(r.status);const b=await r.arrayBuffer();if(b.byteLength!==q.n||await hex(b)!==q.h)throw Error('sum '+k);await DB.do(1,s=>s.put(b,q.f));const a=await open(b);this.have.add(k);P.swap(k,a);log('more '+k);await new Promise(y=>setTimeout(y,1500))}
    }catch(e){log('more '+(e&&e.message||e));/* again in five minutes */setTimeout(()=>this.fetch(P,log),3e5)}this.busy=false}};
