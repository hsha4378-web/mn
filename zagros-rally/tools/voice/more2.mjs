// The lines of js/words2.js, each read by one voice: node more2.mjs. Writes more2.json (for pack.py … more2) and prints the texts for ElevenLabs.
import fs from'fs';import{fileURLToPath}from'url';
const D=fileURLToPath(new URL('.',import.meta.url)),src=fs.readFileSync(D+'../../app/src/main/assets/www/js/words2.js','utf8');
const{FRIEND:F,HOMEW:H,RIVAL:R,DEBT:B,TRADER:T,COW:C,THIEF:K,WATER:W}=await import('data:text/javascript;base64,'+Buffer.from(src).toString('base64'));
const G={},put=(v,m,...l)=>{for(const x of l)(G[v]=G[v]||[]).push([m,x])};
put('m5','amused',...F.hi,...F.chat,...F.go,...F.there,...F.bye);put('m5','shouting',...F.fast,...F.crash);
put('f2','warmly',...H.mom,...H.momok,...H.eat);put('m4','amused',...H.dad);put('m4','warmly',...H.dadok);
put('m2','amused',...R);put('m3','amused',...B,T[0],T[2]);put('m1','amused',T[1]);
put('m3','warmly',C[0],C[2]);put('m2','amused',C[1],K[1]);put('m4','shouting',K[0]);put('m4','warmly',K[3]);put('m1','angry',K[2]);
put('f1','angry',W[0]);put('f1','warmly',W[2]);put('m3','angry',W[1]);put('m3','warmly',W[3]);
const O=['angry','shouting','amused','warmly'],out=Object.entries(G).map(([v,l])=>({id:'more2_'+v,voices:[v],lines:O.flatMap(m=>l.filter(e=>e[0]===m))}));
fs.writeFileSync(D+'more2.json',JSON.stringify(out).replace(/\{"id"/g,'\n{"id"')+'\n');
let n=0;for(const b of out){let t='',c='';b.lines.forEach(([m,x],i)=>{t+=(i?' [pause] ':'')+(m!==c?`[${m}] `:'')+x;c=m});n+=t.length;console.log(`== ${b.id} ${b.lines.length} lines ${t.length}\n${t}`)}console.log('signs',n);
