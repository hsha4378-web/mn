/* ================= ئامرازەکان: قوفڵ، دۆلار، نامە، واژۆ، پاتێرن، گەڕان، بیرخستنەوە ================= */
Object.assign(IC,{lock:'<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',pen:'<path d="M3 21c4-1 5-6 8-10 2-3 6-6 8-5s-1 6-5 8c-3 2-5 0-4-3"/><path d="M13 21h8"/>',swap:'<path d="M7 4v13M3 13l4 4 4-4M17 20V7M13 11l4-4 4 4"/>',bell:'<path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.7 21a2 2 0 0 1-3.4 0"/>',finger:'<path d="M12 11v3c0 3-1 5-2 7M8 11a4 4 0 0 1 8 0c0 5-1 7-2 10M5 13v-2a7 7 0 0 1 14 0c0 3 0 5-1 8"/>',del:'<path d="M21 5H9l-6 7 6 7h12z"/><path d="M12 9l6 6M18 9l-6 6"/>'});
const FL=[['var(--tx)'],['var(--sky)'],['var(--gold)'],['var(--ok)']];
const av=(t,c,ic)=>`<div class="av" style="--c:${c||FL[sum(String(t).split(''),x=>x.charCodeAt(0))%4][0]}"><span>${ic?I(ic,22):e(String(t).trim().charAt(0)||'?')}</span></div>`;

/* --- نامە: واتسئاپ یان SMS --- */
let VIA='wa';
function wa(p,t){const v=VIA;VIA='wa';if(!wn(p))return toast('ژمارەی مۆبایلی کڕیار نییە','no');const u=v=='sms'?'sms:+'+wn(p)+'?body='+encodeURIComponent(t):'https://wa.me/'+wn(p)+'?text='+encodeURIComponent(t);if(AN&&AN.openUrl)AN.openUrl(u);else window.open(u,'_blank')}
function msgPick(t,fn){sh(`${shh(t)}<div class="acts"><button class="bt ok" onclick="cs();VIA='wa';${fn}">${I('msg')} واتسئاپ</button><button class="bt gh" onclick="cs();VIA='sms';${fn}">${I('phone')} نامەی SMS</button></div>`)}
function debtRem(id){msgPick('بیرخستنەوەی قەرز',`debtWa(${id})`)}
function setDue(id,v){const c=D.custs.find(x=>x.id==id);c.due=v;S();R();toast(v?'لە '+fd(v)+' بیرت دەخرێتەوە':'بەڵێن لابرا')}

/* --- دۆلار: نرخی 100$ بە دینار --- */
const rate=()=>(+D.shop.usd||0)/100;
const usd=x=>rate()?'≈ $'+(x/rate()).toLocaleString('en',{maximumFractionDigits:2}):'';
const usdB=i=>rate()?`<button type="button" class="chip" style="margin-top:6px;width:100%" onclick="toIqd('${i}')">$ ← دینار</button>`:'';
function toIqd(i){const x=$(i),v=+x.value||0;if(!v)return toast('نرخەکە بە دۆلار بنووسە، پاشان ئەم دوگمەیە دابگرە');x.value=Math.round(v*rate()/250)*250;x.dispatchEvent(new Event('input'));toast('$'+v+' = '+n(x.value)+' دینار')}

