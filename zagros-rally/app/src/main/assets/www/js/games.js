// Rounds played together in a room (js/net.js): a race, police and runaways, a treasure to be found. The one who made the room decides everything;
// the others only tell him what they did. Nothing from another phone is used before it is checked. h: what main.js lends.
import {T} from './gfx.js';
export const NAMES={race:'پێشبڕکێ',tag:'پۆلیس و ڕاکردن',hunt:'گەنجینە دۆزینەوە',haul:'بارگەیاندن پێکەوە',trip:'پێشبڕکێی نێوان شارەکان'};
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),clock=s=>fa(s/60|0)+':'+fa(Math.floor(s%60/10))+fa(Math.floor(s%10)),num=v=>Number.isFinite(v)?v:0,str=s=>String(s||'').slice(0,40);
const DUR={race:240,tag:180,hunt:240,haul:360,trip:1200},PRIZE=[100,50,25],FARP=[150,100,60],PAID=10;
export class Games{
  constructor(h){this.h=h;this.r=null;this.chest=null;this.post=[]}
  get lock(){return!!this.r}
  get hold(){return this.r?this.r.wait>0&&(this.r.g!=='tag'||this.r.police===this.h.net.me):false}
  /* the police does not see where the others are, save for a moment now and then */
  unseen(p){const r=this.r;if(!r||r.g!=='tag'||r.police!==this.h.net.me||r.out.has(p.id))return false;const P=this.h.pos();return Math.hypot(p.x-P.x,p.z-P.z)>45&&!(r.t%20<3)}
  /* ── the one who made the room ── */
  start(g){const N=this.h.net;if(!N.on||!N.host||!NAMES[g])return;if(this.r)return this.h.toast('گەمەیەک لە کاردایە','');const ids=[N.me,...N.list().map(p=>p.id)];if(ids.length<2)return this.h.toast('لانیکەم دوو کەس پێویستە','');
    const P=this.h.pos(),town=g==='trip'?this.h.goal(P.x,P.z):null;if(g==='trip'&&!town)return this.h.toast('ئێستا ناکرێت','لە شارێکەوە دەستی پێ بکە');const far=g==='race'?[500,1100]:[220,650],t=town||(g==='tag'||g==='haul'?[P.x,P.z]:this.h.spot(P.x,P.z,...far));
    let pts=[];if(g==='haul'){const n=Math.min(10,Math.max(4,ids.length*2));for(let i=0;i<60&&pts.length<n;i++){const q=this.h.spot(P.x,P.z,110,650);if(i>45||!pts.some(o=>Math.hypot(o[0]-q[0],o[1]-q[1])<70))pts.push([q[0],q[1]])}}
    const d={k:'start',g,pts,to:town?town[2]:'',x:t[0],z:t[1],sx:P.x,sz:P.z,yaw:P.yaw,ids,police:g==='tag'?ids[Math.random()*ids.length|0]:''};N.all(d);this.begin(d)}
  stop(){if(this.r&&this.h.net.host){const d={k:'end',title:'گەمەکە وەستێنرا',text:'',pay:{}};this.h.net.all(d);this.end(d)}}
  name(id){const N=this.h.net;return id===N.me?N.name:(N.p.get(id)||{}).name||'یاریزان'}
  finish(win,title,lines){const pay={};win.forEach(([id,n])=>pay[id]=n);const d={k:'end',title,text:lines,pay};this.h.net.all(d);this.end(d)}
  done(id,i){const r=this.r;if(!r||r.wait>0||!r.ids.includes(id))return;if(r.g==='haul'){if(!r.pts[i]||r.gone.has(i))return;r.by[id]=(r.by[id]||0)+1;this.h.net.all({k:'drop',i,name:this.name(id)});this.drop(i,this.name(id));if(r.gone.size>=r.pts.length)this.haulEnd(true);return}
    if(r.g==='hunt')return this.finish([[id,150]],this.name(id)+' گەنجینەکەی دۆزییەوە','');
    if((r.g==='race'||r.g==='trip')&&!r.rank.includes(id)){r.rank.push(id);if(r.rank.length===1)r.left=Math.min(r.left,r.g==='trip'?120:30);this.h.net.all({k:'note',text:this.name(id)+' گەیشت ('+fa(r.rank.length)+')'});this.h.toast(this.name(id)+' گەیشت','');if(r.rank.length>=r.ids.length)this.raceEnd()}}
  /* one parcel is at its house: its light goes out for everybody */
  drop(i,n){const r=this.r;if(!r||r.g!=='haul'||!r.pts[i])return;r.gone.add(i);if(this.post[i])this.post[i].visible=false;this.note(n+' بارێکی گەیاند ('+fa(r.gone.size)+' / '+fa(r.pts.length)+')')}
  /* the money is shared by all who have brought something */
  haulEnd(all){const r=this.r,W=r.ids.filter(i=>r.by[i]),n=W.length?Math.min(150,Math.round(r.gone.size*60/W.length/5)*5):0;this.finish(W.map(i=>[i,n]),all?'هەموو بارەکان گەیشتن! 👏':'کات تەواو بوو',fa(r.gone.size)+' لە '+fa(r.pts.length)+' گەیشت')}
  raceEnd(){const r=this.r;this.finish(r.rank.map((id,i)=>[id,(r.g==='trip'?FARP:PRIZE)[i]||10]),r.rank.length?this.name(r.rank[0])+' پێشبڕکێکەی بردەوە':'کەس نەگەیشت',r.rank.map((id,i)=>fa(i+1)+'. '+this.name(id)).join(' · '))}
  caught(id){const r=this.r;if(!r||r.g!=='tag'||r.wait>0||r.out.has(id)||id===r.police||!r.ids.includes(id))return;r.out.add(id);this.h.net.all({k:'caught',id,name:this.name(id)});this.note(this.name(id)+' گیرا');
    if(r.ids.every(i=>i===r.police||r.out.has(i)))this.finish([[r.police,150]],'پۆلیس بردییەوە','')}
  note(t){this.h.toast(t,'');this.h.sfx('check')}
  /* ── what arrives ── */
  got(p,d){if(!d||typeof d!=='object')return;const N=this.h.net;if(N.host){if(d.k==='done')this.done(p.id,d.i|0);else if(d.k==='catch'&&this.r&&p.id===this.r.police)this.caught(String(d.id));return}
    if(p.id!==N.hostId)return;if(d.k==='start'&&NAMES[d.g]&&Array.isArray(d.ids))this.begin({g:d.g,to:str(d.to),x:num(d.x),z:num(d.z),sx:num(d.sx),sz:num(d.sz),yaw:num(d.yaw),ids:d.ids.slice(0,10).map(String),police:String(d.police),pts:Array.isArray(d.pts)?d.pts.slice(0,10).map(q=>[num(q&&q[0]),num(q&&q[1])]):[]});else if(d.k==='drop')this.drop(d.i|0,str(d.name));
    else if(d.k==='note')this.note(str(d.text));else if(d.k==='caught'&&this.r){this.r.out.add(String(d.id));this.note(str(d.name)+' گیرا')}else if(d.k==='end')this.end(d)}
  begin(d){this.clear();const me=this.h.net.me,n=Math.max(0,d.ids.indexOf(me)),r=this.r={...d,t:0,left:DUR[d.g],wait:d.g==='tag'?20:4,out:new Set,rank:[],sent:0,said:9,pts:d.pts||[],gone:new Set,by:{},my:new Set,aim:-1};
    this.h.run();if(d.g==='tag'&&d.police===me)this.h.police(true);
    this.h.goTo(d.sx+Math.sin(d.yaw)*n*6,d.sz+Math.cos(d.yaw)*n*6);
    if(d.g==='race')this.h.nav(d.x,d.z,'کۆتایی پێشبڕکێ');if(d.g==='trip')this.h.nav(d.x,d.z,d.to);
    if(d.g==='hunt')this.box(d.x,d.z);if(d.g==='haul')for(const q of r.pts)this.post.push(this.light(...q));
    this.h.toast(NAMES[d.g],d.g==='trip'?'یەکەم کەس کە دەگاتە '+d.to+' دەیباتەوە!':d.g==='race'?'تا ڕووناکییەکە! چاوەڕێی ژماردن بە':d.g==='hunt'?'گەنجینەیەک شاردراوەتەوە، بیدۆزەرەوە':d.g==='haul'?'بارەکان دابەش بکەن و پێکەوە بیانگەیەنن':d.police===me?'تۆ پۆلیسیت! دوای ٢٠ چرکە بکەوە دوایان':this.name(d.police)+' پۆلیسە، ڕابکە!');this.h.sfx('check')}
  end(d){const r=this.r;if(!r)return;const me=this.h.net.me,pay=Math.min(150,Math.max(0,num(d.pay&&d.pay[me])|0)),won=pay>=100&&r.g!=='haul';if(pay&&r.g==='haul')this.h.coop();this.clear();
    const paid=this.h.reward(pay,won,PAID);this.h.toast(str(d.title),paid?'+'+fa(paid)+' کۆین':str(d.text));this.h.sfx(won?'coin':'check')}
  /* the room is gone */
  clear(){const r=this.r;this.r=null;if(this.chest){this.h.scene.remove(this.chest);this.chest=null}for(const e of this.post){this.h.scene.remove(e);e.geometry.dispose();e.material.dispose()}this.post=[];this.h.banner('');if(!r)return;if(r.g==='race'||r.g==='trip'||r.g==='haul')this.h.navOff();if(r.g==='tag'&&r.police===this.h.net.me)this.h.police(false)}
  light(x,z){const l=new T.Mesh(new T.CylinderGeometry(1.6,2.4,40,16,1,true),new T.MeshBasicMaterial({color:'#4ad8ff',transparent:true,opacity:.32,blending:T.AdditiveBlending,depthWrite:false,side:T.DoubleSide}));l.position.set(x,this.h.ground(x,z)+20,z);this.h.scene.add(l);return l}
  box(x,z){const G=new T.Group(),y=this.h.ground(x,z),mat=c=>new T.MeshStandardMaterial({color:c,roughness:.45,metalness:.5}),b=(c,w,h,d,py)=>{const m=new T.Mesh(new T.BoxGeometry(w,h,d),mat(c));m.position.y=py;G.add(m)};
    b('#8a5a22',1.3,.7,.85,.4);b('#caa23a',1.34,.22,.89,.82);b('#ffd75a',.22,.3,.08,.6);
    const l=new T.Mesh(new T.CylinderGeometry(.5,.9,26,16,1,true),new T.MeshBasicMaterial({color:'#ffd24a',transparent:true,opacity:.28,blending:T.AdditiveBlending,depthWrite:false,side:T.DoubleSide}));l.position.y=14;G.add(l);G.position.set(x,y,z);G.visible=false;this.h.scene.add(G);this.chest=G}
  update(dt){const r=this.r;if(!r)return;const N=this.h.net;if(!N.on)return this.clear();r.t+=dt;const P=this.h.pos(),me=N.me,d=Math.hypot(P.x-r.x,P.z-r.z);
    let line;if(r.wait>0){r.wait-=dt;const s=Math.ceil(r.wait);if(r.g!=='tag'&&s<r.said&&s>0){r.said=s;this.h.toast(fa(s),'')}if(r.wait<=0){this.h.toast(r.g==='tag'?'پۆلیس بەڕێکەوت!':'دەست پێ بکە!','');this.h.sfx('horn')}line=r.g==='tag'?(r.police===me?'چاوەڕێ بکە ':'ڕابکە ')+clock(Math.max(0,r.wait)):'ئامادە بە'}
    else{r.left-=dt;
      if(r.g==='race'||r.g==='trip'){if(d<(r.g==='trip'?28:16)&&!r.sent){r.sent=1;N.host?this.done(me):N.up({k:'done'});if(!this.r)return}line=clock(Math.max(0,r.left))+' · '+(r.g==='trip'?r.to+' · ':'')+(d>2000?fa(d/1000)+' کم':fa(d)+' م')}
      else if(r.g==='hunt'){if(d<(this.h.foot()?3.5:6)&&!r.sent){r.sent=1;N.host?this.done(me):N.up({k:'done'});if(!this.r)return}line=clock(Math.max(0,r.left))+' · '+(d<60?'🔥 زۆر نزیکە':d<150?'🌤 نزیکە':d<320?'❄ دوورە':'🧊 زۆر دوورە')+' · '+fa(Math.round(d/10)*10)+' م'}
      else if(r.g==='haul'){let b=-1,bd=1e9;r.pts.forEach((q,i)=>{const e=Math.hypot(q[0]-P.x,q[1]-P.z);if(!r.gone.has(i)&&!r.my.has(i)&&e<bd){bd=e;b=i}});
        /* keep to the chosen house unless another one is clearly nearer */if(r.aim>=0&&!r.gone.has(r.aim)&&!r.my.has(r.aim)){const q=r.pts[r.aim],e=Math.hypot(q[0]-P.x,q[1]-P.z);if(e<bd+60){b=r.aim;bd=e}}
        if(b>=0&&b!==r.aim){r.aim=b;this.h.nav(...r.pts[b],'باری '+fa(b+1))}
        if(b>=0&&bd<13&&this.h.v()<4){r.my.add(b);r.aim=-1;N.host?this.done(me,b):N.up({k:'done',i:b});if(!this.r)return}
        line=clock(Math.max(0,r.left))+' · 📦 '+fa(r.gone.size)+' / '+fa(r.pts.length)+(b>=0?' · '+(bd<13?'بوەستە':fa(bd)+' م'):'')}
      else{if(r.police===me)for(const p of N.list())if(!r.out.has(p.id)&&p.b&&Math.hypot(p.x-P.x,p.z-P.z)<(this.h.foot()?2.5:5.5)){if(!N.host)N.up({k:'catch',id:p.id});else this.caught(p.id);if(!this.r)return}
        line=clock(Math.max(0,r.left))+' · '+(r.police===me?'🚓 بیانگرە':r.out.has(me)?'گیرایت، تەماشا بکە':'🏃 خۆت بشارەوە')+' · '+fa(r.ids.length-1-r.out.size)+' ماوە'}
      if(N.host&&r.left<=0){if(r.g==='race'||r.g==='trip')this.raceEnd();else if(r.g==='haul')this.haulEnd(false);else if(r.g==='hunt')this.finish([],'کات تەواو بوو','کەس نەیدۆزییەوە');else this.finish(r.ids.filter(i=>i!==r.police&&!r.out.has(i)).map(i=>[i,100]),'ڕاکردووەکان بردیانەوە','');return}
      if(!N.host&&r.left<-8)return this.clear()}
    if(this.chest)this.chest.visible=d<90;this.h.banner(NAMES[r.g]+' · '+line)}
}
