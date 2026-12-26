// Those who are close to the player: the family at home, what they wish for and the meal eaten together; and the friend who comes along in the car and talks. Kept in S.fam.
// h: what main.js lends (see FAM there).
import {clamp} from './gfx.js';
import {FRIEND,HOMEW} from './words2.js';
import {Rider,spots} from './rider.js';
import {SKY} from './words.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],ang=a=>Math.atan2(Math.sin(a),Math.cos(a)),PI=Math.PI;
const WISH=[['mom','milk',6,'٦ لیتر شیر'],['mom','egg',8,'٨ هێلکە'],['mom','gran',12,'١٢ کیلۆ هەنار'],['mom','food',1,'خواردنێک لە مارکێت'],['dad','fed',1,'ئالیک بۆ مانگاکان'],['dad','milk',12,'١٢ لیتر شیر بۆ میوانەکان'],['kid','food',1,'شتێکی شیرین لە مارکێت'],['kid','egg',2,'٢ هێلکە بۆ یارییەکەی']],WHO={mom:'دایکم',dad:'باوکم',kid:'خوشکە بچووکەکەم'};
export const MATE='ئارام';
const TO=[['چایخانە',-241.2,-206.9],['باخچەی گشتی',-104,-250],['یاریگای تاتان',-324.3,195.5]];
export class Family{
  constructor(h){this.h=h;this.p=null;this.st=0;this.t=0;this.R_=null;this.nx=rnd(40,80);this.hu=0;this.tb=0}
  get R(){const S=this.h.S;return S.fam=S.fam||{b:50,w:null,wt:Date.now()+9e4,f:30}}
  bond(v){const R=this.R;R.b=clamp(R.b+v,0,100)}
  /* ── at home ── */
  men(){/* round the cloth while eating */return this.tb?[['m4',-.75,0,-.5,PI/2,'floor'],['w3',1.85,0,-.5,-PI/2,'floor'],['g1',.95,0,.55,PI,'floor']]:[['w3',1.5,0,-2.7,PI,'idle'],['m4',-2.75,0,2.55,PI,'floor'],['g1',.7,0,2.3,-2.4,'idle']]}
  make(F,spot){if(this.tb){F.b('#e9e1cc',.55,.004,-.5,1.9,.012,1.3);F.b('#a8433a',.55,.006,-.5,1.7,.012,1.1);F.b('#efe7d4',.55,.008,-.5,1.5,.012,.9);const d=(x,z,r,c)=>{F.b('#f4f1e8',x,.02,z,r*1.9,.03,r*1.9);F.b(c,x,.05,z,r*1.5,.045,r*1.5)};d(.55,-.5,.2,'#e6d9b0');d(.1,-.75,.12,'#7d9a3c');d(.1,-.25,.12,'#b5402c');d(1,-.75,.12,'#8a5a2c');d(1,-.25,.12,'#f3efe2');for(let i=0;i<5;i++)F.b('#d3a566',.42+i*.07,.03+i*.004,-.93,.24,.012,.17);for(const x of[-.2,1.3])F.b('#9cc7dc',x,.02,-.05,.07,.14,.07)}else{spot('mom',1.35,-1.9,.85);spot('dad',-2.75,1.75,.8);spot('kid',.75,1.6,.75)}}
  wish(){const R=this.R,n=Date.now();if(!R.w&&n>R.wt){const i=Math.random()*WISH.length|0;R.w=[i,n+25*6e4];this.h.toast(WHO[WISH[i][0]]+' شتێکی دەوێت',WISH[i][3]);this.h.save()}else if(R.w&&n>R.w[1]){R.w=null;R.wt=n+3*6e4;this.bond(-4)}return R.w?WISH[R.w[0]]:null}
  has(w){const h=this.h;return w[1]==='food'?h.food(1):w[1]==='fed'?h.fed():(h.load()[w[1]]||0)>=w[2]}
  at(k){const w=this.wish(),mine=w&&w[0]===k,L=[];if(mine)L.push(['f:give',w[1]==='fed'?'مانگاکانم تێر کرد':'بیدەرێ · '+w[3]]);L.push(['f:talk:'+k,'قسەی لەگەڵ بکە']);if(k==='mom')L.push(['f:feast','پێکەوە نان بخۆین']);return[mine?WHO[k]+': '+w[3]+(this.has(w)?'':' (هێشتا نییە)'):WHO[k],L]}
  /* the body of one of them in the room */
  body(k){return this.h.man({w3:0,m4:1,g1:2}[{mom:'w3',dad:'m4',kid:'g1'}[k]])}
  feast(){const h=this.h,R=this.R;if(this.tb)return;if(!h.meal()){h.sfx('no');return h.toast('خواردن لە ماڵەوە نەماوە','لای زۆپاکە خواردن بکڕە')}this.tb=1;h.again();h.say(this.body('mom'),HOMEW.eat,WHO.mom);h.rest('floor',.55,.02,-1.45,0,10,()=>this.over(1));}
  over(ok){if(!this.tb)return;this.tb=0;const h=this.h,R=this.R,n=Date.now();if(ok){h.heal(.6);const f=n>(R.et||0);if(f){R.et=n+5*6e4;this.bond(8);h.count('meal',1)}h.sfx('heal');h.toast('نۆشی گیانتان بێت','خێزان: '+fa(R.b)+'٪')}h.again();h.save()}
  row(){const R=this.R,hs=this.h.house(),w=hs&&this.wish(),f=this.p?'لەگەڵتدایە':'لە ماڵەوەیە و چاوەڕێی بانگکردنە';return[...(hs?[['fam','خێزانەکەم','دڵخۆشی '+fa(R.b)+'٪ · '+(w?WHO[w[0]]+': '+w[3]:'ئێستا هیچیان ناوێت'),[],2]]:[]),['',MATE+'ی هاوڕێم','هاوڕێیەتی '+fa(R.f)+'٪ · '+f,this.p?[['f:bye','ماڵئاوایی لێ بکە']]:[['f:call','بانگی بکە']],2]]}
  go(){this.h.home()}
  do(k){const h=this.h,R=this.R,q=k.split(':');
    if(q[1]==='call')this.call();else if(q[1]==='bye')this.bye(1);else if(q[1]==='feast')this.feast();
    else if(q[1]==='talk'){const p=this.body(q[2]);if(q[2]==='kid'){h.toast('«کاکە! ڕۆژێک منیش لێدەخوڕم!»','');h.play(p,'wave')}else h.say(p,HOMEW[q[2]],WHO[q[2]]);if(Date.now()>(R.tk||0)){R.tk=Date.now()+4*6e4;this.bond(2)}}
    else if(q[1]==='give'){const w=this.wish();if(!w)return;if(!this.has(w)){h.sfx('no');return h.toast(w[3],w[1]==='fed'?'بڕۆ گەوڕەکە و ئالیکیان بدەرێ':'هێشتا پێت نییە')}if(w[1]==='food')h.food();else if(w[1]!=='fed')h.use(w[1],w[2]);R.w=null;R.wt=Date.now()+rnd(4,8)*6e4;this.bond(10);h.count('wish',1);const p=this.body(w[0]);if(w[0]==='kid'){h.toast('«تۆ باشترین برای دنیایت!»','خێزان: '+fa(R.b)+'٪');h.play(p,'wave')}else{h.say(p,HOMEW[w[0]+'ok'],WHO[w[0]]);h.bag();h.toast('خێزان: '+fa(R.b)+'٪','خواردنێکیان خستە جانتاکەت')}h.sfx('heal');h.save()}}
  /* a new morning: those who are fond of each other share breakfast */
  morning(){const R=this.R;if(R.b>=60){this.h.meals(2);return'دایکت دوو ژەمی ئامادە کردووە'}return''}
  /* ── the friend ── */
  call(){const h=this.h;if(this.p||this.want)return;if(!h.can()){h.sfx('no');return h.toast(MATE+' ناتوانێت ئێستا بێت','')}this.want=1;h.sfx('tap');h.toast(MATE+' دێت','بوەستە تا دەگات')}
  spawn(me){const h=this.h,q=h.near(me.x,me.z,7);if(!q)return;const p=h.person('m5',q[0],h.foot(...q),q[1],0)||h.person('m1',q[0],h.foot(...q),q[1],0);if(!p)return;this.want=0;this.p=p;p.gait=['walk','jog','run'];this.st='foot';this.t=0;this.ch=14;this.wt=25;h.say(p,FRIEND.hi,MATE)}
  seat(car){const h=this.h,p=this.p,s={...spots(car)};s.hip=[-s.hip[0],s.hip[1],s.hip[2]];const pc=Object.create(car);pc.sp=s;pc.door=null;Object.defineProperty(pc,'helmet',{value:null});const R=this.R_=new Rider(h.P,p);R.sit(pc);R.ride=()=>{for(const q of[-1,1])R.put(q<0?R.L:R.R,s.hip[0]+q*.13,s.hip[1]+.12,s.hip[2]-.42,.9);p.hy=(p.hy||0)*.94;p.hp=0};this.st='ride';this.car=car;p.sa=p.sa||{p,nm:MATE};p.sa.seat=1;this.dm=null;h.sfx('open');setTimeout(()=>h.sfx('close'),350)}
  stand(me){const h=this.h,p=this.p;this.R_.stand();this.R_=null;p.ik=p.mod=p.after=null;p.sa.seat=0;this.car=null;this.st='foot';const q=h.near(me.x,me.z,2.4)||[me.x,me.z];p.x=q[0];p.z=q[1];p.y=h.foot(...q);h.play(p,'idle')}
  bye(say){const h=this.h,p=this.p;this.want=0;if(!p)return;if(say)h.say(p,FRIEND.bye,MATE);if(this.R_)this.stand(this.me);if(this.D){h.endNav(this.D);this.D=null}this.p=null;this.old={p,t:say?6:0,a:rnd(0,6.28)}}
  ok(car){const s=spots(car);return s.k==='car'&&!s.nd}
  ride(dt,me){const h=this.h,p=this.p,R=this.R;if(me.foot||h.car()!==this.car||h.dead()){this.stand(me);return}
    this.t+=dt;this.ch-=dt;this.wt-=dt;const d=h.dmg();if(this.dm!==null&&d>this.dm+.03&&this.ch<13){this.ch=16;h.say(p,FRIEND.crash,MATE)}this.dm=d;if(me.v>27&&!(this.fs>this.t)){this.fs=this.t+45;this.ch=12;h.say(p,FRIEND.fast,MATE)}
    if(!this.D&&this.wt<0&&!h.naved()){this.i=Math.random()*TO.length|0;const T_=TO[this.i];if(hyp(T_[1]-me.x,T_[2]-me.z)>150){this.D=[...T_];if(h.nav(this.D)){h.say(p,[FRIEND.go[this.i]],MATE);this.ch=18}else this.D=null}this.wt=60}
    if(this.D&&hyp(this.D[1]-me.x,this.D[2]-me.z)<24&&me.v<5){h.endNav(this.D);this.D=null;R.f=Math.min(100,R.f+8);const v=20+Math.round(R.f/2);h.earn(v);h.sfx('coin');h.count('mate',1);h.say(p,FRIEND.there,MATE);h.toast(MATE+' دڵی خۆشە','+'+h.ku(v)+' · هاوڕێیەتی '+fa(R.f)+'٪');this.ch=20;this.wt=150;h.save()}
    if(this.ch<0){this.ch=rnd(22,38);h.say(p,h.wet()>.7&&Math.random()<.5?SKY.rain:FRIEND.chat,MATE)}}
  walk(dt,me){const h=this.h,p=this.p,car=me.foot?null:h.car();if(!me.foot){if(me.v>9&&hyp(p.x-me.x,p.z-me.z)>60)return this.bye(0);if(car&&this.ok(car)&&me.v<1.2&&hyp(p.x-me.x,p.z-me.z)<3.4)return this.seat(car)}
    const c=car&&me.v<1.5,s=c?h.door():null,X=(s?s[0]:me.x)-p.x,Z=(s?s[1]:me.z)-p.z,d=hyp(X,Z),near=s?.5:1.9;if(d>32){const q=h.near(me.x,me.z,9);if(q&&me.v<6){p.x=q[0];p.z=q[1];p.y=h.foot(...q)}return}
    if(d>near+(this.mv?0:.8)){this.mv=1;const a=Math.atan2(X,Z);p.yaw+=ang(a-p.yaw)*Math.min(1,dt*8);const v=clamp((d-near)*1.5,1.1,5.2);const o={x:p.x+X/d*v*dt,z:p.z+Z/d*v*dt};h.push(o,p.y);const m=hyp(o.x-p.x,o.z-p.z);this.sk=m<v*dt*.3?(this.sk||0)+dt:0;p.x=o.x;p.z=o.z;p.y+=(h.foot(p.x,p.z)-p.y)*Math.min(1,dt*12);h.walk(p,v);if(this.sk>1.6){this.sk=0;const q=h.near(me.x,me.z,2.6);if(q){p.x=q[0];p.z=q[1];p.y=h.foot(...q)}}}
    else{if(this.mv){this.mv=0;h.play(p,'idle')}p.yaw+=ang(Math.atan2(me.x-p.x,me.z-p.z)-p.yaw)*Math.min(1,dt*3);if((this.ch-=dt)<0){this.ch=rnd(24,40);h.play(p,'talk');h.say(p,FRIEND.chat,MATE);this.tl=4}if(this.tl>0&&(this.tl-=dt)<=0)h.play(p,'idle')}}
  /* after everything has moved: the body in the seat */
  pose(dt){if(this.R_&&this.R_.car)this.R_.update(dt)}
  update(dt,me){this.me=me;const h=this.h;if((this.tk=(this.tk||0)-dt)<0){this.tk=4;if(!h.inside()&&h.house())this.wish()}
    const o=this.old;if(o){o.t-=dt;if(o.t<=0){h.gone(o.p);this.old=null}else if(o.t<4.5){const p=o.p,v=1.3,q={x:p.x+Math.sin(o.a)*v*dt,z:p.z+Math.cos(o.a)*v*dt};h.push(q,p.y);p.yaw+=ang(o.a-p.yaw)*Math.min(1,dt*6);p.x=q.x;p.z=q.z;p.y+=(h.foot(p.x,p.z)-p.y)*Math.min(1,dt*12);h.walk(p,v)}}
    if(this.tb&&!h.sitting()&&h.inside())this.over(0);if(!me.city||h.dead()){if(this.p)this.bye(0);this.want=0;return null}
    if(h.inside()){/* he waits outside */if(this.p)this.p.vis=false;return null}if(this.p&&!this.p.vis)this.p.vis=true;
    if(this.want&&(me.foot||me.v<2)&&!me.fly)this.spawn(me);const p=this.p;if(!p)return null;if(this.st==='ride')this.ride(dt,me);else this.walk(dt,me);return null}
}
