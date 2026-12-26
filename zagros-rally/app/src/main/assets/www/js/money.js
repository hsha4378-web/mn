// The page «بە پارە»: whatever can be had by waiting, working or walking can be had for money here as well.
// The police, a doctor, a mechanic, farm hands, trust, the anger of a customer, courses for a trade, a gift for the neighbours, cars.
import {CROP,GO} from './farm.js';
import {TRADE} from './career.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const DOC=120,FIX=90,HAND=80,FAST=60,WATER=30,LAND=500,ALMS=150,SORRY=100,GIFT=100,course=l=>150*l;
const DO={[GO.PLOUGH]:['زەوییەکە بکێڵن',HAND],[GO.SOW]:['تۆوەکە بچێنن',HAND],[GO.DRY]:['ئاوی بدەن',WATER],[GO.THIRST]:['ئاوی بدەن',WATER],[GO.GROW]:['خێرا گەورەی بکە',FAST],[GO.GROW2]:['خێرا گەورەی بکە',FAST],[GO.RIPE]:['دروێنەی بکەن',HAND]};
export class Money{
  /* h: S, ku, cr, farm(), law(), folk(), life, me() → {x,z}, dmg(), fix(), cars, open(), pay, toast, sfx, save */
  constructor(h){this.h=h}
  bans(){const b=this.h.cr.C.ban,n=Date.now();return Object.keys(b).filter(k=>b[k]>n)}
  list(){const h=this.h,ku=h.ku,C=h.cr.C,L=[],row=(n,s,...X)=>L.push(['',n,s,X.map(([k,t,c])=>['m:'+k,t+' · '+(c?ku(c):'بەخۆڕایی')]),6]);
    if(h.law().w)row('پۆلیس بەدواتەوەیە','پارە بدە و وازت لێ دەهێنن',['cop','ڕێک بکەوە',h.law().price*2]);
    if(h.life.hp<.97)row('پزیشک','دێت بۆ لات و چارەسەرت دەکات',['doc','بانگی بکە',DOC]);
    if(h.dmg())row('وەستای ئۆتۆمبێل','لە هەر شوێنێک بیت چاکی دەکاتەوە',['fix','چاکی بکەرەوە',FIX]);
    for(const f of h.farm().F||[])if(f.own){const n=f.id==='own'?'کێڵگەکەم':'کێڵگەی دووەمم',st=f.o.st;if(!f.mine){row(n,'هێشتا نەتکڕیوە',['land:'+f.id,'بیکڕە',LAND]);continue}
      if(st===GO.CHOOSE)row(n,'کرێکارەکان تۆوێک دەچێنن',...Object.keys(CROP).map(k=>['sow:'+f.id+':'+k,CROP[k].n,CROP[k].cost+HAND]));else row(n,'کرێکار بگرە بۆ ئەم کارە'+(CROP[f.o.k]?': '+CROP[f.o.k].n:''),['hand:'+f.id,DO[st][0],DO[st][1]])}
    if(C.trust<100)row('دەستپاکی: '+fa(C.trust)+'٪','یارمەتی هەژاران بدە، خەڵک زیاتر متمانەت پێ دەکەن',['alms','+١٠٪',ALMS]);
    const b=this.bans().length;if(b)row('کڕیارە ناڕازییەکان',fa(b)+' کەس بانگت ناکەنەوە',['sorry','ڕازییان بکە',SORRY*b]);
    row('دراوسێکان','دیاری بدە بەو ماڵانەی لە دەوروبەرتن، دەبنە هاوڕێت',['gift','دیاری بدە',GIFT]);
    for(const k in TRADE){const l=h.cr.lv(k);if(l<10)row('خولی '+TRADE[k],'ئێستا پلەی '+fa(l)+'یت',['up:'+k,'پلەی '+fa(l+1),course(l)])}
    if(!h.open())for(const c of h.cars)if(!h.S.own.includes(c.k))row(c.n,c.d,['car:'+c.k,'بیکڕە',c.cost]);
    return L}
  do(k){const h=this.h,C=h.cr.C,[,a,b,c]=k.split(':'),pay=v=>h.pay(v)||(h.sfx('no'),false),ok=(t,s='')=>{h.sfx('check');h.toast(t,s);h.save()},f=b&&h.farm().get(b);
    if(a==='cop'){const L=h.law();if(L.w&&pay(L.price*2)){L.clear();ok('پۆلیس وازیان لێ هێنایت')}}
    else if(a==='doc'){if(h.life.hp<.97&&pay(DOC)){h.life.heal(1);h.life.body=0;ok('پزیشکەکە چارەسەری کردیت')}}
    else if(a==='fix'){if(h.dmg()&&pay(FIX)){h.fix();ok('ئۆتۆمبێلەکەت چاک کرایەوە')}}
    else if(a==='land'){if(f&&f.own&&!f.mine&&pay(LAND)){f.o.b=1;f.hide();ok('پیرۆزە! کێڵگەکەت کڕی')}}
    else if(a==='sow'){if(f&&f.mine&&f.o.st===GO.CHOOSE&&CROP[c]&&pay(CROP[c].cost+HAND)){f.o.k=c;f.step(GO.DRY);ok(CROP[c].n+' چێنرا','ئێستا ئاوی دەوێت')}}
    else if(a==='hand'){if(!f||!f.mine||!DO[f.o.st]||!pay(DO[f.o.st][1]))return;const o=f.o,s=o.st;if(s===GO.DRY||s===GO.THIRST){f.pour=0;o.t=Date.now();f.step(s===GO.DRY?GO.GROW:GO.GROW2);f.wet=1;ok('زەوییەکە ئاودرا')}else if(s===GO.GROW||s===GO.GROW2){o.t=1;ok('بەرهەمەکە گەورە بوو')}else{h.farm().done(f);h.save()}}
    else if(a==='alms'){if(C.trust<100&&pay(ALMS)){C.trust=Math.min(100,C.trust+10);ok('دەستت خۆش بێت','دەستپاکی '+fa(C.trust)+'٪')}}
    else if(a==='sorry'){const B=this.bans();if(B.length&&pay(SORRY*B.length)){for(const i of B)delete C.ban[i];ok('هەموویان ڕازی بوون','دەتوانیت دووبارە کاریان بۆ بکەیت')}}
    else if(a==='gift'){if(pay(GIFT)){const m=h.me();h.folk().hear(m.x,m.z,25,60);ok('دیارییەکانت گەیشتن','دراوسێکان دڵیان پێت خۆشە')}}
    else if(a==='up'){const l=h.cr.lv(b);if(TRADE[b]&&l<10&&pay(course(l))){h.cr.xp(b,30*l*(l+1)-(C.xp[b]||0));h.save()}}
    else if(a==='car'){const q=h.cars.find(q=>q.k===b);if(q&&!h.S.own.includes(b)&&pay(q.cost)){h.S.own.push(b);ok('پیرۆزە! '+q.n+' هی تۆیە','لە لۆبی هەڵیبژێرە')}}}
}