/* --- قوفڵ و ڕۆڵەکان: خاوەن هەموو شتێک دەبینێت، کارمەند قازانج و حساب و سڕینەوە نابینێت --- */
let ROLE='owner',_pin='',_lkm=null;
const own=()=>ROLE!='staff';
function guard(names){names.forEach(k=>{const f=window[k];if(typeof f!='function')throw new Error('guard '+k);window[k]=function(){return own()?f.apply(this,arguments):toast('ئەم کارە تەنها بۆ خاوەنی دووکانە','no')}})}
function lockShow(m){_lkm=m||{t:'کۆدەکەت بنووسە'};_pin='';lockUI();$('lock').classList.add('show');document.activeElement&&document.activeElement.blur();if(!m&&HAS('bioReady')&&localStorage.getItem('hp-bio')&&AN.bioReady())AN.bio()}
function lockUI(er){$('lock').innerHTML=`<img src="${LOGO}" alt=""><h2>${_lkm.t}</h2><div class="dots">${[0,1,2,3].map(i=>`<i class="${i<_pin.length?'on':''}"></i>`).join('')}</div><div class="er">${er||''}</div><div class="kpd">${[1,2,3,4,5,6,7,8,9].map(k=>`<button onclick="pinK('${k}')">${k}</button>`).join('')}<button aria-label="پەنجەمۆر" onclick="${_lkm.fn?'lockHide()':'AN.bio()'}" ${_lkm.fn||(localStorage.getItem('hp-bio')&&HAS('bioReady')&&AN.bioReady())?'':'style="visibility:hidden"'}>${I(_lkm.fn?'x':'finger',28)}</button><button onclick="pinK('0')">0</button><button aria-label="سڕینەوە" onclick="_pin=_pin.slice(0,-1);lockUI()">${I('del',26)}</button></div>`}
function pinK(k){if(_pin.length>=4)return;_pin+=k;lockUI();if(_pin.length<4)return;const p=_pin;setTimeout(()=>{if(_lkm.fn)return _lkm.fn(p);const r=AN.pinCheck(p);if(r=='owner'||r=='staff')unlock(r);else{_pin='';lockUI(r.startsWith('wait')?`زۆر هەڵە — ${r.split(':')[1]} چرکە چاوەڕێ بکە`:'کۆدەکە هەڵەیە')}},90)}
function unlock(r){const ch=ROLE!=r;ROLE=r;if(ch){cs();cur='home'}lockHide();R();if(r=='staff')toast('دۆخی کارمەند')}
function lockHide(){$('lock').classList.remove('show');$('lock').innerHTML='';_pin=''}
function onBio(ok){if(ok&&!_lkm.fn)unlock('owner')}
function onAway(){if(HAS('pinHas')&&AN.pinHas('owner')&&!$('lock').classList.contains('show'))lockShow()}
function lockNow(){if(HAS('pinHas')&&AN.pinHas('owner'))lockShow();else toast('سەرەتا لە ڕێکخستن کۆدێک دابنێ')}
function pinNew(role){let a='';const w=role=='staff'?'کارمەند':'خاوەن';const ask=er=>{lockShow({t:'کۆدی نوێی '+w+' (4 ژمارە)',fn:p=>{if(role=='staff'&&AN.pinCheck(p)=='owner')return ask('نابێت وەک کۆدی خاوەن بێت');a=p;lockShow({t:'هەمان کۆد دووبارە بنووسە',fn:q=>{if(q!=a)return ask('یەکیان نەگرتەوە — دووبارە');AN.pinSet(role,q);lockHide();R();toast('کۆدی '+w+' دانرا')}})}});if(er)lockUI(er)};ask()}
function pinOff(role){cf(role=='staff'?'کۆدی کارمەند لاببرێت؟':'قوفڵی ئەپ لاببرێت؟ کۆدی کارمەندیش لادەبرێت.',()=>{AN.pinSet(role,'');if(role=='owner'){AN.pinSet('staff','');localStorage.removeItem('hp-bio')}R();toast('لابرا')},'لابردن')}

