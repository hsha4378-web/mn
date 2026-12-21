/* ================= وێنە، دەنگ، سکانی بارکۆد، باکئەپی تەواو (وەشانی ٥) ================= */
Object.assign(IC,{cam:'<path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/>',
img:'<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8.5" cy="8.5" r="1.5"/><path d="M21 15l-5-5L5 21"/>',
mic:'<rect x="9" y="2" width="6" height="12" rx="3"/><path d="M19 10v2a7 7 0 0 1-14 0v-2M12 19v3"/>',
play:'<path d="M7 4v16l13-8z"/>',stop:'<rect x="6" y="6" width="12" height="12" rx="2"/>',
scan:'<path d="M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M7 8v8M10 8v8M14 8v8M17 8v8"/>',
share:'<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"/>'});
const HAS=f=>!!(AN&&AN[f]);
const MOK=f=>/^[\w.-]+$/.test(f||'');
const MU=f=>'https://htamedia.local/'+encodeURIComponent(f);
const fmtD=s=>Math.floor((s||0)/60)+':'+p2((s||0)%60);
let MD=[],MK=null,MOPT={},_rec=null,_play='',_mv=null;
const MT={rep:()=>D.reps,item:()=>D.items,exp:()=>D.exps,cust:()=>D.custs,led:()=>D.led};
function MO(k,id){if(k=='new')return{media:MD};const a=MT[k]&&MT[k]();return a?a.find(x=>x.id==id):null}
function ML(k,id){const o=MO(k,id);if(!o)return[];if(!Array.isArray(o.media))o.media=[];return o.media}
const mImgs=o=>(o&&o.media||[]).filter(m=>m.t=='img'&&MOK(m.f));
const mImg=o=>{const m=mImgs(o)[0];return m?MU(m.f):''};
const mAv=o=>{const u=mImg(o);return u?`<img class="av" src="${u}" loading="lazy" alt="">`:''};
const scanBtn=fn=>HAS('scan')?`<button type="button" class="ib" onclick="${fn}" title="سکان">${I('scan',20)}</button>`:'';
const mCount=()=>mUsed().length;
function mSave(k){if(k!='new')S()}

/* بەشی وێنە و دەنگ بۆ هەر فۆرمێک */
function MB(k,id,opt){if(!HAS('takePhoto'))return'';opt=opt||{};MOPT[k]=opt;id=id||0;const l=ML(k,id),imgs=l.filter(m=>m.t=='img');
return `<div class="mb" id="mb-${k}">${opt.t?`<label>${opt.t}</label>`:''}<div class="mbg">${l.map((m,i)=>!MOK(m.f)?'':m.t=='aud'
?`<button type="button" class="mau ${_play==m.f?'on':''}" data-f="${m.f}" onclick="AN.play('${m.f}')">${I(_play==m.f?'stop':'play',16)}<span>${fmtD(m.dur)}</span><i onclick="event.stopPropagation();mDel('${k}',${id},${i})">${I('x',14)}</i></button>`
:`<img class="mth" src="${MU(m.f)}" loading="lazy" alt="" onclick="mView('${k}',${id},${i})">`).join('')}</div>
<div class="mbb"><button type="button" class="bt sm gh" onclick="mCam('${k}',${id})">${I('cam',16)} وێنەگرتن</button><button type="button" class="bt sm gh" onclick="mPick('${k}',${id})">${I('img',16)} گالەری</button>${opt.aud?`<button type="button" class="bt sm gh" onclick="mRec('${k}',${id})">${I('mic',16)} دەنگ</button>`:''}${opt.send&&imgs.length?`<button type="button" class="bt sm ok" onclick="mSend('${k}',${id})">${I('share',16)} ناردن بۆ کڕیار</button>`:''}</div>
<div class="mrec" id="mrec-${k}"></div></div>`}
function mRef(k,id){const b=$('mb-'+k);if(b)b.outerHTML=MB(k,id,MOPT[k])}

/* وێنە */
function onMediaErr(){if(_rec)mRecUI(null)}

