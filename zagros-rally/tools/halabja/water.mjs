// After water.py: the springs' basins stand on the ground as the game draws it (js/map.js). Writes their level into map.json.
//   node tools/halabja/water.mjs
import fs from 'fs';import path from 'path';import{fileURLToPath}from'url';
const W=path.join(path.dirname(fileURLToPath(import.meta.url)),'../../app/src/main/assets/www/'),S=W+'map/sirwan/',K=W+'map/halabja/';
const{makeMap}=await import(W+'js/map.js'),{joinMaps}=await import(W+'js/join.js'),ab=f=>{const b=fs.readFileSync(f);return b.buffer.slice(b.byteOffset,b.byteOffset+b.length)},js=f=>JSON.parse(fs.readFileSync(f));
const meta=js(S+'map.json'),h=new Int16Array(ab(S+'h.bin')),f=(d,n)=>new Float32Array(ab(d+n));for(let j=0;j<512;j++){let v=0;for(let i=0;i<512;i++)h[j*512+i]=v+=h[j*512+i]}
const J=js(K+'map.json'),D=joinMaps({meta,h,cover:new Uint8Array(ab(S+'cover.bin')),roads:f(S,'roads.bin'),rivers:f(S,'rivers.bin')},{meta:js(K+'map.json'),h:ab(K+'h.bin'),cover:ab(K+'cover.bin'),roads:ab(K+'roads.bin'),rivers:ab(K+'rivers.bin')});
D.houses=[];delete D.meta.city.more;Object.assign(D.meta.city,{gates:[],junc:[],own:[],names:[],places:[],isles:[],stands:[],bumps:[],zip:null,bazaar:null,outer:null,mosque:[],parking:[]});D.trees=new Int16Array(0);
const m=makeMap(D);for(const l of J.lakes.slice(J.w0[1])){const y=l.r.map(p=>m.ground(...p)),c=l.r.reduce((a,p)=>[a[0]+p[0]/12,a[1]+p[1]/12],[0,0]);l.h=Math.round((Math.max(...y,m.ground(...c))+.12)*100)/100;console.log('basin',c.map(Math.round),'ground',Math.min(...y).toFixed(2),Math.max(...y).toFixed(2),'->',l.h)}
fs.writeFileSync(K+'map.json',JSON.stringify(J));
if(process.argv[2]){const[x,z]=process.argv.slice(2).map(Number);for(let j=-60;j<=60;j+=12)console.log(Array.from({length:11},(_,i)=>m.ground(x-60+i*12,z+j).toFixed(0).padStart(4)).join(' '))}
