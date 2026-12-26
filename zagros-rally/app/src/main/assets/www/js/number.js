// The numbers of the houses and the names the player gives them: plates beside the gates, touching a house, who asks for something.
// Numbers: map/sirwan/numbers.json (tools/sirwan/housenos.py), put on each house as h[16] by world.js. Names: S.names {number: name}.
// The workers tell where a plate hangs: r.no = [x, y, z, yaw, number, top of the wall] (homes.js). h: what main.js lends.
import {T} from './gfx.js';
import {auto} from './folk.js';
const $=i=>document.getElementById(i),hyp=Math.hypot,C=24,fa=n=>String(n).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),clean=s=>String(s||'').replace(/[\u0000-\u001f<>]/g,' ').replace(/\s+/g,' ').trim().replace(/^(ماڵی|ماڵ)\s+/,'').slice(0,28);
const PEN='<svg viewBox="0 0 24 24"><path d="M4 20l1-4.500L16.500 4l3.500 3.500L8.500 19zM14 6.500l3.500 3.500"/></svg>',X_='<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6L6 18"/></svg>';
export class Doors{
  constructor(h){this.h=h;this.H=null;this.G=new Map();this.N=new Map();this.t=this.up=0;this.c=null;this.B=new Map();this.at_=[1e9,1e9];this.e=$('hc');
    this.e.innerHTML=`<i></i><b></b><button data-k="k" class="kn">لە دەرگا بدە</button><button data-k="n" aria-label="ناو">${PEN}<span></span></button><button data-k="x" aria-label="داخستن" style="order:1">${X_}</button><button data-k="m" class="kn">بکە بە ماڵم</button>`;
    this.e.onclick=e=>{const b=e.target.closest('button');if(!b||!this.c)return;h.sfx('tap');if(b.dataset.k==='x')this.hide();else if(b.dataset.k==='m'){const n=this.c.n;if(h.claim(n))this.hide()}else if(b.dataset.k==='k')h.folk().knock(this.c.n);else if(!h.lives(this.c.n))this.ask(this.c.n)};
    $('hnf').onsubmit=e=>{e.preventDefault();this.keep($('hni').value)};$('hnd').onclick=()=>this.keep('');$('hnx').onclick=()=>this.close()}
  /* ── finding ── */
  set(houses){if(this.H===houses||!houses)return;this.H=houses;this.G.clear();this.N.clear();this.at_=[1e9,1e9];for(const h of houses){if(!h)continue;const n=h[16]|0;if(n)this.N.set(n,h);const r=Math.max(hyp(h[3],h[4]),hyp(h[5]/2+Math.abs(h[10]||0),h[6]/2+Math.abs(h[7]||0))*2)/2+3;for(let j=Math.floor((h[1]-r)/C);j<=Math.floor((h[1]+r)/C);j++)for(let i=Math.floor((h[0]-r)/C);i<=Math.floor((h[0]+r)/C);i++){const k=i+'_'+j,l=this.G.get(k);l?l.push(h):this.G.set(k,[h])}}}
  cell(x,z){return this.G.get(Math.floor(x/C)+'_'+Math.floor(z/C))||[]}
  loc(h,x,z){const c=Math.cos(h[2]),s=-Math.sin(h[2]),X=x-h[0],Z=z-h[1];return[X*c-Z*s,X*s+Z*c]}
  /* the house whose plot this is */
  plot(x,z,m=0){for(const h of this.cell(x,z)){if(!h[16])continue;const[a,b]=this.loc(h,x,z);if(Math.abs(a)<h[3]/2+m&&Math.abs(b)<h[4]/2+m)return h}return null}
  /* the house before whose front this point is, up to d metres off */
  front(x,z,d=2){let B=null,q=1e9;for(const h of this.cell(x,z)){if(!h[16])continue;const[a,b]=this.loc(h,x,z),o=b-h[4]/2,w=Math.abs(a)-h[3]/2;if(w<.2&&o>-.4&&o<d&&o+Math.max(0,w)<q){q=o;B=h}}return B}
  of(x,z,d=2){return this.front(x,z,d)||this.plot(x,z,.6)}
  /* the house a touch on the screen meets: along the line of sight until something solid */
  hit(sx,sy){const cam=this.h.cam(),p=new T.Vector3(sx/innerWidth*2-1,1-sy/innerHeight*2,.5).unproject(cam),o=cam.position;p.sub(o).normalize();for(let t=1;t<130;t+=t<30?.35:.7){const x=o.x+p.x*t,y=o.y+p.y*t,z=o.z+p.z*t,g=this.h.ground(x,z);if(y<g-.3)return this.of(x,z,.8);for(const h of this.cell(x,z)){const[a,b]=this.loc(h,x,z),k=h[8]===2?7.6:4.4;if(Math.abs(a-(h[10]||0))<h[5]/2&&Math.abs(b-(h[7]||0))<h[6]/2&&y<g+k)return h[16]?h:null;/* the wall round the yard */const e=Math.min(h[3]/2-Math.abs(a),h[4]/2-Math.abs(b));if(h[16]&&e>0&&e<.5&&y<g+2.3)return h}}return null}
  /* ── names ── */
  get names(){const S=this.h.S;return S.names=S.names||{}}
  /* the player's own name for it, or else the made-up one (unless those are switched off) */
  own(n){return this.names[n]||''}
  name(n){return this.h.lives(n)||this.names[n]||(this.h.S.tst.nam===false?'':auto(n))}
  short(n){const a=this.name(n);return a?'ماڵی '+a:this.num(n)}
  num(n){return'ماڵی ژمارە '+fa(n)}
  title(n){const a=this.name(n);return this.num(n)+(a?'، ماڵی '+a:'')}
  /* whose door is at this gate? */
  who(x,z){const h=this.of(x,z,2.6);return h?this.title(h[16]):''}
  /* houses with a name ask more often */
  w(x,z){const h=this.of(x,z,2.6);return h?(this.own(h[16])?3:1)*this.h.folk().weight(h[16]):1}
  gate(n){const h=this.N.get(+n);if(!h)return null;const s=-Math.sin(h[2]),c=Math.cos(h[2]),b=h[4]/2+1.4;return[h[0]+s*b,h[1]+c*b]}
  /* ── the small card ── */
  show(n,long){if(!this.N.has(n))return;const a=this.name(n),e=this.e;this.c={n,t:long?8:6,x:this.me.x,z:this.me.z};e.children[0].textContent=fa(n);e.children[1].hidden=!a;const h=this.N.get(n),me=this.me,pk=me.foot&&!me.busy&&this.h.homeless()&&!this.h.taken(n)&&this.front(me.x,me.z,4)===h;e.children[5].hidden=!pk;e.children[3].lastChild.textContent=a||pk?'':'ناوی لێ بنێ';e.children[2].hidden=!(me.foot&&!me.busy&&this.front(me.x,me.z,4)===h&&this.h.folk().can(n));if(a)e.children[1].innerHTML='',e.children[1].append('ماڵی '+a,Object.assign(document.createElement('small'),{textContent:this.h.folk().word(n)}));$('tip').hidden=true;e.hidden=false;e.style.animation='none';void e.offsetWidth;e.style.animation=''}
  hide(){this.c=null;this.e.hidden=true}
  tap(x,y){const h=this.hit(x,y);if(h){this.h.sfx('tap');this.show(h[16],1)}return!!h}
  /* ── giving a name ── */
  ask(n){if(!this.N.has(n))return;this.n=n;this.hide();$('hnt').textContent=this.num(n);const i=$('hni'),a=this.name(n);i.value=a;$('hnd').hidden=!this.own(n);this.h.open();setTimeout(()=>i.focus(),60)}
  /* another thing gets a name: the shop */
  other(title,v,f){this.fn=f;this.n=0;this.hide();$('hnt').textContent=title;const i=$('hni');this.ph=this.ph||i.placeholder;i.placeholder='ناوەکەی بنووسە';i.value=v;$('hnd').hidden=!v;this.h.open();setTimeout(()=>i.focus(),60)}
  close(){if(this.fn){this.fn=null;$('hni').placeholder=this.ph}$('hni').blur();this.h.shut(this.n)}
  keep(v){if(this.fn){const f=this.fn,a=clean(v);this.close();f(a);return}const n=this.n,a=clean(v),was=this.name(n);if(this.h.lives(n)){this.close();return}if(a&&(a!==was||this.own(n)))this.names[n]=a;else if(a);else delete this.names[n];this.h.save();this.h.sfx(a?'check':'tap');this.at_=[1e9,1e9];this.close();if(a!==was)this.h.toast(this.num(n),a?'ماڵی '+a:this.name(n)?'ئێستا ماڵی '+this.name(n):'ناوەکەی لابرا')}
  /* the houses with a name, for the page of the phone */
  html(){const L=[...new Set([...Object.keys(this.names),...this.h.folk().known().map(String)])].filter(n=>this.N.has(+n)).sort((a,b)=>this.name(a).localeCompare(this.name(b),'ckb'));return L.length?'<h3>ماڵە ناسراوەکان</h3>'+L.map(n=>`<div><i class="hn">${fa(n)}</i><p><b></b><span>${this.h.folk().word(+n)}</span></p><button data-k="hn:go:${n}">ڕێگا</button><button data-k="hn:ed:${n}" class="off" aria-label="ناو">${PEN}</button></div>`).join(''):''}
  fill(e){for(const b of e.querySelectorAll('[data-k^="hn:go"]'))b.parentNode.querySelector('b').textContent='ماڵی '+this.name(b.dataset.k.slice(6))}
  /* ── the plates ── */
  art(){const c=document.createElement('canvas');c.width=512;c.height=256;const k=c.getContext('2d');k.fillStyle='#0b3f9a';k.fillRect(0,0,512,256);k.strokeStyle='#fff';k.lineWidth=5;k.strokeRect(7,135,178,106);k.fillStyle='#fff';k.textAlign='center';k.textBaseline='middle';k.font='800 96px Vazirmatn';for(let i=0;i<10;i++)k.fillText('٠١٢٣٤٥٦٧٨٩'[i],25+i*50,66);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return new T.MeshStandardMaterial({map:t,roughness:.45})}
  board(n){const c=document.createElement('canvas');c.width=384;c.height=96;const k=c.getContext('2d');k.fillStyle='#f3efe4';k.fillRect(0,0,384,96);k.strokeStyle='#0b3f9a';k.lineWidth=6;k.strokeRect(6,6,372,84);k.fillStyle='#0a1a33';k.textAlign='center';k.textBaseline='middle';k.direction='rtl';k.font='800 60px Vazirmatn';k.fillText('ماڵی '+this.name(n),192,51,348);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;const m=new T.Mesh(new T.BoxGeometry(1.12,.28,.03),new T.MeshStandardMaterial({map:t,roughness:.6}));m.userData.a=this.name(n);m.castShadow=true;return m}
  plates(x,z){this.at_=[x,z];const P=[],U=[],I=[],Q=[],near=new Map();const quad=(q,u,w,h,v0,s)=>{const c=Math.cos(q[3]),n=Math.sin(q[3]),k=P.length/3;for(const[a,b]of[[-1,-1],[1,-1],[1,1],[-1,1]]){P.push(q[0]+c*(u+a*w/2)+n*s,q[1]+b*h/2,q[2]-n*(u+a*w/2)+c*s);Q.push(n,0,c);U.push(a<0?v0[0]:v0[2],b<0?v0[3]:v0[1])}I.push(k,k+1,k+2,k,k+2,k+3)};
    for(const o of this.h.tiles()){const L=o.r.no;if(!L||x<o.r.X-72||z<o.r.Z-72||x>o.r.X+328||z>o.r.Z+328)continue;for(let i=0;i<L.length;i+=6){if(hyp(L[i]-x,L[i+2]-z)>72)continue;const q=[L[i],L[i+1],L[i+2],L[i+3]],d=String(L[i+4]),e=.085;quad(q,0,.42,.26,[4/512,1-132/256,188/512,1-244/256],.012);for(let j=0;j<d.length;j++){const g=+d[j]*50;quad(q,(j-(d.length-1)/2)*e,.085,.188,[g/512,1-6/256,(g+50)/512,1-126/256],.015)}if(this.name(+d)){const r=hyp(L[i]-x,L[i+2]-z);const mine=this.own(+d)||this.h.lives(+d);if(mine||r<30)near.set(+d,[...q,L[i+5],r-(mine?99:0)])}}}
    /* every board is a picture of its own: only the nearest ones hang */if(near.size>20)for(const[n]of[...near].sort((a,b)=>a[1][5]-b[1][5]).slice(20))near.delete(n);
    const S=this.h.scene;if(this.M){S.remove(this.M);this.M.geometry.dispose();this.M=null}if(I.length){const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(P,3));g.setAttribute('normal',new T.Float32BufferAttribute(Q,3));g.setAttribute('uv',new T.Float32BufferAttribute(U,2));g.setIndex(I);this.M=new T.Mesh(g,this.m||(this.m=this.art()));S.add(this.M)}
    for(const[n,m]of this.B)if(!near.has(n)||m.userData.a!==this.name(n)){S.remove(m);m.geometry.dispose();m.material.map.dispose();m.material.dispose();this.B.delete(n)}
    for(const[n,q]of near)if(!this.B.has(n)){const m=this.board(n);m.position.set(q[0]+Math.sin(q[3])*.05,q[4]+.03,q[2]+Math.cos(q[3])*.05);m.rotation.y=q[3];S.add(m);this.B.set(n,m)}}
  update(dt,me){this.me=me;if(this.c){this.c.t-=dt;if(this.c.t<0||hyp(me.x-this.c.x,me.z-this.c.z)>9)this.hide()}if((this.t-=dt)>0)return;this.t=.35;this.up++;/* tiles come and go: look again now and then */if(hyp(me.x-this.at_[0],me.z-this.at_[1])>9||this.up%9===0&&(this.k_!==(this.k_=this.h.count())))this.plates(me.x,me.z);
    /* standing before a house */if(me.foot&&me.v<.4&&!me.fly){const h=this.front(me.x,me.z,3.4),n=h?h[16]:0;if(n&&n===this.s0&&n!==this.s1){this.s1=n;if(!this.c&&!me.busy)this.show(n)}this.s0=n}else{this.s0=0;if(this.s1){const h=this.front(me.x,me.z,5);if(!h||h[16]!==this.s1)this.s1=0}}}
}