/* --- واژۆ: وەک هێڵ هەڵدەگیرێت، بۆیە بچووکە و ڕوون چاپ دەبێت --- */
let _sg=null;
function sgOpen(t,cb){$('sg').innerHTML=`<div class="shh"><h3>${t}</h3><button class="ib" onclick="sgClose()">${I('x')}</button></div><p class="sub">بە پەنجە لەناو چوارگۆشەکە واژۆ بکە</p><canvas id="sgc"></canvas><div class="acts" style="margin:0"><button class="bt gh" onclick="_sg.s=[];sgDraw()">سڕینەوە</button><button class="bt ok" onclick="sgDone()">${I('check')} پەسەندکردن</button></div>`;$('sg').classList.add('show');
const c=$('sgc');c.width=c.clientWidth*2;c.height=c.clientHeight*2;_sg={s:[],cb,w:c.clientWidth,h:c.clientHeight};let on=false;const pt=v=>{const r=c.getBoundingClientRect();return[v.clientX-r.left,v.clientY-r.top]};
c.onpointerdown=v=>{on=true;try{c.setPointerCapture(v.pointerId)}catch(x){}_sg.s.push([pt(v)]);sgDraw()};c.onpointermove=v=>{if(on){_sg.s[_sg.s.length-1].push(pt(v));sgDraw()}};c.onpointerup=c.onpointercancel=()=>on=false}
function sgDraw(){const c=$('sgc'),g=c.getContext('2d');g.setTransform(2,0,0,2,0,0);g.clearRect(0,0,c.width,c.height);g.lineWidth=3;g.lineCap=g.lineJoin='round';g.strokeStyle='#000';_sg.s.forEach(l=>{g.beginPath();l.forEach((p,i)=>i?g.lineTo(p[0],p[1]):g.moveTo(p[0],p[1]));g.stroke()})}
function sgClose(){$('sg').classList.remove('show');$('sg').innerHTML='';_sg=null}
function sgDone(){const P=_sg.s.flat();if(P.length<6)return toast('هێشتا واژۆ نەکراوە','no');const xs=P.map(p=>p[0]),ys=P.map(p=>p[1]),x0=Math.min(...xs),y0=Math.min(...ys),w=Math.max(40,Math.max(...xs)-x0),h=Math.max(20,Math.max(...ys)-y0),k=300/w;
const d=_sg.s.map(l=>l.filter((p,i)=>i%2==0||i==l.length-1).map((p,i)=>(i?'L':'M')+Math.round((p[0]-x0)*k)+' '+Math.round((p[1]-y0)*k)).join('')).join('');const cb=_sg.cb;sgClose();cb({d,h:Math.round(h*k)})}
const sigSvg=s=>s&&/^[ML\d .-]+$/.test(s.d||'')?`<svg class="sgp" xmlns="http://www.w3.org/2000/svg" viewBox="-6 -6 312 ${(+s.h||100)+12}" preserveAspectRatio="xMidYMid meet"><path d="${s.d}" fill="none" stroke="#111" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg>`:'';

/* --- پاتێرنی قوفڵی مۆبایل (3×3) --- */
const PX=i=>[24+36*((i-1)%3),24+36*Math.floor((i-1)/3)];
const patSvg=(v,id)=>{const a=String(v||'').split('-').map(Number).filter(x=>x>=1&&x<=9);return `<svg class="pat ${id?'':'s'}" ${id?`id="${id}"`:''} viewBox="0 0 120 120"><polyline points="${a.map(i=>PX(i).join(',')).join(' ')}"/>${[1,2,3,4,5,6,7,8,9].map(i=>{const[x,y]=PX(i),k=a.indexOf(i);return `<circle cx="${x}" cy="${y}" r="${k>=0?9:5}" class="${k>=0?'on':''}"/>${k>=0?`<text x="${x}" y="${y+3.4}">${k+1}</text>`:''}`}).join('')}</svg>`};
function patBind(id,cb){let a=[];const go=()=>{const el=$(id),dn=v=>{a=[];mv(v)},mv=v=>{if(v.type=='pointermove'&&!v.buttons&&v.pointerType=='mouse')return;const r=$(id).getBoundingClientRect(),x=(v.clientX-r.left)/r.width*120,y=(v.clientY-r.top)/r.height*120;for(let i=1;i<=9;i++){const[c,d]=PX(i);if(!a.includes(i)&&Math.hypot(x-c,y-d)<15){const l=a[a.length-1];if(l&&(l+i)%2==0){const m=(l+i)/2,[p,q]=PX(l),[s,t]=PX(m);if(p+c==2*s&&q+d==2*t&&!a.includes(m))a.push(m)}a.push(i);cb(a.join('-'));const t2=document.createElement('div');t2.innerHTML=patSvg(a.join('-'),id);$(id).innerHTML=t2.firstChild.innerHTML}}};
el.onpointerdown=v=>{try{el.setPointerCapture(v.pointerId)}catch(x){}el.innerHTML='';const t=document.createElement('div');t.innerHTML=patSvg('',id);el.innerHTML=t.firstChild.innerHTML;cb('');dn(v)};el.onpointermove=mv};go()}

