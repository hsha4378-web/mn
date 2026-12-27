// The level of every plot of Halabja, worked out once with the game's own map code (js/map.js) and kept as the last column of houses.json: on the phone that would take too long.
//   node tools/halabja/levels.mjs [map/halabja folder]
import fs from 'fs';import path from 'path';import{fileURLToPath}from'url';
const W=path.join(path.dirname(fileURLToPath(import.meta.url)),'../../app/src/main/assets/www/'),S=W+'map/sirwan/',K=(process.argv[2]||W+'map/halabja').replace(/\/?$/,'/');
const{makeMap}=await import(W+'js/map.js'),{joinMaps}=await import(W+'js/join.js'),ab=f=>{const b=fs.readFileSync(f);return b.buffer.slice(b.byteOffset,b.byteOffset+b.length)},js=f=>JSON.parse(fs.readFileSync(f));
const meta=js(S+'map.json'),h=new Int16Array(ab(S+'h.bin')),f=(d,n)=>new Float32Array(ab(d+n));for(let j=0;j<512;j++){let v=0;for(let i=0;i<512;i++)h[j*512+i]=v+=h[j*512+i]}
const D=joinMaps({meta,h,cover:new Uint8Array(ab(S+'cover.bin')),roads:f(S,'roads.bin'),rivers:f(S,'rivers.bin')},{meta:js(K+'map.json'),h:ab(K+'h.bin'),cover:ab(K+'cover.bin'),roads:ab(K+'roads.bin'),rivers:ab(K+'rivers.bin')});
const L=js(K+'houses.json').map(q=>q&&q.slice(0,13)),EX=js(K+'houses.json').map(q=>q?q.slice(14):[]);D.houses=L;delete D.meta.city.more;Object.assign(D.meta.city,{gates:[],junc:[],own:[],names:[],places:[],isles:[],stands:[],bumps:[],zip:null,bazaar:null,outer:null,mosque:[],parking:[]});
D.trees=new Int16Array(0);const m=makeMap(D),y=new Array(L.length).fill(null);for(const p of m.plots)y[p.i]=Math.round(p.y*100)/100;
const st=y.filter(v=>v!==null).length;fs.writeFileSync(K+'houses.json',JSON.stringify(L.map((q,i)=>q&&[...q,y[i],...EX[i]])));console.log('levels',st,'of',L.length);
