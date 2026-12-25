// The owners of the houses: a name for every house (made up, until the player writes one), how well each family knows the player, and what they do when he knocks.
// S.fk {number: {f: friendship -50 … 100, t/g/a/j/s: when he last talked, gave something, was given tea, a job, help}}. h: what main.js lends (see FOLK there).
import {clamp} from './gfx.js';
const MIN=60e3,hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const N1='ئارام ئازاد ئاسۆ ئاکۆ ئاری ئاوات ئەحمەد ئەکرەم ئەنوەر ئومێد باران باوەڕ بەختیار بەرزان بەهمەن بێستوون پشتیوان پێشەوا جەبار جەلال جەمال جەمیل حەسەن حەمە حوسێن خالید خەلیل دارا دلاوەر دلێر دیار دیاری ڕەحیم ڕەشید ڕەفیق ڕزگار ڕێبوار ڕێبین زانا زاهیر ژیار سابیر سالار سامان سەردار سەرکەوت سەلام سەمەد سوارە سۆران سیروان شاخەوان شوان شێرکۆ شێرزاد عوسمان عومەر عەبدوڵڵا عەزیز عەلی غەریب فاتیح فەرەیدوون فوئاد قادر کارزان کاروان کامەران کاوە کەریم کەمال کۆسار گۆران لەتیف مەحموود مەریوان مستەفا موحسین نامیق نەبەز نەوزاد نەریمان نیهاد وریا هاوڕێ هەردی هەڵمەت هەڵۆ هێمن هیوا یاسین یوسف'.split(' ');
const mix=(n,k)=>{let h=Math.imul(n+k*7919,2654435761);h^=h>>>15;h=Math.imul(h,2246822519);h^=h>>>13;return h>>>0};
/* the made-up name of a house: always the same one for the same number */
export function auto(n){const a=mix(n,1)%N1.length,b=(a+1+mix(n,2)%(N1.length-1))%N1.length,t=mix(n,3)%100;return(t<7?'حاجی ':t<16?'مام ':t<21?'مامۆستا ':t<26?'وەستا ':'')+N1[a]+' '+N1[b]}
const L={first:['سڵاو، فەرموو! تۆ کێیت؟','بەخێربێیت، جارێ ناتناسم','فەرموو برام، چیت دەوێت؟'],know:['سڵاو! چۆنی، باشیت؟','ئەها، تۆیت! بەخێربێیت','بەخێربێیتەوە دراوسێ!'],friend:['بەخێربێیت هاوڕێ، دڵم خۆش بوو بە هاتنت!','وەرە ژوورەوە ئازیزم!','ئەوە لە کوێیت؟ بیرت دەکەین!'],mad:['تۆیت؟ دڵم لێت ڕەنجاوە!','لێرە چیت دەوێت؟ بڕۆ!'],
  chat:['سوپاس بۆ خوا، هەموومان باشین','ئەمساڵ هەنار زۆر باشە','باران بباریایە باش بوو','منداڵەکان گەورە بوون، کات زوو دەڕوات','بازاڕ ئەمڕۆ قەرەباڵغە'],told:['ئێستا قسەمان کرد، دواتر وەرەوە'],gift:['دەستت خۆش، پێویست نەبوو!','سوپاس، زۆر بەڕێزیت!'],tea:['فەرموو چایەکی گەرم بخۆرەوە'],sorry:['باشە، لێت خۆش بووم','قەیناکە، با لەبیری بکەین'],nosorry:['نا، هێشتا تووڕەم'],job:['بەڵێ، ئەمەم پێویستە، بۆم بهێنە'],nojob:['ئێستا کارم نییە، سوپاس'],busyjob:['سەرەتا کارەکەی دەستت تەواو بکە'],help:['ئەمە وەربگرە، کاتێک پێت خۆش بوو یارمەتیم بدەرەوە'],nohelp:['ئەم ڕۆژانە دەستم کورتە، ببورە'],bye:['خوات لەگەڵ!','بە خێر بچیت!'],night:['درەنگە، بەیانی وەرەوە']};
