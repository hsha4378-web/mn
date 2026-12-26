// The lines of js/words.js, each read by one voice: node more.mjs. Writes more.json (for pack.py … more) and prints the texts for ElevenLabs.
import fs from'fs';import{fileURLToPath}from'url';
const D=fileURLToPath(new URL('.',import.meta.url)),src=fs.readFileSync(D+'../../app/src/main/assets/www/js/words.js','utf8').split('import {JOKES')[0];
const{CUST:C,TEAS:T,SKY:S,TALE,PLUS:P,PLUSW:W}=await import('data:text/javascript;base64,'+Buffer.from(src).toString('base64'));
const V=['m1','m2','m3','m4','m5'],G=Object.fromEntries([...V,'f1'].map(v=>[v,[]]));let i=0;
const put=(m,l)=>{for(const x of l)G[V[i++%5]].push([m,x])};
put('angry',[...P.near,...P.come,...P.hit,...P.car,...P.no]);put('shouting',[...P.row,...P.bully,...P.bullyon,...P.ouch,...P.back,...P.thief,...P.bazaar]);put('amused',[...P.crowd,...P.mid,...P.away,...P.chat,...C.ask,...C.haggle,...C.no,...S.rain,...S.snow,...S.heat,...S.fall,...S.cut]);put('warmly',[...C.ok,...P.ok,...P.hello,...T.chat,...T.keep]);
for(const l of Object.values(W))for(const x of l)G.f1.push(['amused',x]);
/* the story: who plays whom */[['m3',0],['m1',1],['f1',2],['m2',3],['m5',4],['m4',5],['m3',6]].forEach(([v,n])=>G[v].push(['warmly',TALE[n]]));
const O=['angry','shouting','amused','warmly'],out=Object.entries(G).map(([v,l])=>({id:'more_'+v,voices:[v],lines:O.flatMap(m=>l.filter(e=>e[0]===m))}));
fs.writeFileSync(D+'more.json',JSON.stringify(out).replace(/\{"id"/g,'\n{"id"')+'\n');
let n=0;for(const b of out){let t='',c='';b.lines.forEach(([m,x],i)=>{t+=(i?' [pause] ':'')+(m!==c?`[${m}] `:'')+x;c=m});n+=t.length;console.log(`== ${b.id} ${b.lines.length} lines ${t.length}\n${t}`)}console.log('signs',n);
