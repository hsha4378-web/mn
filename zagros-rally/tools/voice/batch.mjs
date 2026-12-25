// Shares out every spoken line to the voices: node batch.mjs. Writes batches.json (which lines are read in which order) and prints the texts for ElevenLabs.
// A man's line is read by two of five voices (m1..m5), so that every kind of line exists in every voice; the police have a voice of their own (p), women two (f1, f2).
import fs from'fs';import{fileURLToPath}from'url';
const D=fileURLToPath(new URL('.',import.meta.url)),JS=D+'../../app/src/main/assets/www/js/';
const get=(f,n)=>{const s=fs.readFileSync(JS+f,'utf8'),i=s.search(new RegExp('const '+n+'=[\\[{]'));if(i<0)throw f+' '+n;const e=s.indexOf(';\n',i)<0?s.length:s.indexOf(';\n',i);return Function('return '+s.slice(i+7+n.length,e).split(/;(?=more|ALT|for)/)[0])()};
const {JOKES:J,EXTRA:X,WOMEN:F_}=await import('data:text/javascript;base64,'+fs.readFileSync(JS+'jokes.js').toString('base64'));
const T=get('social.js','T'),L=get('law.js','W'),F=get('fight.js','W'),B=get('jobs.js','SAY'),P=get('porter.js','SAY'),H=get('phone.js','HI'),C=get('career.js','SAY');
const LIT={away:['باشە، باشە، دەڕۆم!','بڕۆ، ترسنۆک!','تۆم لە بیرە! لێم دوور بکەوەرەوە!','جارێکی تر لێرە نەتبینم!'],help:['سڵاو! تایەکەم تەقیوە، یارمەتیم دەدەیت؟']};
const q=(...a)=>a.flatMap(x=>x||[]),MEN=[
['angry',q(T.near,J.near)],['angry',q(T.come,J.come)],['angry',q(T.hit,J.hit)],['angry',q(L.car,J.hitcar)],['angry',q(L.own,J.hitown)],['angry',J.car],['angry',q(T.no,J.no)],['angry',q(T.nopay,LIT.away)],
['shouting',q(L.bully,J.bully)],['shouting',J.bullyon],['shouting',J.strike],['shouting',q(L.row,J.row)],['shouting',q(L.fail,J.fail)],['shouting',q(L.thief,J.thief)],['shouting',q(L.run,J.run)],['shouting',q(F.ouch,J.ouch)],['shouting',q(F.back,J.back)],['shouting',X.bazaar],
['amused',q(T.crowd,J.crowd)],['amused',q(T.mid,J.mid)],['amused',q(T.away,J.away)],['amused',q(T.lost,J.lost)],['amused',q(T.bad)],['amused',X.chat],
['warmly',q(T.ok,J.ok)],['warmly',q(T.paid,J.paid)],['warmly',q(L.peace,J.peace)],['warmly',q(L.mine,J.mine)],['warmly',q(L.got,J.got)],['warmly',q(L.sur,J.sur)],['warmly',q(T.hello,X.hello)],['warmly',q(T.hail,X.hail)],['warmly',q(T.soft,X.soft)],['warmly',q(T.bye,X.bye)],['warmly',q(T.in,LIT.help)],['warmly',L.thx],
...Object.entries(B).map(e=>['warmly',e[1]]),...Object.values(P).map(l=>['warmly',l]),...H.map(l=>['warmly',l]),...C.map(l=>['warmly',l[1]])];
const cl=s=>s.trim(),MOOD=['angry','shouting','amused','warmly'],G=[[],[],[],[],[]],seen=new Set();let o=0;
for(const[m,l]of MEN){let i=o++;for(const x of l.map(cl)){if(seen.has(x))continue;seen.add(x);G[i++%5].push([m,x])}}
const PAIR=[['m1','m2'],['m3','m4'],['m5','m1'],['m2','m3'],['m4','m5']],out=[];
G.forEach((g,i)=>out.push({id:'g'+(i+1),voices:PAIR[i],lines:MOOD.flatMap(m=>g.filter(e=>e[0]===m))}));
const pol=[...new Set(q(L.stop,X.stop,L.talk,X.talk,L.arr,X.arr,L.take,X.take,L.warn,X.warn,L.hands,X.hands,F.cop,['باشە. جارێکی تر ئاگات لە خۆت بێت']))];out.push({id:'police',voices:['p'],lines:pol.map(x=>['firmly',x])});
const wm={near:'angry',come:'angry',hit:'angry',car:'angry',no:'angry',mid:'angry',away:'angry',crowd:'amused',bad:'amused',chat:'amused'},W=[],ws=new Set(),put=(m,l)=>{for(const x of l.map(cl))if(!ws.has(x)){ws.add(x);W.push([m,x])}};
for(const k in F_)put(wm[k]||'warmly',F_[k]);put('angry',q(T.nopay,L.thief));for(const l of[T.in,L.thx,L.mine,...Object.values(B),P.ask,P.bye,P.got])put('warmly',l);
out.push({id:'women',voices:['f1','f2'],lines:MOOD.flatMap(m=>W.filter(e=>e[0]===m))});
/* said by few: one voice is enough */out.push({id:'few',voices:['m3'],lines:[['warmly','سڵاو، چاوەڕێت بووم'],['warmly','بیستم کارێکی جوانت کردووە، دەستت خۆش!'],['warmly','هەموو باسی کارەکەت دەکەن!'],['amused','ئەوە ئەو کەسەیە کارەکەی بە نیوەچڵی جێهێشت']]});
fs.writeFileSync(D+'batches.json',JSON.stringify(out,null,0).replace(/\{"id"/g,'\n{"id"')+'\n');
let n=0;for(const b of out){let t='',c='';b.lines.forEach(([m,x],i)=>{t+=(i?' [pause] ':'')+(m!==c?`[${m}] `:'')+x;c=m});n+=t.length*b.voices.length;console.log(`== ${b.id} ${b.lines.length} lines ${t.length}\n${t}`)}console.log('signs',n)
