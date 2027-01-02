// No house on the bank of soil under the highway or on the ramps that climb up to it: what still stands there is taken out of houses.json (the numbers of the others stay). Run after levels.mjs.
//   node tools/sadiq/clearbank.mjs
import fs from 'fs';
const W=new URL('../../app/src/main/assets/www/',import.meta.url).pathname,js=f=>JSON.parse(fs.readFileSync(W+'map/'+f)),ab=f=>{const b=fs.readFileSync(W+'map/'+f);return b.buffer.slice(b.byteOffset,b.byteOffset+b.length)};
const{makeMap}=await import(W+'js/map.js'),{joinMaps}=await import(W+'js/join.js'),meta=js('sirwan/map.json'),h=new Int16Array(ab('sirwan/h.bin'));for(let j=0;j<512;j++){let v=0;for(let i=0;i<512;i++)h[j*512+i]=v+=h[j*512+i]}
const nx=d=>({meta:js(d+'map.json'),h:ab(d+'h.bin'),cover:ab(d+'cover.bin'),roads:ab(d+'roads.bin'),rivers:ab(d+'rivers.bin')}),o=js('open.json'),oh=new Int16Array(ab('open.bin'));for(let j=0;j<640;j++){let v=0;for(let i=0;i<640;i++)oh[j*640+i]=v+=oh[j*640+i]}
const D=joinMaps(joinMaps(joinMaps({meta,h,cover:new Uint8Array(ab('sirwan/cover.bin')),roads:new Float32Array(ab('sirwan/roads.bin')),rivers:new Float32Array(ab('sirwan/rivers.bin'))},nx('halabja/')),nx('khurmal/')),{...nx('sadiq/'),open:{...o,h:oh}});
D.houses=[];D.trees=new Int16Array(0);delete D.meta.city.more;Object.assign(D.meta.city,{gates:[],junc:[],own:[],names:[],places:[],isles:[],stands:[],bumps:[],zip:null,bazaar:null,outer:null,mosque:[],parking:[]});const m=makeMap(D);
/* where the picture shows open ground round a junction: x, z, metres */const OPEN=[[-3900,-8520,230]];
for(const t of['khurmal/','sadiq/']){const H=js(t+'houses.json');let n=0;H.forEach((h,i)=>{if(!h)return;if(OPEN.some(q=>Math.hypot(h[0]-q[0],h[1]-q[1])<q[2])){H[i]=null;n++;return}const r=Math.min(h[5],h[6])/2;for(const[a,b]of[[0,0],[r,0],[-r,0],[0,r],[0,-r]]){m.ground(h[0]+a,h[1]+b);if(m.G.bk>.04){H[i]=null;n++;return}}});if(n)fs.writeFileSync(W+'map/'+t+'houses.json',JSON.stringify(H));console.log(t,'taken out',n)}