/* --- گەڕانی گشتی --- */
function find(){sh(`${shh('گەڕان لە هەموو شوێنێک')}<div class="srch"><input id="fq" placeholder="ناو، مۆبایل، IMEI، کۆد، #ژمارە..." oninput="findR()">${scanBtn("AN.scan('find')")}</div><div id="fr"></div>`);DIRTY=false;setTimeout(()=>$('fq')&&$('fq').focus(),150);findR()}
function findR(){const q=$('fq').value.trim().toLowerCase().replace(/^#/,'');if(!q){$('fr').innerHTML='<p class="sub">کڕیار، چاککردنەوە، کاڵا و پسوڵەکان پێکەوە دەگەڕێن.</p>';return}const m=(...a)=>a.join(' ').toLowerCase().includes(q),sec=(t,l,f)=>l.length?`<div class="ttl">${t}</div>${l.slice(0,8).map(f).join('')}`:'';
$('fr').innerHTML=sec('کڕیار',D.custs.filter(c=>m(c.name,c.phone)),c=>custRow(c,cDebt(c.id)))+sec('چاککردنەوە',D.reps.filter(r=>r.no==q||m(r.cust,r.phone,r.dev,r.imei,r.prob)).reverse(),repRow)+sec('کاڵا',D.items.filter(i=>m(i.name,i.sku,i.u?i.u.imei:'')),i=>`<div class="li" onclick="itemForm(${i.id})">${mAv(i)||av(i.name,'','box')}<div class="mid"><b>${e(i.name)}</b><small>${e(i.sku||i.cat)}</small></div><div class="end">${n(i.sell)}<small>${i.qty} دانە</small></div></div>`)+sec('پسوڵەی فرۆشتن',D.sales.filter(s=>s.no==q||m(s.cust,s.phone,s.items.map(x=>x.name+' '+(x.im||'')).join(' '))).reverse(),s=>`<div class="li" onclick="receipt(${s.id})">${av('','var(--sky)','receipt')}<div class="mid"><b>#${s.no} · ${e(s.cust)||'کڕیاری گشتی'}</b><small>${fd(s.date)}</small></div><div class="end">${n(s.total)}</div></div>`)||empty('search','هیچ نەدۆزرایەوە')}

/* --- سکان --- */
function scanCb(cb,v){if(!v)return;const q=/^HTA:([RS])(\d+)$/.exec(v);if(q){if(q[1]=='R'&&gR(q[2]))return repView(+q[2]);if(q[1]=='S'&&D.sales.find(s=>s.id==q[2]))return receipt(+q[2]);return toast('ئەم پسوڵەیە لەم ئەپەدا نییە','no')}
if(cb.startsWith('s:')){const el=$(cb.slice(2));if(el){el.value=v;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change'))}toast(v);return}
if(cb=='find'){if(!$('fq'))find();$('fq').value=v;return findR()}
if(cb=='sale'){const it=D.items.find(i=>i.sku&&i.sku==v&&i.qty>0)||D.items.find(i=>i.sku&&i.sku==v);if(it){const c=sum(cart,x=>x.q);addC(it.id);if(sum(cart,x=>x.q)>c)toast(it.name);return}
if(!own())return toast('ئەم کۆدە لە کاڵاکاندا نییە: '+v,'no');cf(`کۆدی «${e(v)}» لە کاڵاکاندا نییە. وەک کاڵای نوێ زیادی بکەیت؟`,()=>itemForm(0,v),'زیادکردن')}}

/* --- بیرخستنەوەی ڕۆژانە (ئاگادارکردنەوەی ئەندرۆید، کاتژمێر 10ی بەیانی) --- */
let _rt;
function syncRem(){if(!HAS('setReminders'))return;clearTimeout(_rt);_rt=setTimeout(()=>{const l=[];if(localStorage.getItem('hp-rem')){D.custs.forEach(c=>{if(c.due){const d=cDebt(c.id);if(d>0)l.push({d:c.due,t:`قەرز: ${c.name} — ${n(d)}`})}});D.reps.forEach(r=>{if(r.due&&(r.st=='in'||r.st=='work'))l.push({d:r.due.slice(0,10),t:`چاککردنەوە: ${r.dev} — ${r.cust}`})})}AN.setReminders(JSON.stringify(l))},400)}
function remTg(on){if(on)localStorage.setItem('hp-rem','1');else localStorage.removeItem('hp-rem');if(on&&HAS('askNotif'))AN.askNotif();syncRem()}
