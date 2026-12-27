// Ramadan and the two feasts by the real calendar: breaking the fast at dusk, crescents of light in the streets, children at one's side for their feast money, a present on every one of these days.
// The days are worked out in advance; the sight of the moon can move them by one. h: what main.js lends (see FST there). Kept in S.fst.
import {T} from './gfx.js';
const D=(y,m,d)=>new Date(y,m-1,d).getTime(),hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0];
/* first day, day after the last */
export const TIMES=[['r',D(2027,2,8),D(2027,3,10)],['e',D(2027,3,10),D(2027,3,13)],['q',D(2027,5,16),D(2027,5,20)],['r',D(2028,1,28),D(2028,2,26)],['e',D(2028,2,26),D(2028,2,29)],['q',D(2028,5,5),D(2028,5,9)],['r',D(2029,1,16),D(2029,2,14)],['e',D(2029,2,14),D(2029,2,17)],['q',D(2029,4,24),D(2029,4,28)]];
const NAME={r:'ڕەمەزان',e:'جەژنی ڕەمەزان',q:'جەژنی قوربان'},WISH={r:'ڕەمەزانتان پیرۆز بێت',e:'جەژنتان پیرۆز بێت',q:'جەژنتان پیرۆز بێت'},GIFT={r:60,e:300,q:300},IFTAR=40,COIN=10;
const TALK={r:['ڕەمەزانت پیرۆز بێت!','چەند کاتژمێری ماوە بۆ بەربانگ؟ بۆنی شۆربا دێت!','بە زمانی وشکەوە قسەم لەگەڵ مەکە، بەڕۆژووم!','دایکم ئەمڕۆ دۆڵمەی لێناوە بۆ بەربانگ'],e:['جەژنت پیرۆز بێت، گیان!','کلێچەمان هەیە، فەرموو بۆ ماڵەوە!','منداڵەکان گیرفانیان بەتاڵ کردم!','جلی تازەم چۆنە؟ جەژنە ئیتر!']};TALK.q=TALK.e;
const KIDS=['b1','g1','b2'],ASK=['مامە جەژنانە!','جەژنت پیرۆز! کوا جەژنانەکەم؟','تەنها دە کۆین، وەڵا زۆر نییە!'];
export class Feast{
  constructor(h){this.h=h;this.K=[];this.t=0;this.nx=25;this.ph=-1;this.if=0;this.L=null}
  get S(){const S=this.h.S;return S.fst||(S.fst={})}
  /* what time it is now: r, e, q or nothing. In the owner's own app one can try it at any time */
  get k(){if(this.try_)return this.try_;const n=Date.now();for(const t of TIMES)if(n>=t[1]&&n<t[2])return t[0];return''}
  next(){const n=Date.now(),t=TIMES.find(t=>t[1]>n);return t&&[t[0],Math.ceil((t[1]-n)/864e5)]}
  day(){const d=new Date;return d.getFullYear()+'-'+d.getMonth()+'-'+d.getDate()}
  talk(){const k=this.k;return k&&Math.random()<.5?TALK[k]:null}
  row(){const k=this.k,h=this.h,x=this.next(),B=[];if(k&&this.S.g!==k+this.day())B.push(['j:gift','دیاریی ئەمڕۆ · '+h.ku(GIFT[k])]);if(!h.pub)B.push(['j:try',this.try_?'تاقیکردنەوە بوەستێنە':'تاقی بکەرەوە']);if(!k&&!B.length&&(!x||x[1]>45))return[];return[['',k?NAME[k]:'ڕەمەزان و جەژن',k==='r'?'لە ئێواراندا بەربانگ بکەرەوە':k?WISH[k]+' · منداڵان بۆ جەژنانە دێن':x?NAME[x[0]]+' دوای '+fa(x[1])+' ڕۆژ':'',B,2]]}
  do(q){q=q.slice(2);const h=this.h,S=this.S,k=this.k;if(q==='try'){this.try_=this.try_==='r'?'e':this.try_==='e'?'':'r';this.off();this.nx=4;this.ph=-1;if(this.try_)h.toast(NAME[this.try_],WISH[this.try_]);return}
    if(q==='gift'){if(!k||S.g===k+this.day())return;S.g=k+this.day();h.earn(GIFT[k]);h.sfx('buy');h.toast(WISH[k],'+'+h.ku(GIFT[k]));h.save();return}
    if(q==='iftar'){if(!this.if||h.busy())return;this.if=0;h.begin('بە خورما بەربانگ دەکەیتەوە',2.4,()=>{h.heal(.5);h.drink();let c=0;if(S.i!==this.day()){S.i=this.day();c=IFTAR;h.earn(c)}h.trust(1);h.toast('خوا قبووڵی بکات',c?'+'+h.ku(c):'');h.save()});return}
    if(q==='kid'){const n=this.K.length;if(!n||this.paid)return;if(!h.pay(n*COIN))return h.sfx('no');this.paid=1;this.end=5;h.trust(2);h.sfx('coin');h.toast('منداڵەکان دڵخۆش بوون!','دەستپاکی +٢');for(const p of this.K){h.play(p,'hop');h.say(p,pick(['زۆر سوپاس مامە!','هەر بژیت!','جەژنت پیرۆز!']),'منداڵ')}h.save();return}
    if(q==='no'){this.end=.5;h.toast('بە دەستی بەتاڵ ڕۆیشتن','')}}
  leave(){for(const p of this.K)this.h.gone(p);this.K=[];this.paid=0;this.end=0;this.nx=240+Math.random()*120}
  kids(me){const h=this.h,P=[];for(const k of KIDS){const a=h.view()+Math.PI+(P.length-1)*.55,x=me.x+Math.sin(a)*2.1,z=me.z+Math.cos(a)*2.1;if(!h.free3(x,z))continue;const p=h.person(k,x,h.foot(x,z),z,Math.atan2(me.x-x,me.z-z));if(p){h.play(p,'wave');P.push(p)}}if(!P.length){this.nx=6;return}this.K=P;this.end=28;h.say(P[0],pick(ASK),'منداڵ');h.sfx('check')}
  /* crescents of light on the poles near the player */
  lights(me){const h=this.h,k=this.k,on=!!k&&me.city;if(!on){this.off();return}if(this.L&&hyp(me.x-this.at[0],me.z-this.at[1])<45)return;const q=[];for(const o of h.tiles()){const P=o.r&&o.r.poles;if(!P)continue;for(let i=0;i<P.length;i+=7){const d=hyp(P[i]-me.x,P[i+2]-me.z);if(d<170)q.push([d,P[i],P[i+1],P[i+2],P[i+3]])}}q.sort((a,b)=>a[0]-b[0]);q.length=Math.min(q.length,28);this.off();this.at=[me.x,me.z];if(!q.length)return;
    const s=new T.Shape();s.absarc(0,0,.42,.62,Math.PI*2-.62,false);s.absarc(.2,0,.32,Math.PI*2-.86,.86,true);const g=new T.ExtrudeGeometry(s,{depth:.05,bevelEnabled:false,curveSegments:18}).translate(0,0,-.025),st=new T.Shape();for(let i=0;i<10;i++){const a=i*Math.PI/5+Math.PI/2,r=i%2?.065:.15;st[i?'lineTo':'moveTo'](.36+Math.cos(a)*r,Math.sin(a)*r)}const g2=new T.ExtrudeGeometry(st,{depth:.05,bevelEnabled:false}).translate(0,0,-.025),G=this.L=new T.Group();
    for(const[g_,c]of[[g,'#ffd36b'],[g2,k==='r'?'#9fe3ff':'#ff8fb0']]){const m=new T.InstancedMesh(g_,new T.MeshStandardMaterial({color:c,emissive:c,emissiveIntensity:.9,roughness:.5}),q.length),M=new T.Matrix4();q.forEach((p,i)=>m.setMatrixAt(i,M.makeRotationY(p[4]).setPosition(p[1]+Math.sin(p[4])*.35,p[2]+5.3,p[3]+Math.cos(p[4])*.35)));m.frustumCulled=false;G.add(m)}h.scene.add(G)}
  off(){if(!this.L)return;this.h.scene.remove(this.L);for(const m of this.L.children){m.geometry.dispose();m.material.dispose();m.dispose()}this.L=null}
  update(dt,me){const h=this.h,k=this.k;if((this.t-=dt)<0){this.t=1.2;this.lights(me);if(k&&this.S.w!==k+this.day()&&!this.try_){this.S.w=k+this.day();h.toast(WISH[k],'دیارییەکەت لە «کارەکانم»ە')}}
    /* dusk */const p=h.ph();if(k==='r'&&this.ph>=0&&p!==this.ph&&(p===2||p===3&&this.ph!==2)){this.if=150;h.sfx('beep');h.toast('کاتی بەربانگە','خوا ڕۆژووتان قبووڵ بکات')}this.ph=p;if(this.if>0)this.if=Math.max(0,this.if-dt);if(k!=='r')this.if=0;
    if(this.K.length){this.end-=dt;if(!me.foot||h.inside()||this.end<0||hyp(this.K[0].x-me.x,this.K[0].z-me.z)>11)this.leave();else return this.paid?null:['منداڵەکان داوای جەژنانە دەکەن',[['j:kid','بیاندەرێ · '+h.ku(this.K.length*COIN)],['j:no','نا']]]}
    else if((k==='e'||k==='q')&&me.city&&me.foot&&me.v<.3&&!me.busy&&!h.inside()&&!h.busy()){if((this.nx-=dt)<0)this.kids(me)}
    return this.if>0&&me.foot&&me.city?['کاتی بەربانگە',[['j:iftar','بەربانگ بکەرەوە']]]:null}
}