export class Folk{
  constructor(h){this.h=h;this.c=null;this.w=0;this.t=0}
  get D(){const S=this.h.S;return S.fk=S.fk||{}}
  f(n){const q=this.D[n];return q?q.f:0}
  get(n){return this.D[n]=this.D[n]||{f:0}}
  add(n,v){const q=this.get(n);q.f=clamp(q.f+v,-50,100)}
  word(n){const f=this.f(n);return f<-9?'لێت ڕەنجاوە':f<8?'هێشتا ناتناسێت':f<35?'دەتناسێت':f<70?'هاوڕێتە':'هاوڕێی نزیکتە'}
  /* those who live round this point hear of it */
  hear(x,z,v,R=45,not=0){const D=this.h.doors,s=new Set();for(let i=-2;i<=2;i++)for(let j=-2;j<=2;j++)for(const h of D.cell(x+i*24,z+j*24))if(h[16]&&h[16]!==not&&!s.has(h)&&hyp(h[0]-x,h[1]-z)<R){s.add(h);this.add(h[16],v)}}
  /* the player did somebody harm (v < 0) or made it good */
  news(v){const m=this.h.me;if(!m||!m.city||Math.abs(v)<.2)return;this.hear(m.x,m.z,v*8,30)}
  /* a job is over: q 0 … 1; the house is read from who it was for */
  work(who,q){const m=/ژمارە ([٠-٩]+)/.exec(who||'');if(!m)return;const n=+m[1].replace(/./g,d=>'٠١٢٣٤٥٦٧٨٩'.indexOf(d)),h=this.h.doors.N.get(n);if(!h)return;this.add(n,q>=.8?14:q>=.5?4:-12);this.hear(h[0],h[1],q>=.8?3:q>=.5?0:-3,40,n)}
  ago(n,k,m){return Date.now()-(this.get(n)[k]||0)>m*MIN}
  /* friends ask for more, and pay better */
  weight(n){return 1+Math.max(0,this.f(n))/14}
  known(){const D=this.D;return Object.keys(D).filter(n=>D[n].f>=20).sort((a,b)=>D[b].f-D[a].f).slice(0,12).map(Number)}
  /* ── at the door ── */
  can(n){return!this.c&&!this.w&&!this.h.busy()&&!!this.h.town.on}
  knock(n){const h=this.h;if(!this.can(n))return h.sfx('no');this.w=1.6;this.n=n;h.sfx('hit',.2);setTimeout(()=>h.sfx('hit',.2),260);setTimeout(()=>h.sfx('hit',.2),520)}
  open(){const h=this.h,n=this.n,m=h.me,H=h.doors.N.get(n),f=this.f(n),q=this.get(n);if(!H||!m.foot||h.busy())return;
    if(h.night()&&f<35)return h.toast('کەس دەرگا ناکاتەوە','شەوە، خەوتوون');if(f<35&&(mix(n,9+Math.floor(Date.now()/(10*MIN)))%100)<14)return h.toast('کەس لە ماڵ نییە','دواتر وەرەوە');
    /* the gate itself, if the tile tells where it is */let g=h.doors.gate(n),b=1e9;h.gates(m,30,(x,z)=>{if(h.doors.front(x,z,3)!==H)return;const d=hyp(x-m.x,z-m.z);if(d<b){b=d;g=[x,z]}});
    const T=h.town,K=['k1','k2','k3','m5','m4','m1','m2','m3'].filter(k=>T.P.t[k]);if(!K.length)return;const a=T.add(K[mix(n,4)%K.length],g[0],h.foot(g[0],g[1]),g[1],Math.atan2(m.x-g[0],m.z-g[1]));if(!a)return h.toast('کەس وەڵام ناداتەوە','');
    h.sfx('door');a.keep=1;a.nm=h.doors.name(n);this.c={n,a,g,t:0,st:'stay',l:0};q.m=(q.m|0)+1;h.soc.take(a,()=>this.act());this.say(f<-9?L.mad:f<8?L.first:f<35?L.know:L.friend);h.doors.hide();h.save()}
  say(l){const c=this.c;if(c)this.h.soc.say(c.a,[(l=pick(l))],3.4)}
  act(){const c=this.c,m=this.h.me,s=this.h.soc;if(!c)return null;const a=c.a;if(c.st==='go'){const q=c.t<9?s.to(a,c.g[0],c.g[1],.4):null;if(!q){this.h.sfx('door');this.gone(1);return null}return q}
    return hyp(m.x-a.w.x,m.z-a.w.z)>2.4&&c.st==='come'?s.to(a,m.x,m.z,1.5):s.stand(a,m.x,m.z,this.f(c.n)<-9?'arms':c.l>0?'talk':'idle',this.dt)}
  gone(drop){const c=this.c;if(!c)return;this.c=null;const T=this.h.town;if(T.L.includes(c.a)){c.a.keep=0;if(drop)T.drop(c.a);else if(c.a.act)this.h.soc.free(c.a)}}
  buttons(){const c=this.c;if(!c||c.st==='go')return null;const n=c.n,f=this.f(n);if(f<-9)return[['g:sorry','داوای لێبوردن'],['g:gift','دیاری · '+this.h.ku(20)],['g:bye','بڕۆ','r']];
    const B=[['g:chat','چۆنی؟'],['g:job','کارت هەیە؟'],['g:gift','دیاری · '+this.h.ku(20)]];if(f>=25)B.push(['g:tea','چایەک']);if(f>=60)B.push(['g:help','یارمەتیم بدە']);B.push(['g:bye','بڕۆ','r']);return B}
  do(k){const c=this.c,h=this.h;if(!c)return;const n=c.n,q=this.get(n),now=Date.now();k=k.slice(2);c.t=0;c.l=3;h.sfx('tap');
    if(k==='chat'){if(this.ago(n,'t',4)){q.t=now;this.up(n,4);this.say(L.chat)}else this.say(L.told)}
    else if(k==='gift'){if(!h.pay(20))return h.sfx('no');const v=this.ago(n,'g',8)?10:2;q.g=now;this.up(n,v);this.say(L.gift)}
    else if(k==='sorry'){if(this.ago(n,'s',2)){q.s=now;if(Math.random()<.65){q.f=Math.max(q.f,-8);this.say(L.sorry)}else this.say(L.nosorry)}else this.say(L.nosorry)}
    else if(k==='tea'){if(this.ago(n,'a',10)){q.a=now;h.heal(.2);this.up(n,2);this.say(L.tea);h.toast('چایەکت خواردەوە','')}else this.say(L.told)}
    else if(k==='help'){if(this.ago(n,'h',40)){q.h=now;h.earn(60);this.add(n,-6);this.say(L.help);h.toast('+'+h.ku(60),h.doors.short(n))}else this.say(L.nohelp)}
    else if(k==='job'){if(h.cr.ask)this.say(L.busyjob);else if(!this.ago(n,'j',6)||h.cr.trust<25)this.say(L.nojob);else{q.j=now;h.cr.order(c.g[0],c.g[1],1+Math.max(0,q.f)/200);h.cr.take();this.say(L.job)}}
    else{this.say(L.bye);c.st='go'}h.save()}
  up(n,v){const a=this.word(n);this.add(n,v);const b=this.word(n);this.h.toast(this.h.doors.short(n)+(a===b?'':': '+b),'هاوڕێیەتی +'+fa(v))}
  /* what somebody in the street says beside the house of a friend, or of one who is cross */
  talk(){const m=this.h.me;let F=0,B=0;for(let i=-1;i<=1;i++)for(let j=-1;j<=1;j++)for(const h of this.h.doors.cell(m.x+i*24,m.z+j*24)){const f=this.f(h[16]);if(f>=35)F=h[16];else if(f<-9)B=h[16]}if(Math.random()<.4)return null;return F?['سڵاو! '+this.h.doors.name(F)+' هەمیشە باسی باشیت دەکات']:B?[this.h.doors.name(B)+' دەڵێت باوەڕت پێ نەکەین']:null}
  update(dt,me){this.dt=dt;const c=this.c;if(this.w>0&&(this.w-=dt)<=0){this.w=0;this.open()}if(!c)return;c.t+=dt;c.l-=dt;const T=this.h.town;if(!T.L.includes(c.a)||c.a.w.st!=='foot'||!c.a.act){this.gone();return}
    if(c.st!=='go'&&(this.h.busy()||!me.foot||hyp(me.x-c.a.w.x,me.z-c.a.w.z)>9||c.t>40)){c.st='go';c.t=0}}
  reset(){this.gone(1);this.w=0}
}
