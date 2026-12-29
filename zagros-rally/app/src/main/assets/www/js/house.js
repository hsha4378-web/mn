// Rooms one can walk into: the player's own house, the ward of the hospital, the hall for condolences; and what belongs to them: sleeping, eating, clothes, things for the
// house, the own car before the door, the workers of the camera shop, visits to the sick and to the bereaved.
// A room hangs high above its door, out of sight of the town; its walls and furniture are boxes for js/walk.js. h: what main.js lends (see HM there). The state is kept in S.home.
import {T,clamp} from './gfx.js';
import {ROOMS} from './rooms.js';
import {TEAS} from './words.js';
const UP=260,MIN=60e3,PI=Math.PI,hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0];
const PLACE={sirwan:{home:[-201.05,-714.92],ward:[546,728],hall:[-164.1,-251.4],shop:[-317.3,-280.6],shop2:[-19,-487],market:[-221.5,-108.5],tea:[-241.2,-206.9],mosque:[-27,-158.3]}};
const NAME={home:'ماڵەوە',ward:'نەخۆشخانە',hall:'هۆڵی پرسە'};
const THING={sofa:[300,'قەنەفە',-1.1,1.2,1.9],tv:[250,'تەلەفزیۆن',-4.4,1.2,1.7],rug:[120,'فەرش',-2.7,3,1.3],plant:[60,'گوڵدان',4.4,3.3,1.3],lamp:[80,'گڵۆپی پێدار',-4.4,3.4,1.2]};
const FIT=[['جلی ئاسایی',null,null],['کراسی سپی','#eeeae0','#2b2f38'],['کراسی شین','#2f5f9e','#23262c'],['کراسی سەوز','#3c6b45','#4b4436'],['جلی ڕەش','#1c1d20','#1c1d20'],['کراسی سوور','#a5322a','#33363d'],['جلی خاکی','#a48f66','#8a7650']];
const HIRE=[500,900,1500,2400,3600],EARN=5,CAP=30;
/* boxes of one colour become one mesh */
export class Kit{
  constructor(){this.m=new Map();this.S=[]}
  b(c,x,y,z,w,h,d,solid=0){let q=this.m.get(c);if(!q)this.m.set(c,q=[]);q.push(new T.BoxGeometry(w,h,d).translate(x,y+h/2,z));if(solid)this.S.push([x,z,w/2,d/2,y,y+h])}
  g(c,geo){let q=this.m.get(c);if(!q)this.m.set(c,q=[]);q.push(geo)}
  done(G,flat){for(const[c,L]of this.m){const P=[],N=[],I=[];for(const g of L){const o=P.length/3;for(const v of g.attributes.position.array)P.push(v);for(const v of g.attributes.normal.array)N.push(v);if(g.index)for(const i of g.index.array)I.push(i+o);else for(let i=0;i<g.attributes.position.count;i++)I.push(i+o);g.dispose()}
      const q=new T.BufferGeometry();q.setAttribute('position',new T.Float32BufferAttribute(P,3));q.setAttribute('normal',new T.Float32BufferAttribute(N,3));q.setIndex(I);const e=c[0]==='*',col=e?c.slice(1):c,m=new T.Mesh(q,new T.MeshStandardMaterial({color:col,roughness:.85,...(e?{emissive:col,emissiveIntensity:.9}:flat?{emissive:col,emissiveIntensity:.3}:{})}));m.castShadow=!flat&&!e;m.receiveShadow=true;m.name=c;G.add(m)}}
}
/* flat on the back, the head to the north */
const FLAT=[-Math.SQRT1_2,0,0,Math.SQRT1_2];
export class House{
  constructor(h){this.h=h;this.on=null;this.time=0;this.fade=null;this.sit=null;this.ev=null;this.nx=70;this.P=[]}
  open(map){if(map===this.map)return;this.map=map;this.D=PLACE[map]?{...PLACE[map]}:null;const S=this.h.S,R=S.home=S.home||{};/* R.at: the house the player chose. In the public game nobody has one before that */if(this.D){this.first=this.D.home;if(!R.at&&this.h.pub&&S.fun&&S.fun.house)R.at=S.fun.house.slice();this.D.home=R.at||(this.h.pub?null:this.first)}R.have=R.have||{};R.fit=R.fit|0;R.biz=R.biz|0;R.bt=R.bt||Date.now();R.meal=R.meal??3;this.R=R}
  get has(){return!!(this.D&&this.D.home)}
  choose(at){this.R.at=at;this.D.home=at}
  /* ── the rooms ── */
  build(k){const Q=ROOMS[k],[W,D,H]=k==='home'?[10,8,3]:k==='ward'?[12,8,3.1]:Q?Q.dim:[14,10,3.4],A=new Kit(),F=new Kit(),R=this.R,hv=R.have,wall=k==='home'?'#d9cbb0':k==='ward'?'#dfe9ea':Q?Q.wall:'#e2dccb',trim=k==='ward'?'#7fb0bd':Q?Q.trim:'#7a6248',S=[];
    /* shell: thin solid pieces, never longer than four metres, so that the walker always finds them */
    const nx=Math.ceil(W/3.5),nz=Math.ceil(D/3.5),fl=k==='home'?'#a88f70':k==='ward'?'#b9c4c4':Q?Q.floor:'#8f8371';
    for(let i=0;i<nx;i++)for(let j=0;j<nz;j++){const x=-W/2+(i+.5)*W/nx,z=-D/2+(j+.5)*D/nz;S.push([x,z,W/nx/2,D/nz/2,-.4,0],[x,z,W/nx/2,D/nz/2,H,H+.4])}
    for(let i=0;i<nx;i++)for(const s of[-1,1])S.push([-W/2+(i+.5)*W/nx,s*(D/2+.15),W/nx/2+.1,.15,-.4,H+.4]);for(let j=0;j<nz;j++)for(const s of[-1,1])S.push([s*(W/2+.15),-D/2+(j+.5)*D/nz,.15,D/nz/2+.1,-.4,H+.4]);
    A.b(fl,0,-.1,0,W,.1,D);A.b('#f1eee6',0,H,0,W,.1,D);for(const s of[-1,1]){A.b(wall,0,0,s*(D/2+.05),W+.2,H,.1);A.b(wall,s*(W/2+.05),0,0,.1,H,D);A.b(trim,0,0,s*(D/2-.02),W,k==='ward'?1.1:.12,.04);A.b(trim,s*(W/2-.02),0,0,.04,k==='ward'?1.1:.12,D)}
    if(k!=='mosque')for(let x=-W/2+1;x<W/2;x+=1)A.b(k==='ward'?'#a9b5b5':'#9a8264',x,0,0,.015,.002,D);
    /* the door, windows full of daylight, lamps on the ceiling */
    A.b('#5b3f28',0,0,D/2-.04,1.15,2.2,.08);A.b('#7a5638',0,.06,D/2-.09,.95,2.06,.05);A.b('#d0b060',.36,1,D/2-.13,.05,.05,.08);
    for(const x of k==='home'?[-2.7,2.8]:k==='ward'?[-3,0,3]:Q?Q.win:[-4.5,0,4.5]){A.b('#f7f5ee',x,1.15,-D/2+.02,1.5,1.35,.08);A.b('*#bcd9ee',x,1.23,-D/2+.05,1.34,1.19,.06);A.b('#f7f5ee',x,1.15,-D/2+.07,.06,1.35,.06);if(k==='home'||k==='ward')for(const s of[-1,1])A.b(k==='ward'?'#6fa7b8':'#9c4f3a',x+s*.92,.75,-D/2+.1,.36,1.9,.08)}
    for(let x=-W/2+2;x<W/2;x+=3)A.b('*#fff3d6',x,H-.05,0,1.1,.05,.24);
    const E=[],spot=(id,x,z,r)=>E.push({id,x,z,r}),chair=(x,z,a,c='#7b4a2b')=>{const s=Math.sin(a),q=Math.cos(a);F.b(c,x,.38,z,.46,.07,.46,1);F.b(c,x-s*.21,.42,z-q*.21,Math.abs(q)*.4+.06,.5,Math.abs(s)*.4+.06);for(const i of[-1,1])for(const j of[-1,1])F.b('#3a3a3c',x+i*.19,0,z+j*.19,.04,.4,.04)};
    this.men=[];if(Q)Q.make({F,A,spot,chair,men:this.men,h:this.h});else
    if(k==='home'){
      F.b('#d5d8d6',1.5,1.35,3.93,.5,.62,.1);F.b('#8f9698',1.5,1.45,3.87,.36,.4,.03);spot('mend',1.5,3.1,1);
      F.b('#6b4a30',-3.95,0,-2.75,1.75,.32,2.2,1);F.b('#efe9dc',-3.95,.32,-2.75,1.65,.2,2.1);F.b('#8d2f2b',-3.95,.5,-2.35,1.7,.05,1.35);for(const x of[-4.35,-3.55])F.b('#fbf8f0',x,.52,-3.5,.62,.13,.4);F.b('#5a3d27',-3.95,0,-3.92,1.8,1.05,.1);spot('bed',-3.95,-2.3,2);
      F.b('#6a4b33',-.9,0,-3.65,1.7,2.15,.6,1);F.b('#83603f',-1.32,.08,-3.33,.78,1.98,.04);F.b('#83603f',-.48,.08,-3.33,.78,1.98,.04);for(const x of[-.98,-.82])F.b('#d8c27a',x,1,-3.29,.03,.16,.03);spot('fit',-.9,-3.0,1.3);
      F.b('#c9c4b6',2.6,0,-3.65,3.2,.86,.62,1);F.b('#4a4d50',2.6,.86,-3.65,3.26,.05,.68);F.b('#1e2022',2,.91,-3.65,.6,.03,.5);F.b('#b8bec2',3.3,.9,-3.65,.56,.03,.42);for(let i=0;i<4;i++)F.b('#a99f8a',1.4+i*.8,.1,-3.33,.7,.66,.03);F.b('#e8ebec',4.6,0,-3.6,.72,1.8,.7,1);F.b('#aab0b4',4.3,.9,-3.24,.04,.5,.04);F.g('#b23a2c',new T.CylinderGeometry(.13,.15,.2,16).translate(2,1.04,-3.65));spot('eat',3.6,-3,1.7);
      F.b('#8a6340',3.1,.7,1,1.5,.06,.9,1);for(const i of[-1,1])for(const j of[-1,1])F.b('#6b4a30',3.1+i*.66,0,1+j*.36,.07,.7,.07);chair(3.1,.2,0);chair(3.1,1.8,PI);
      if(hv.rug){F.b('#8c2a26',-2.75,.002,1.3,2.9,.014,2.6);F.b('#d9b46a',-2.75,.004,1.3,2.5,.016,2.2);F.b('#7a2320',-2.75,.006,1.3,2.3,.018,2);F.b('#d9b46a',-2.75,.008,1.3,.9,.02,.8);F.b('#27466b',-2.75,.01,1.3,.7,.022,.6)}
      if(hv.sofa){F.b('#4e6472',-1.1,.1,1.2,.95,.32,2.2,1);F.b('#5b7484',-.72,.4,1.2,.22,.5,2.2);for(const s of[-1,1])F.b('#465a67',-1.1,.1,1.2+s*1.05,.95,.52,.18);for(const s of[-.5,.5])F.b('#c98f3a',-.92,.44,1.2+s,.16,.36,.4)}
      else{F.b('#8c2a26',-1.1,0,1.2,.8,.14,2);F.b('#b5483e',-.72,.1,1.2,.16,.42,2)}
      if(hv.tv){F.b('#4c3524',-4.62,0,1.2,.5,.48,1.7,1);F.b('#141517',-4.7,.56,1.2,.07,.82,1.42);F.b('*#2a4a66',-4.655,.6,1.2,.02,.74,1.34)}
      if(hv.plant){F.g('#b5653a',new T.CylinderGeometry(.24,.17,.4,16).translate(4.4,.2,3.3));for(let i=0;i<9;i++){const a=i*2.4,r=.13+i%3*.07;F.g(i%2?'#3f7a35':'#2f6230',new T.SphereGeometry(.17,8,6).scale(1,1.5,1).translate(4.4+Math.cos(a)*r,.62+i*.07,3.3+Math.sin(a)*r))}}
      if(hv.lamp){F.g('#2a2a2c',new T.CylinderGeometry(.02,.02,1.5,8).translate(-4.4,.75,3.4));F.g('#2a2a2c',new T.CylinderGeometry(.16,.18,.04,16).translate(-4.4,.02,3.4));F.g('*#ffe2a8',new T.CylinderGeometry(.14,.24,.32,18,1).translate(-4.4,1.6,3.4))}
      F.b('#6b4a30',4.95,1.4,1,.05,.8,1.2);F.b('#6f9a5c',4.93,1.46,1,.05,.34,1.08);F.b('#9cc3dd',4.93,1.8,1,.05,.34,1.08);F.b('#c0392b',4.92,1.6,.7,.05,.1,.12);
      spot('rest',-1.95,1.2,1.15);this.men=this.h.fam().men();this.h.fam().make(F,spot);for(const q in THING)if(!hv[q])spot('t_'+q,THING[q][2],THING[q][3],THING[q][4])}
    else if(k==='ward'){for(let i=0;i<4;i++){const x=-4.5+i*3;F.b('#d6dcde',x,.38,-2.75,1,.08,2.1,1);F.b('#ffffff',x,.46,-2.75,.94,.14,2.02);F.b('#fbfdfd',x,.6,-3.5,.6,.1,.36);for(const z of[-3.8,-1.7])F.b('#aeb8bc',x,0,z,.98,z<-3?1.05:.75,.05);if(i%2)F.b('#8fc0cc',x,.6,-2.4,.96,.05,1.3);F.b('#e5e2d8',x+.95,0,-3.5,.46,.62,.42,1);F.g('#c7ced1',new T.CylinderGeometry(.012,.012,1.8,6).translate(x-.75,.9,-3.4));F.b('#dff0f5',x-.75,1.55,-3.4,.13,.22,.06);if(i<3)F.b('#a9ced6',x+1.5,.3,-3.1,.03,1.8,1.6)}
      chair(-3.2,-2.2,-PI/2,'#3e7f91');chair(2.8,-2.2,-PI/2,'#3e7f91');F.b('#cfd6d8',4.6,0,1.6,.7,.95,2,1);F.b('#2a2d30',4.6,.95,1.4,.05,.34,.5);F.b('*#e8483b',5.93,2,1.6,.03,.6,.2);F.b('*#e8483b',5.93,2.2,1.6,.03,.2,.6);
      spot('sick',1.5,-1.4,1.7);
      const b=.73;this.men=[['m4',-4.5,b,-1.85,PI,'lie'],['m2',1.5,b,-1.85,PI,'lie'],['w2',5.3,0,1.6,-PI/2,'idle'],['m3',-3.2,0,-2.2,-PI/2,'sit']]}
    else{F.b('#7d2723',0,.002,.2,9.5,.014,7);F.b('#c9a45e',0,.004,.2,8.9,.016,6.4);F.b('#6d211e',0,.006,.2,8.6,.018,6.1);for(let i=-3;i<=3;i+=2)F.b('#c9a45e',i,.008,.2,.8,.02,.8);
      const add=(x,z,a)=>{chair(x,z,a,'#e6e2d6');return[x,z,a]},L=[];for(let z=-3.4;z<3.2;z+=.95){L.push(add(-6.3,z,PI/2),add(6.3,z,-PI/2))}for(let x=-4.8;x<5;x+=.96)L.push(add(x,-4.3,0));
      F.b('#6b4a30',5.2,0,4.3,1.8,.8,.7,1);F.g('#c08a3a',new T.CylinderGeometry(.17,.2,.5,18).translate(5.6,1.05,4.3));F.g('#c08a3a',new T.SphereGeometry(.17,14,8).translate(5.6,1.32,4.3));for(let i=0;i<8;i++)F.g('#b5562a',new T.CylinderGeometry(.03,.025,.09,10).translate(4.55+i%4*.17,.85,4.15+(i>>2)*.2));for(const x of[-2.4,0,2.4]){F.b('#8a6340',x,.4,-3.1,1.1,.05,.5);F.b('#f4f1e6',x,.45,-3.1,.2,.05,.2);for(const s of[-1,1])F.b('#5f452d',x+s*.45,0,-3.1,.06,.4,.4)}
      this.seat=[-6.3,.4+0,PI/2];let q=L.filter(c=>!(c[0]<-6&&Math.abs(c[1]-.4)<1.2));const men=['m4','k1','m1','k2','m3','k3','m2','m4','m3','k1','m1'],st=Math.max(1,q.length/men.length);men.forEach((m,i)=>{const c=q[Math.floor(i*st)];if(c)this.men.push([m,c[0],0,c[1],c[2],'sit'])});
      this.men.push(['k2',1.5,0,3.9,-PI/2-.5,'idle'],['m1',1.75,0,2.9,-PI/2-.2,'idle']);
      for(const z of[-3.4,-2.45,-1.5,-.55,.4,1.35,2.3])if(Math.abs(z-.4)<.1)this.seat[1]=z;spot('fam',1,3.3,1.5);spot('seat',-5.5,this.seat[1],1.3);spot('tea',4.6,3.4,1.4)}
    spot('door',0,D/2-.6,1);for(const q of[...A.S,...F.S])S.push(q);const G=new T.Group();A.done(G,1);F.done(G);this.E=E;this.W=W;this.Dp=D;this.box=S;return G}
  put(){const o=this.o;this.g=this.build(this.on);this.g.position.set(o[0],o[1],o[2]);this.h.scene.add(this.g);this.solids=this.box.map(q=>[o[0]+q[0],o[2]+q[1],q[2],q[3],1,0,o[1]+q[4],o[1]+q[5]]);this.tv=this.g.children.find(q=>q.name==='*#2a4a66')}
  strip(){const g=this.g;if(!g)return;this.h.scene.remove(g);g.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.dispose()}});this.g=null}
  /* the room is furnished anew: goods have come or gone */
  again(){if(!this.on)return;this.strip();for(const p of this.P)this.h.gone(p);this.P=[];this.put();this.folk()}
  folk(){const o=this.o;this.men.forEach(([k,x,y,z,a,c],i)=>{let p=null;/* one who is not loaded yet is played by another */for(const q of[k,'m1','m2','m3','m4','k1'])if(p=p||this.h.person(q,o[0]+x,o[1]+y,o[2]+z,a))break;if(!p)return;p.tag=i;if(c==='lie'){this.h.play(p,'idle',{t:0,sp:.15});p.q=FLAT}else this.h.play(p,c);p.home=[p.x,p.y,p.z];this.P.push(p)})}
  enter(k){const h=this.h,D=this.D[k],me=this.me;this.back=[me.x,me.z,Math.atan2(D[0]-me.x,D[1]-me.z)];this.veil(NAME[k]||(/^shop/.test(k)?h.shop(k).name():ROOMS[k].n),()=>{this.on=k;this.talk=3;if(k==='home')h.drink();const y=h.ground(...D)+UP;this.o=[D[0],y,D[1]];this.put();this.folk();h.place(D[0],y+.02,D[1]+this.Dp/2-1.1,PI);h.sfx('close');this.st={};if(this.ev&&this.ev.k===k)h.endNav(this.ev.D)})}
  veil(t,f){this.fade={t:0,f,x:t};this.h.veil(t,1)}
  leave(quiet){const h=this.h;if(!this.on)return;const k=this.on;this.on=null;this.sit=null;this.solids=null;this.h.body().lie=null;if(/^shop/.test(k))h.shop(k).quit();if(k==='home')h.fam().over(0);for(const p of this.P)h.gone(p);this.P=[];this.strip();h.light(0);if(!quiet){const b=this.back;h.place(b[0],null,b[1],b[2]+PI);h.sfx('open')}if(this.ev&&this.ev.k===k&&this.st&&this.st.n)this.judge();h.save()}
  /* ── stay: sitting or lying until it is over or the stick is moved. true while it holds the body ── */
  rest(clip,x,y,z,yaw,T_,done){const o=this.o;this.sit={clip,x:o[0]+x,y:o[1]+y,z:o[2]+z,yaw,t:0,T:T_,done,from:[this.me.x,this.me.z]};this.h.play(this.h.body(),clip==='lie'?'idle':clip)}
  hold(dt,mag){const s=this.sit;if(!s)return false;s.t+=dt;const w=this.h.walker();w.x=s.x;w.y=s.y;w.z=s.z;w.yaw=s.yaw;w.v=w.vx=w.vz=w.vy=w.air=w.sy=0;w.show(dt);if(s.t>=s.T||s.t>1&&mag>.3&&!this.h.talking()){this.sit=null;const o=this.o;this.h.place(s.from[0],o?o[1]+.02:null,s.from[1],s.yaw,1);if(s.t>=s.T&&s.done)s.done()}return true}
  /* ── visits ── */
  call(dt){const h=this.h;if(this.ev){const e=this.ev;if((e.t+=dt)>1200&&!this.on){h.endNav(e.D);if(e.on)h.trust(-3);this.ev=null;this.nx=200}return}if(this.on||(this.nx-=dt)>0)return;this.nx=20;if(h.busy())return;this.last=this.last==='ward'?'hall':'ward';this.begin(this.last)}
  begin(k){const h=this.h;this.ev={k,t:0,D:[k==='ward'?'سەردانی نەخۆش':'پرسە',...this.D[k]],on:0};h.sfx('horn',.2);h.toast(k==='ward'?'ناسیاوێکت نەخۆشە':'پرسەیەک هەیە','لە «کارەکانم» بەشی کارەکان ڕێگاکەی دابگرە')}
  judge(){const s=this.st,k=this.on||this.ev.k,q=k==='ward'?.4*!!s.hi+.35*!!s.gift+.25*!!s.talk:.4*!!s.hi+.35*!!s.pray+.15*!!s.tea+.1*!!s.give,n=Math.round(q*8);this.ev=null;this.nx=260+Math.random()*160;this.R.vis=(this.R.vis|0)+1;this.h.trust(n);this.h.toast(q>.7?'سەردانێکی جوان بوو':'سەردانەکەت تەواو بوو','دەستپاکی +'+fa(n))}
  /* ── the shop ── */
  worth(){if(this.h.pub)return 0;const R=this.R;return R.biz?Math.floor(Math.min(CAP,(Date.now()-R.bt)/MIN)*R.biz*EARN*clamp(this.h.trust()/70,.4,1.4)):0}
  shop(){const R=this.R,ku=this.h.ku,L=[],w=this.worth();if(w>=5)L.push(['h:take','داهاتی دوکان · '+ku(w)]);if(R.biz<HIRE.length)L.push(['h:hire',(R.biz?'کرێکاری تر':'کرێکار بگرە')+' · '+ku(HIRE[R.biz])]);return L}
  list(){if(!this.D||!this.R)return[];const R=this.R,ku=this.h.ku,e=this.ev,L=[];if(e)L.push(['visit',e.D[0],e.k==='ward'?'لە نەخۆشخانەیە. خواردنێکی بۆ ببە':'لە هۆڵی شەهید حاجی عەلییە. سەرەخۆشی بکە و فاتیحە بخوێنە',[['h:no','ناتوانم بچم']]]);
    if(!this.has)L.push(['','ماڵەکەم','هێشتا ماڵت نییە. لە بەردەم ماڵێک بوەستە و «بکە بە ماڵم» دابگرە',[]]);else L.push(['house','ماڵەکەم','ژەمی خواردن '+fa(R.meal)+' · سیارە: '+(R.car?this.h.cname(R.car):'نییە'),[]]);if(!this.h.pub)L.push(['biz','کرێکارانی دوکان',R.biz?fa(R.biz)+' کرێکار · '+ku(this.worth())+' کۆبووەتەوە':'کرێکارت نییە',[]]);return L}
  go(id){if(id==='house'&&!this.has)return this.h.toast('هێشتا ماڵت نییە','لە بەردەم ماڵێک بوەستە و «بکە بە ماڵم» دابگرە');const e=this.ev,D=id==='visit'&&e?e.D:id==='house'?['ماڵەوە',...this.D.home]:ROOMS[id]?[/^shop/.test(id)?this.h.shop(id).name():ROOMS[id].n,...this.D[id]]:null;if(D&&this.h.nav(D)){this.aim=D;if(id==='visit')e.on=1}}
  wear(){const f=FIT[this.R.fit]||FIT[0];this.h.tint(f[1],f[2])}
  do(k){const h=this.h,R=this.R,s=this.st||{},me=this.me;k=k.slice(2);if(!R)return;if(k==='no'){if(this.ev){h.endNav(this.ev.D);this.ev=null;this.nx=240}return}if(this.fade)return;/* the way out comes before everything else, in every room and also from a chair */if(k==='out')return this.veil('',()=>this.leave());if(this.sit&&k!=='tv')return;
    if(k==='take'){const w=this.worth();if(!w)return;R.bt=Date.now();h.earn(w);h.sfx('coin');h.toast('داهاتی دوکانەکەت','+'+h.ku(w));h.save()}
    else if(k==='hire'){if(!(R.biz<HIRE.length)||!h.pay(HIRE[R.biz]))return h.sfx('no');const w=this.worth();if(w)h.earn(w);R.biz++;R.bt=Date.now();h.save();h.toast('کرێکارێکی نوێ دەستی پێ کرد','بڕۆ و داهاتەکە کۆبکەرەوە')}
    else if(k==='home'||k==='ward'||k==='hall'||ROOMS[k]&&(!/^shop/.test(k)||h.shop(k).open))this.enter(k);
    else if(ROOMS[this.on])ROOMS[this.on].do(k,this);
    else if(k==='own'){const c=h.car();if(!c||c[1]&&!h.pay(c[1]))return h.sfx('no');if(c[1]&&!h.S.own.includes(c[0]))h.S.own.push(c[0]);R.car=c[0];h.save();h.toast('پیرۆزە! ئەمە سیارەی خۆتە','لە بەردەم ماڵ هەمیشە دەتوانیت بیهێنیت')}
    else if(k==='bring')h.bring(R.car,...this.D.home);
    else if(k==='sleep')this.rest('lie',-3.95,.66,-1.85,PI,2.2,()=>this.veil('خەوت لێکەوت…',()=>{h.heal(1);h.morning();const q=h.fam().morning();h.toast('بەیانیت باش',q||'تەواو پشوویەکت دا')}));
    else if(k==='eat'){if(!h.daily().R.tank){h.sfx('no');return h.toast('ئاو نییە','ناتوانیت چێشت لێ بنێیت')}if(R.meal>0){R.meal--;h.daily().use(4);h.heal(.45);h.sfx('heal');h.toast('نۆشی گیانت بێت','ژەمی ماوە: '+fa(R.meal));h.save()}else h.sfx('no')}
    else if(k==='food'){if(!h.pay(25))return h.sfx('no');R.meal+=3;h.save();h.toast('خواردن کڕدرا','+٣ ژەم')}
    else if(k==='fit'){R.fit=(R.fit+1)%FIT.length;this.wear();h.sfx('tap');h.toast(FIT[R.fit][0]);h.save()}
    else if(k==='tv'){if(h.daily().home){h.sfx('no');return h.toast('کارەبا نییە','مۆلیدەیەک یان کەمێک ئارام بگرە')}this.tvOn=!this.tvOn;h.sfx('tap');if(!this.tvOn&&this.tv)this.tv.material.emissive.set('#2a4a66')}
    else if(k==='sit')this.rest(R.have.sofa?'sit':'floor',-1.15,R.have.sofa?.02:.12,1.2,-PI/2,90,null);
    else if(k.startsWith('t_')){const q=THING[k.slice(2)];if(!q||!h.pay(q[0]))return h.sfx('no');R.have[k.slice(2)]=1;this.again();h.save();h.toast(q[1]+' کڕدرا','ماڵەکەت جوانتر بوو')}
    /* the ward */
    else if(k==='hi'){s.n=s.hi=1;h.hands(this.on==='ward'?'سڵاو و چاکبوونەوەی بۆ دەخوازیت':'سەرەخۆشی دەکەیت',2.2,()=>h.toast(this.on==='ward'?'«سوپاس کە هاتیت، خوا بتپارێزێت»':'«خوا لە هەموو لایەک خۆش بێت، سەرچاوان هاتیت»'))}
    else if(k==='gift'){if(!h.food())return h.sfx('no');s.n=s.gift=1;h.hands('خواردنەکە دادەنێیت',1.6,()=>h.toast('«دەستت خۆش بێت، زەحمەتت کێشا»'))}
    else if(k==='talk'){s.n=s.talk=1;h.hands('لەگەڵیدا قسە دەکەیت',4,()=>h.toast('دڵی خۆش بوو','کاتێک تەواو بوویت، بڕۆ دەرەوە'))}
    /* the hall */
    else if(k==='pray'){const q=this.seat;s.n=1;this.rest('sit',q[0],.02,q[1],q[2],8,()=>{s.pray=1;h.toast('فاتیحەت خوێند','خوا لێی خۆش بێت')})}
    else if(k==='tea'){s.n=s.tea=1;h.heal(.05);h.hands('چایەک دەخۆیتەوە',2.6,()=>h.toast('چای تاڵی پرسە'))}
    else if(k==='give'){if(!h.pay(25))return h.sfx('no');s.n=s.give=1;h.toast('یارمەتیی پرسەت دا','خوا قبووڵی بکات')}}
  /* the way out can be taken from everywhere inside, whatever else is on offer */
  exit(q){if(!this.on||this.fade||this.h.talking())return q;q=q||['',[]];return q[1].some(b=>b[0]==='h:out')?q:[q[0],[...q[1],['h:out','بڕۆ دەرەوە']]]}
  /* the box for the place where the player stands */
  at(){const o=this.o,me=this.me,s=this.st,R=this.R,x=me.x-o[0],z=me.z-o[2],ku=this.h.ku,L=[];let b=null,bd=9;for(const q of this.E){const d=hyp(q.x-x,q.z-z);if(d<q.r+.35&&d/q.r<bd){bd=d/q.r;b=q}}const k=b&&b.id,ev=this.ev&&this.ev.k===this.on;
    if(this.sit)return[this.sit.clip==='lie'?'دەخەویت…':this.on==='hall'?'فاتیحە دەخوێنیت…':'لای چەپ ڕابکێشە و هەستە',this.on==='home'&&this.sit.clip!=='lie'&&R.have.tv?[['h:tv',this.tvOn?'تەلەفزیۆن بکوژێنەوە':'تەلەفزیۆن هەڵبکە']]:[]];
    if(k==='door')return['',[['h:out','بڕۆ دەرەوە']]];if(ROOMS[this.on])return ROOMS[this.on].at(k,this);if(k==='mend')return this.h.daily().at();if(k==='bed')return['',[['h:sleep','بخەوە تا بەیانی']]];if(k==='fit')return['جل: '+FIT[R.fit][0],[['h:fit','جل بگۆڕە']]];
    if(k==='eat')return['ژەمی خواردن: '+fa(R.meal),[...(R.meal?[['h:eat','نان بخۆ']]:[]),['h:food','خواردن بکڕە · '+ku(25)]]];
    if(k==='mom'||k==='dad'||k==='kid')return this.h.fam().at(k);if(k==='rest')return['',[['h:sit','دابنیشە'],...(R.have.tv?[['h:tv',this.tvOn?'تەلەفزیۆن بکوژێنەوە':'تەلەفزیۆن هەڵبکە']]:[])]];
    if(k&&k.startsWith('t_')){const q=THING[k.slice(2)];return['شوێنی '+q[1],[['h:'+k,'بیکڕە · '+ku(q[0])]]]}
    if(this.on==='ward'){if(!ev)return['ئێستا کەس چاوەڕێی سەردان نییە',[]];if(k!=='sick')return['بڕۆ لای نەخۆشەکە',[]];if(!s.hi)L.push(['h:hi','سڵاوی لێ بکە']);if(!s.gift&&this.h.food(1))L.push(['h:gift','خواردنەکەی بدەرێ']);if(s.hi&&!s.talk)L.push(['h:talk','قسەی لەگەڵ بکە']);return[L.length?s.gift||this.h.food(1)?'':'خواردنت پێ نییە (هەفتە بازاڕ)':'سەردانەکە تەواوە، بڕۆ دەرەوە',L]}
    if(this.on==='hall'){if(!ev)return['ئێستا پرسە نییە',[]];if(k==='fam')return[s.hi?'':'خاوەن پرسە',[...(s.hi?[]:[['h:hi','سەرەخۆشی بکە']]),...(s.give?[]:[['h:give','یارمەتی پرسە · '+ku(25)]])]];if(k==='seat'&&!s.pray)return['',[['h:pray','دابنیشە و فاتیحە بخوێنە']]];if(k==='tea'&&!s.tea)return['',[['h:tea','چا بخۆرەوە']]];return[!s.hi?'سەرەتا سەرەخۆشی لە خاوەن پرسە بکە':!s.pray?'بڕۆ بۆ کورسییە چۆڵەکەی لای چەپ':'سەردانەکە تەواوە، بڕۆ دەرەوە',[]]}
    return['',[]]}
  update(dt,me){this.me=me;if(!this.D)return null;const h=this.h,b=h.body();b.lie=this.sit&&this.sit.clip==='lie'?FLAT:null;if(b!==this.bd){this.bd=b;if(this.R.fit)this.wear()}
    const f=this.fade;if(f&&(f.t+=dt)>.26){this.fade=null;h.veil('',0);f.f();return null}if(f)return['',[]];
    if(this.on){/* taken away by something else: a new game, the garage, a hospital bed */if(!me.foot||Math.abs(me.y-this.o[1])>12||hyp(me.x-this.o[0],me.z-this.o[2])>14){this.leave(1);return null}
      if(/^shop/.test(this.on))h.shop().inside(dt,this.o,this.Dp);if(this.on==='tea'&&this.sit&&(this.talk-=dt)<0){this.talk=8+Math.random()*4;const p=pick(this.P.slice(0,5));if(p)h.say(p,TEAS.chat)}
      if(this.tvOn&&h.daily().home){this.tvOn=0;if(this.tv)this.tv.material.emissive.set('#101820')}if(this.tvOn&&this.tv&&(this.tk=(this.tk||0)-dt)<0){this.tk=.5+Math.random()*1.2;this.tv.material.emissive.set(pick(['#3f78b0','#b07a3f','#4f9a58','#a34f7a','#8fa3b8']))}return h.job()?null:this.at()}
    this.call(dt);if(this.aim&&hyp(me.x-this.aim[1],me.z-this.aim[2])<6&&me.foot){h.endNav(this.aim);this.aim=null}
    if(!me.foot||me.fly||me.y>h.ground(me.x,me.z)+2)return null;
    for(const k of['home','ward','hall','shop','shop2','market','tea','mosque']){const D=this.D[k];if(!D||hyp(me.x-D[0],me.z-D[1])>3.4)continue;if(h.wanted())return['پۆلیس بەدواتەوەیە',[]];if(/^shop/.test(k))return h.shop(k).door();if(ROOMS[k])return[ROOMS[k].n,[['h:'+k,'بچۆ ژوورەوە']]];if(k!=='home'){if(this.ev&&this.ev.k===k)return['',[['h:'+k,k==='ward'?'بچۆ لای نەخۆشەکە':'بچۆ ناو پرسەکە']]];return null}
      const c=h.car(),L=[['h:home','بچۆ ژوورەوە']];if(this.R.car)L.push(['h:bring','سیارەکەم بهێنە']);if(c&&c[0]!==this.R.car)L.push(['h:own',h.cname(c[0])+(c[1]?' بکڕە · '+h.ku(c[1]):' لێرە دابنێ')]);return['ماڵی خۆت',L]}
    return null}
}