/* دەنگ */
function mRec(k,id){if(_rec)return;MK={k,id};_rec={k,id,t0:0,iv:0};$('mrec-'+k).innerHTML=`<span class="dot"></span><b>…</b>`;AN.recStart()}
function mRecUI(on){if(!_rec)return;const box=$('mrec-'+_rec.k);if(!on){clearInterval(_rec.iv);if(box)box.innerHTML='';_rec=null;return}
_rec.t0=Date.now();const tick=()=>{const b=$('mrec-'+(_rec&&_rec.k));if(b&&b.querySelector('b'))b.querySelector('b').textContent=''+fmtD(Math.floor((Date.now()-_rec.t0)/1000))};
if(box)box.innerHTML=`<span class="dot"></span><b>0:00</b><button type="button" class="bt sm ok" onclick="AN.recStop()">${I('check',16)} پاشەکەوت</button><button type="button" class="ib" onclick="AN.recCancel()">${I('x',16)}</button>`;_rec.iv=setInterval(tick,500)}
function onRec(st,data){if(st=='start')return mRecUI(true);const r=_rec;mRecUI(null);if(st!='done'||!r)return;
let o;try{o=JSON.parse(data)}catch(x){return}const ob=MO(r.k,r.id);if(!ob)return;const m={t:'aud',f:o.f,dur:o.dur,d:new Date().toISOString()};if(r.k=='rep')m.st=ob.st;ML(r.k,r.id).push(m);mSave(r.k);mRef(r.k,r.id);if(r.k=='new')draftS();toast('دەنگ پاشەکەوت کرا')}
function onPlay(f){_play=f;document.querySelectorAll('.mau').forEach(b=>{const on=b.dataset.f==f;b.classList.toggle('on',on);b.firstElementChild.outerHTML=I(on?'stop':'play',16)})}
function mStop(){if(!HAS('recCancel'))return;if(_rec)AN.recCancel();if(_play)AN.stopPlay()}

/* سڕینەوە */
function mDel(k,id,i){const l=ML(k,id),m=l[i];if(!m||!confirm(m.t=='aud'?'ئەم دەنگە بسڕدرێتەوە؟':'ئەم وێنەیە بسڕدرێتەوە؟'))return;if(_play==m.f)AN.stopPlay();AN.delMedia(m.f);l.splice(i,1);mSave(k);mRef(k,id);return true}

/* پیشاندانی وێنە بە پڕی شاشە */
const STN={in:'لە کاتی وەرگرتن',work:'لە کاتی چاککردن',ready:'دوای چاککردن',done:'لە کاتی دانەوە',cancel:'دوای هەڵوەشاندنەوە'};
function mView(k,id,i){const l=ML(k,id),ix=l.map((m,j)=>m.t=='img'&&MOK(m.f)?j:-1).filter(j=>j>=0);if(!ix.length)return;if(!ix.includes(i))i=ix[0];_mv={k,id,i};
const m=l[i],p=ix.indexOf(i),ph=mPhone(k,id),dd=m.d?fd(m.d)+' · '+ft(m.d):'';
$('mv').innerHTML=`<div class="mvt"><button class="ib" onclick="mvClose()">${I('x')}</button><div>${p+1} / ${ix.length}${dd?' · '+dd:''}${m.st&&STN[m.st]?' · '+STN[m.st]:''}</div></div>
<div class="mvi"><img src="${MU(m.f)}" alt="">${ix.length>1?`<button class="nav r" onclick="mView('${k}',${id},${ix[(p-1+ix.length)%ix.length]})">${I('fwd')}</button><button class="nav l" onclick="mView('${k}',${id},${ix[(p+1)%ix.length]})">${I('back')}</button>`:''}</div>
<div class="mvb"><button class="bt ok" onclick="AN.share(JSON.stringify(['${m.f}']),'',${ph?`'${ph}'`:"''"})">${I('share',18)} ${ph?'واتسئاپ بۆ کڕیار':'ناردن'}</button>${ph?`<button class="bt gh" onclick="AN.share(JSON.stringify(['${m.f}']),'','')">${I('share',18)} ناردن بە...</button>`:''}<button class="bt no" onclick="if(mDel('${k}',${id},${i}))mvClose()">${I('trash',18)}</button></div>`;
$('mv').classList.add('show')}
function mvClose(){$('mv').classList.remove('show');$('mv').innerHTML='';_mv=null}
function mPhone(k,id){const o=MO(k,id);if(!o)return'';const p=k=='rep'?o.phone:k=='cust'?o.phone:k=='led'?(D.sups.find(s=>s.id==o.sid)||{}).phone:'';return wn(p)}

