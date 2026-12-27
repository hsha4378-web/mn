// Life of the neighbourhood: the cattle sheds (milk and eggs from their owner, a shed to rent), the big mulberry (fruit, shade, tea with friends) and a turn at the baker's.
// h: what main.js lends (see VIL there). The state is kept in S.vil.
import {T,clamp,lerp} from './gfx.js';
import {out} from './stead.js';
const hyp=Math.hypot,PI=Math.PI,MIN=60e3,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0];
const RENT=80,DAY=1440*MIN,AGAIN=25*MIN,STOCK=30*MIN,LOT={milk:[20,1.05,'لیتر شیر'],egg:[20,1,'هێلکە']},TREE=12*MIN,OVEN=6*MIN,WAGE=60,LOAVES=3;
/* where Mohammed's bakery is, for the way there */
const BAKER=[-285,-226.7];
const SAYS=['شیرەکەمان تازەیە، بەیانی دۆشراوە','هێلکەی ماڵییە، تام بکە!','مانگاکانم وەک منداڵەکانم وان','گەوڕێکم هەیە بەکرێی دەدەم'],TEA=['چایەکەت بخۆرەوە تا گەرمە','لە ژێر ئەم دارەدا دنیا لەبیر دەکەیت','باوکم ئەم دارتووەی چاندووە'];
const mt=(c,o={})=>new T.MeshStandardMaterial({color:c,roughness:o.r??.75,metalness:o.m??0,emissive:o.e||0,emissiveIntensity:o.i||1,side:o.s||0}),ms=(g,m)=>{const q=new T.Mesh(g,m);q.castShadow=q.receiveShadow=true;return q};
const drop=o=>{if(!o)return;o.parent&&o.parent.remove(o);o.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.map&&q.material.map.dispose();q.material.dispose()}q.dispose&&q.dispose()})};
/* the rug under the tree, painted once */
function rug(){const c=document.createElement('canvas');c.width=256;c.height=176;const x=c.getContext('2d');x.fillStyle='#7d1f1c';x.fillRect(0,0,256,176);x.strokeStyle='#e0c58d';x.lineWidth=5;x.strokeRect(9,9,238,158);x.strokeStyle='#1d2f4d';x.lineWidth=8;x.strokeRect(19,19,218,138);for(let i=0;i<4;i++){const X=50+i*52;for(const[r,k]of[[34,'#1d2f4d'],[25,'#e0c58d'],[16,'#7d1f1c'],[7,'#e0c58d']]){x.fillStyle=k;x.beginPath();x.moveTo(X,88-r*1.5);x.lineTo(X+r*.75,88);x.lineTo(X,88+r*1.5);x.lineTo(X-r*.75,88);x.fill()}}for(let i=0;i<256;i+=3){x.fillStyle=`rgba(0,0,0,${.05+.06*(i%2)})`;x.fillRect(i,0,1,176)}const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return t}
export class Village{
  constructor(h){this.h=h;this.sit=null;this.job=null;this.fr=null;this.sT=0;this.B=[]}
  get S(){const S=this.h.S,V=S.vil||(S.vil={});V.r=V.r||{};V.m=V.m||{};V.b=V.b||{};return V}
  get on(){return!!this.sit}
  /* ── the sheds ── */
  row0(){const m=this.h.map();return m&&m.city&&m.city.pens&&m.city.pens[0]}
  loc(o,x,z){const c=Math.cos(o[2]),s=Math.sin(o[2]),a=x-o[0],b=z-o[1];return[c*a-s*b,s*a+c*b]}
  /* the shed one stands in or before */
  unit(me){const o=this.row0();if(!o||hyp(me.x-o[0],me.z-o[1])>40)return null;const[u,v]=this.loc(o,me.x,me.z);if(v>2.2||v<-o[4])return null;const U=this.h.units(o),i=U.findIndex(q=>u>=q[1]&&u<q[2]);return i<0||!/^(cow|coop)$/.test(U[i][0])?null:{i,k:U[i][0]==='cow'?'milk':'egg',in:v<-.2,n:U[i][2]-U[i][1]}}
  left(i){const q=this.S.b[i];return!q||q[1]<Date.now()?2:Math.max(0,2-q[0])}
  yield(u){return u.k==='milk'?u.n>8.6?30:24:16}
  shed(u){const n=Date.now(),V=this.S,h=this.h,t=V.r[u.i]||0,L=LOT[u.k],B=[],nm=u.k==='milk'?'گەوڕی مانگا':'کولانەی مریشک';
    if(t>n){const w=(V.m[u.i]||0)+AGAIN-n,H=Math.ceil((t-n)/36e5);if(w<=0)B.push(['g:take',(u.k==='milk'?'مانگاکان بدۆشە · ':'هێلکە کۆبکەرەوە · ')+fa(this.yield(u))+' '+(u.k==='milk'?'لیتر':'دانە')]);return[nm+' · بەکرێی تۆیە، '+fa(H)+' کاتژمێری ماوە'+(w>0?' · '+fa(Math.ceil(w/MIN))+' خولەکی تر ئامادەیە':''),B]}
    if(this.left(u.i))B.push(['g:buy',fa(L[0])+' '+L[2]+' · '+h.ku(Math.round(L[0]*L[1]))]);B.push(['g:rent','ڕۆژێک بەکرێ · '+h.ku(RENT)]);return[nm+(this.left(u.i)?'':' · ئێستا هیچی نەماوە'),B]}
  /* one man looks after the row */
  keeper(me){const o=this.row0(),d=o?hyp(me.x-o[0],me.z-o[1]):1e9;if(d<55&&!this.man&&me.city){const U=this.h.units(o),q=out(o,U[1][2],1.0);this.man=this.h.person('m3',q[0],this.h.foot(...q),q[1],o[2]);if(this.man)this.h.play(this.man,'look')}else if(d>75&&this.man){this.h.gone(this.man);this.man=null}
    if(this.man&&hyp(this.man.x-me.x,this.man.z-me.z)<4&&!this.sd){this.sd=1;this.h.say(this.man,pick(SAYS),'خاوەن گەوڕ')}else if(this.sd&&d>30)this.sd=0}
  /* ── the mulberry ── */
  tree(){const m=this.h.map();return m&&m.city&&m.city.bigtree&&m.city.bigtree[0]}
  ripe(){return this.h.season()<2}
  /* rug, samovar and glasses in the shade */
  camp(me){const t=this.tree(),d=t?hyp(me.x-t[0],me.z-t[1]):1e9;if(d>90){if(this.G){drop(this.G);this.G=null;this.clean()}return}if(this.G||d>75)return;const G=this.G=new T.Group(),h=this.h;let best=null;
    for(let i=0;i<16;i++){const a=i*PI/8,x=t[0]+Math.sin(a)*3,z=t[1]+Math.cos(a)*3;let lo=1e9,hi=-1e9;for(const e of[-1.2,0,1.2])for(const f of[-1,0,1]){const y=h.ground(x+e,z+f);lo=Math.min(lo,y);hi=Math.max(hi,y)}if(!best||hi-lo<best[0])best=[hi-lo,x,z,a]}
    const[,x,z,a]=best,c=Math.cos(a),s=Math.sin(a),W=(u,v)=>[x+c*u+s*v,z-s*u+c*v],Y=(u,v)=>h.ground(...W(u,v));this.C={x,z,a,W};
    const g=new T.PlaneGeometry(3.3,2.3,10,8).rotateX(-PI/2),p=g.attributes.position;for(let i=0;i<p.count;i++){const u=p.getX(i),v=p.getZ(i),q=W(u,v);p.setXYZ(i,q[0]-x,Y(u,v)+.045,q[1]-z)}g.computeVertexNormals();const r=ms(g,mt(0xffffff,{r:.95,s:2}));r.material.map=rug();r.castShadow=false;r.position.set(x,0,z);G.add(r);
    const put=(g,m,u,v,y)=>{const q=W(u,v),e=ms(g,m);e.position.set(q[0],Y(u,v)+.05+y,q[1]);G.add(e);return e},br=mt(0xb98a3a,{r:.28,m:.85}),gl=()=>mt(0x7a2408,{r:.15});
    put(new T.CylinderGeometry(.3,.3,.02,28),mt(0xb9bec2,{r:.3,m:.8}),0,0,.01);put(new T.CylinderGeometry(.1,.07,.06,18),br,0,0,.05);put(new T.SphereGeometry(.12,20,14).scale(1,1.25,1),br,0,0,.21);put(new T.CylinderGeometry(.05,.08,.09,18),br,0,0,.38);put(new T.SphereGeometry(.07,16,12).scale(1,.8,1),mt(0xe9e4da,{r:.3}),0,0,.47);
    this.cups=[[-.75,0],[.75,0],[0,.62],[0,-.62]].map(([u,v])=>put(new T.CylinderGeometry(.027,.022,.075,12),gl(),u*.3,v*.3,.055));h.scene.add(G)}
  clean(){if(this.fr){drop(this.fr.m);this.fr=null}}
  shake(){const h=this.h,V=this.S,t=this.tree(),me=this.me;h.fine('لقەکە بگرە و ڕایوەشێنە',1,v=>h.begin('دارەکە ڕادەوەشێنیت',2.2,()=>{V.t=Date.now()+TREE;this.clean();const n=70,m=new T.InstancedMesh(new T.SphereGeometry(.02,7,6).scale(1,1.4,1),mt(0x2a0c22,{r:.35}),n),a0=Math.atan2(me.x-t[0],me.z-t[1]),L=[];for(let i=0;i<n;i++){const a=a0+(Math.random()-.5)*1.5,r=1.4+Math.random()*3,x=t[0]+Math.sin(a)*r,z=t[1]+Math.cos(a)*r,y=h.ground(x,z);L.push([x,y+2.8+Math.random()*2.5,z,y+.03,-Math.random()*1.5])}m.frustumCulled=false;m.castShadow=true;h.scene.add(m);this.fr={m,L,t:0,kg:Math.round(3+5*v)};this.set();h.sfx('step');h.save()},'high',[t[0],t[1]]))}
  set(){const M=new T.Matrix4(),F=this.fr;F.L.forEach((q,i)=>F.m.setMatrixAt(i,M.makeTranslation(q[0],q[1],q[2])));F.m.instanceMatrix.needsUpdate=true}
  fall(dt){const F=this.fr;if(!F||F.t>3)return;F.t+=dt;for(const q of F.L)if(q[1]>q[3]){q[4]-=9.8*dt;q[1]=Math.max(q[3],q[1]+q[4]*dt)}this.set()}
  /* sit down where nobody else sits */
  rest(){const C=this.C,h=this.h,w=h.walker();if(!C)return;const Q=[[-1.15,0,PI/2],[1.15,0,-PI/2],[0,.85,PI],[0,-.85,0]].map(([u,v,a],i)=>{const p=C.W(u,v);return[p[0],p[1],C.a+a,i,Math.min(9,...h.mates().map(f=>hyp(f.x-p[0],f.z-p[1])))]}),q=Q.filter(q=>q[4]>.8).sort((a,b)=>hyp(a[0]-w.x,a[1]-w.z)-hyp(b[0]-w.x,b[1]-w.z))[0]||Q[0];this.sit={x:q[0],z:q[1],y:h.ground(q[0],q[1])+.05,yaw:q[2],i:q[3],t:0,tea:0,from:[w.x,w.y,w.z]};h.play(h.body(),'floor');h.sfx('step')}
  up(){const s=this.sit,h=this.h;if(!s)return;this.sit=null;if(this.cup){drop(this.cup);this.cup=null}h.rest();h.walker().put(...s.from,s.yaw)}
  /* asked at every step on foot: true while the player sits */
  hold(dt,mg){const s=this.sit,h=this.h;if(!s)return false;const w=h.walker();if(w.st!=='foot'){this.sit=null;if(this.cup){drop(this.cup);this.cup=null}return false}s.t+=dt;if(s.t>1&&mg>.4){this.up();return false}w.x=s.x;w.y=s.y;w.z=s.z;w.yaw=s.yaw;w.v=w.vx=w.vz=w.vy=w.air=w.sy=0;w.show(dt);
    if(s.tea>0){s.tea-=dt;const p=h.body(),k=Math.sin(clamp((6-s.tea)/6,0,1)*PI*3)**2,y=lerp(.42,.74,k),z=lerp(.36,.2,k);h.arm(p,p.ik,.13,y,z,1);const c=Math.cos(p.yaw),q=Math.sin(p.yaw);this.cup.position.set(p.x-c*.1+q*(z+.05),p.y+y+.04,p.z+q*.1+c*(z+.05));if(s.tea<=0){drop(this.cup);this.cup=null;h.rest();const f=h.mates().filter(f=>hyp(f.x-s.x,f.z-s.z)<4);h.heal(f.length?.35:.2);h.drink();h.trust(f.length?1:0);h.toast(f.length?'چایەک لەگەڵ '+f.map(f=>f.name).join('، '):'چایەکی خۆش بوو',f.length?'هاوڕێیەتی خۆشترین شتە':pick(TEA));h.save()}}
    return true}
  tea(){const s=this.sit;if(!s||s.tea>0)return;s.tea=6;this.cup=ms(new T.CylinderGeometry(.027,.022,.075,12),mt(0x7a2408,{r:.15}));this.h.scene.add(this.cup);this.h.sfx('water',.25)}
  /* ── the bakery ── */
  shops(){const L=[];for(const o of this.h.tiles())for(const q of o.nl||[])if(/نانەواخانە|نانی /.test(q[6])&&hyp(q[0]-this.me.x,q[2]-this.me.z)<60)L.push([q[0],q[2],q[3],q[6]]);return L}
  door(q,d=1.7){return[q[0]+Math.sin(q[2])*d,q[1]+Math.cos(q[2])*d]}
  work(q){const h=this.h,p=this.door(q),G=new T.Group(),c=Math.cos(q[2]),s=Math.sin(q[2]),at=(u,v)=>[q[0]+c*u+s*v,q[1]-s*u+c*v],t=at(.75,1.0),y=h.foot(...p),W=ms(new T.CylinderGeometry(.33,.42,.72,26,1,true),mt(0x9a6a48,{r:.95,s:2}));W.position.set(t[0],y+.36,t[1]);const rim=ms(new T.TorusGeometry(.33,.05,10,28).rotateX(PI/2),mt(0x8a5c3d,{r:.95}));rim.position.set(t[0],y+.72,t[1]);const fi=new T.Mesh(new T.CircleGeometry(.33,24).rotateX(-PI/2),new T.MeshBasicMaterial({color:0xff7a1c}));fi.position.set(t[0],y+.5,t[1]);
    const b=at(-.75,1.0),tb=ms(new T.BoxGeometry(.75,.78,.55),mt(0x8a6a45,{r:.85}));tb.position.set(b[0],y+.39,b[1]);tb.rotation.y=q[2];const bread=ms(new T.SphereGeometry(.15,24,14),mt(0xead9b5,{r:.9}));G.add(W,rim,fi,tb,bread);h.scene.add(G);this.job={q,p,G,fi,bread,t,b,y,st:'dough',n:0,sc:[],pile:[],w:0};this.show();h.toast('سێ نان بکە','هەویر بشێلە، بیدە بە تەنوورەکەوە، پێش سووتان دەریبهێنە')}
  /* the bread lies on the table or in the oven; its colour tells how far it is */
  show(){const J=this.job,b=J.bread,B=J.st==='bake',p=B?J.t:J.b;b.position.set(p[0],J.y+(B?.56:.79+J.pile.length*.028),p[1]);b.scale.set(...(J.st==='dough'?[.8,.55,.8]:[1.55,.09,1.55]))}
  tint(m,t){const c=m.material.color;if(t<1)c.set('#ead9b5');else if(t<6)c.set('#ead9b5').lerp(new T.Color('#c98a3e'),(t-1)/5);else if(t<8.5)c.set('#c98a3e');else c.set('#c98a3e').lerp(new T.Color('#17100b'),clamp((t-8.5)/4,0,1))}
  bake(dt){const J=this.job,me=this.me;if(!J)return;if(!me.foot||me.city===false||hyp(me.x-J.p[0],me.z-J.p[1])>5){this.end(1);return}J.fi.material.color.setHSL(.06+.015*Math.sin(performance.now()/130),1,.52);if(J.st==='bake'){J.w+=dt;this.tint(J.bread,J.w);if(J.w>14)this.pull()}}
  pull(){const J=this.job,h=this.h,t=J.w,v=t<6?clamp((t-1.5)/4.5,0,1)*.95:t<=8.5?1:clamp(1-(t-8.5)/4,0,1);J.sc.push(v);h.sfx(v>.9?'coin':v>.5?'tap':'no');h.toast(v>.95?'نانێکی سوور و برژاو!':t<6?'هێشتا کاڵە':v>.5?'کەمێک ڕەش بوو':'سووتا!','نانی '+fa(J.sc.length>>1)+' لە '+fa(LOAVES));J.st='wait';const b=J.bread;J.pile.push(b);b.position.set(J.b[0],J.y+.79+J.pile.length*.028,J.b[1]);
    if(++J.n>=LOAVES){this.end();return}J.bread=ms(b.geometry.clone(),mt(0xead9b5,{r:.9}));J.G.add(J.bread);J.st='dough';J.w=0;this.show()}
  end(left){const J=this.job,h=this.h;if(!J)return;this.job=null;h.rest();const k=J.sc.filter((_,i)=>i%2===0),o=J.sc.filter((_,i)=>i%2),av=L=>L.length?L.reduce((a,b)=>a+b)/L.length:0;setTimeout(()=>drop(J.G),left?0:9e3);if(left&&!J.sc.length){h.toast('وازت لە نانەواخانەکە هێنا','');return}if(!left){this.S.o=Date.now()+OVEN;h.bag()}const q=(av(k)*.4+av(o)*.6)*(left?o.length/LOAVES:1);h.cr.finish('bake',q,WAGE,{who:J.q[3],left:left?1:0,parts:[['شێلانی هەویر',av(k)],['برژاندن',av(o)]]});if(!left)h.toast('نانێکی گەرمیشت بۆ خۆت برد','لە جانتاکەتدایە')}
  /* ── buttons ── */
  do(k){k=k.slice(2);const h=this.h,V=this.S,me=this.me,n=Date.now();if(!me)return;
    if(k==='up')return this.up();if(k==='tea')return this.tea();if(h.busy())return;
    if(k==='buy'||k==='rent'||k==='take'){const u=this.unit(me);if(!u)return;const L=LOT[u.k];
      if(k==='buy'){if(!this.left(u.i))return;if(!h.pay(Math.round(L[0]*L[1])))return h.sfx('no');const q=V.b[u.i];V.b[u.i]=q&&q[1]>n?[q[0]+1,q[1]]:[1,n+STOCK];h.put(u.k,L[0]);h.sfx('buy');h.toast('+'+fa(L[0])+' '+L[2],'بیبە بۆ بازاڕ و بیفرۆشە');h.save()}
      else if(k==='rent'){if(V.r[u.i]>n)return;if(!h.pay(RENT))return h.sfx('no');V.r[u.i]=n+DAY;V.m[u.i]=0;h.sfx('buy');h.toast('تا سبەینێ بەکرێی تۆیە',u.k==='milk'?'هەر ٢٥ خولەک جارێک مانگاکان بدۆشە':'هەر ٢٥ خولەک جارێک هێلکە کۆبکەرەوە');h.save()}
      else if((V.r[u.i]||0)>n&&(V.m[u.i]||0)+AGAIN<=n)h.begin(u.k==='milk'?'مانگاکان دەدۆشیت':'هێلکە کۆ دەکەیتەوە',3,()=>{V.m[u.i]=Date.now();const a=this.yield(u);h.put(u.k,a);h.cr.count(u.k,a);h.xp(6);h.sfx('coin');h.toast('+'+fa(a)+' '+L[2],'بیبە بۆ بازاڕ');h.save()})}
    else if(k==='shake'){if(this.ripe()&&!((V.t||0)>n))this.shake()}
    else if(k==='pick'){if(this.fr)h.begin('توو کۆ دەکەیتەوە',2.6,()=>{const F=this.fr;if(!F)return;this.clean();h.put('tut',F.kg);h.sfx('coin');h.heal(.05);h.toast('+'+fa(F.kg)+' کیلۆ توو','لە بازاڕ بیفرۆشە');h.save()})}
    else if(k==='sit')this.rest();
    else if(k==='bake'){const q=this.near;if(q&&!this.job&&!((V.o||0)>n))this.work(q)}
    else if(k==='quit')this.end(1);
    else if(k==='knead'){const J=this.job;if(J&&J.st==='dough')h.fine('هەویرەکە بشێلە',J.n,v=>{if(this.job!==J)return;J.st='busy';h.begin('هەویرەکە دەشێلیت',1.8,()=>{if(this.job!==J)return;J.sc.push(v);J.st='flat';this.show()},'low',J.b)})}
    else if(k==='in'){const J=this.job;if(J&&J.st==='flat'){J.st='bake';J.w=0;this.show();h.sfx('step')}}
    else if(k==='out'){const J=this.job;if(J&&J.st==='bake'&&J.w>.6)this.pull()}}
  go(id){const t=this.tree(),o=this.row0();this.h.nav(id==='tut'?['دارتووەکە',t[0]+4,t[1]+4]:id==='bake'?['نانەواخانە',...BAKER]:['گەوڕەکان',...out(o,0,2)])}
  row(){const V=this.S,n=Date.now(),R=Object.values(V.r).filter(t=>t>n).length;return[['sheds','ڕیزی گەوڕەکان',R?fa(R)+' شوێنت بەکرێ گرتووە':'شیر و هێلکە بکڕە، یان گەوڕێک بەکرێ بگرە',[],1],['tut','دارتووەکە',this.ripe()?'توو پێگەیشتووە · چا لە ژێر سێبەرەکەی':'توو لە بەهار و هاوین پێ دەگات · چا لە ژێر سێبەرەکەی',[],1],['bake','نانەواخانە','نان لە تەنوور بدە · '+this.h.ku(this.h.cr.fee('bake',WAGE)),[],2]]}
  update(dt,me){this.me=me;const h=this.h;this.fall(dt);this.bake(dt);if((this.sT-=dt)<0){this.sT=.8;this.keeper(me);this.camp(me);this.B=me.city&&me.foot?this.shops():[]}if(!me.city||!me.foot){if(this.sit&&!me.foot)this.sit=null;return null}
    if(this.sit)return[this.sit.tea>0?'چا دەخۆیتەوە…':'لە ژێر دارتووەکە دانیشتوویت',[...(this.sit.tea>0?[]:[['g:tea','چایەک بخۆرەوە']]),['g:up','هەستە']]];
    const J=this.job,n=Date.now(),V=this.S;if(J){const t=J.w,b=J.st==='dough'?['هەویر بشێلە · نانی '+fa(J.n+1),[['g:knead','بیشێلە']]]:J.st==='flat'?['نانەکە ئامادەیە',[['g:in','بیدە بە تەنوورەکەوە']]]:J.st==='bake'?[t<4?'هێشتا کاڵە…':t<6?'سوور دەبێتەوە…':t<8.5?'برژاوە!':'دەسووتێت!',[['g:out','دەریبهێنە']]]:['',[]];return h.busy()?null:[b[0],[...b[1],...(J.st==='bake'?[]:[['g:quit','واز بهێنە']])]]}
    const u=this.unit(me);if(u)return this.shed(u);
    const t=this.tree();if(t&&hyp(me.x-t[0],me.z-t[1])<6.5){const w=(V.t||0)-n,B=[];if(this.fr&&this.fr.t>1.2)B.push(['g:pick','توو کۆبکەرەوە']);else if(!this.fr&&this.ripe()&&w<=0)B.push(['g:shake','توو بوەشێنە']);B.push(['g:sit','دانیشە و چا بخۆرەوە']);return['دارتووەکە'+(this.ripe()?w>0&&!this.fr?' · '+fa(Math.ceil(w/MIN))+' خولەکی تر توو دێتەوە':'':' · توو لە بەهار و هاوین پێ دەگات'),B]}
    let q=null,bd=3;for(const s of this.B){const p=this.door(s),d=hyp(p[0]-me.x,p[1]-me.z);if(d<bd){bd=d;q=s}}this.near=q;if(q){const w=(V.o||0)-n;return[q[3]+(w>0?' · هەویرەکە '+fa(Math.ceil(w/MIN))+' خولەکی تر هەڵدێت':''),w>0?[]:[['g:bake','کاری نانەوا · '+h.ku(h.cr.fee('bake',WAGE))]]]}
    return null}
}