/* ناردنی هەموو وێنەکان بۆ واتسئاپی کڕیار */
function mSend(k,id){const o=MO(k,id),f=mImgs(o).map(m=>m.f);if(!f.length)return;let t='';
if(k=='rep')t=`سڵاو ${o.cust} 👋\nوێنەکانی مۆبایلەکەت (${o.dev}) — پسوڵەی #${o.no}\nدۆخ: ${ST[o.st]}\n${D.shop.name} — ${D.shop.phones}`;
else if(k=='cust')t=`${D.shop.name}`;AN.share(JSON.stringify(f),t,mPhone(k,id))}

/* سکانی بارکۆد / QR / IMEI */
function scanTo(inp){AN.scan('s:'+inp)}

/* خەرجی: بینینی وردەکاری لەگەڵ وێنەی وەسڵ */
function expView(id){const x=D.exps.find(z=>z.id==id);if(!x)return;sh(`${shh(''+e(x.cat))}<div class="ig"><div><span>بڕ</span><b class="neg">${n(x.amt)} IQD</b></div><div><span>بەروار</span><b>${fd(x.date)}</b></div>${x.desc?`<div class="full"><span>وەسف</span><b>${e(x.desc)}</b></div>`:''}</div>${MB('exp',id,{t:'وێنەی وەسڵ / فاکتۆرە'})}<div class="acts"><button class="bt no" onclick="delX(${id})">${I('trash')} سڕینەوە</button><button class="bt gh" onclick="cs()">داخستن</button></div>`)}

function onZipDone(ok){if(ok)bkDone()}

/* دەستپێک: باکئەپی خۆکاری ڕۆژانە و پاککردنەوەی وێنەی بێ‌خاوەن */
/* ئەگەر ئەندرۆید لە کاتی کامیرادا ئەپەکە دابخات، MK دەمێنێتەوە و وێنەکە دەگەڕێتەوە شوێنی خۆی */
function mKeep(k,id){MK={k,id,fm:FM};localStorage.setItem('hp-mk',JSON.stringify(MK));if(FM=='rep')draftS()}
function mCam(k,id){if(_rec)return;mKeep(k,id);AN.takePhoto('m')}
function mPick(k,id){if(_rec)return;mKeep(k,id);AN.pickImage('m')}
function mediaCb(cb,f){if(cb!='m')return;let lost=false;if(!MK){try{MK=JSON.parse(localStorage.getItem('hp-mk'))}catch(x){}lost=true}localStorage.removeItem('hp-mk');if(!MK)return;const {k,id}=MK;
if(lost){if(k=='new'){if(MK.fm!='rep')return;repNew()}else if(k=='rep')repView(id)}
const o=MO(k,id);if(!o)return;const m={t:'img',f,d:new Date().toISOString()};if(k=='rep')m.st=o.st;ML(k,id).push(m);mSave(k);mRef(k,id);if(k=='new')draftS();toast('وێنە زیاد کرا')}
const recBusy=()=>{if(_rec)toast('سەرەتا تۆماری دەنگەکە پاشەکەوت بکە','no');return!!_rec};
const mUsed=()=>{const l=[];Object.keys(MT).forEach(k=>MT[k]().forEach(o=>(o.media||[]).forEach(m=>l.push(m.f))));const d=draft();if(d)(d.media||[]).forEach(m=>l.push(m.f));return l.concat(MD.map(m=>m.f))};
