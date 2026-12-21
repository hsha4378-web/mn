/* ================= پسوڵە: بینین، چاپ، وەک وێنە، لەیبڵ ================= */
/* ستایلی پسوڵە: هەم لە شاشە، هەم لە چاپ، هەم لە وێنەی پرینتەری گەرمی بەکاردێت */
const PCSS=`.paper{background:#fff;color:#000;padding:14px 12px;font:500 13px/1.7 Vazirmatn,Tahoma,sans-serif;direction:rtl;text-align:right;box-sizing:border-box}
.paper *{box-sizing:border-box}.paper img.lg{width:84px;height:84px;border-radius:50%;display:block;margin:0 auto 4px}.paper h4{text-align:center;font-size:19px;font-weight:900;margin:0;line-height:1.5}.paper .c{text-align:center}
.paper .hr{border-top:2px dashed #000;margin:7px 0}.paper table{width:100%;border-collapse:collapse}.paper th,.paper td{padding:3px 2px;text-align:right;font-size:12.5px;border-bottom:1px solid #999;color:#000;vertical-align:top}.paper th{font-weight:800}
.paper .rw{display:flex;justify-content:space-between;gap:10px}.paper .rw b{text-align:left;font-weight:700}.paper .tt{display:flex;justify-content:space-between;font-weight:900;font-size:16px;margin:4px 0}.paper .ft{text-align:center;margin-top:8px;font-weight:600}
.paper .qrb{display:block;width:104px;height:104px;margin:8px auto 0;image-rendering:pixelated}.paper .sgp{height:60px;width:100%;border:0;border-bottom:1px solid #000;display:block}
.paper.lb{text-align:center;padding:6px 6px 8px}.paper.lb .t{font-weight:800;font-size:15px;line-height:1.4}.paper.lb .p{font-weight:900;font-size:21px;line-height:1.4}.paper.lb img{width:94%;height:44px;display:block;margin:2px auto;image-rendering:pixelated}.paper.lb .k{direction:ltr;font-size:12px;border:0;padding:0}`;
document.head.insertAdjacentHTML('beforeend','<style>'+PCSS+'#shc .paper{border:1px solid var(--ln);border-radius:12px;margin-top:8px}@media print{.paper{padding:0}}</style>');
let _ph='',_pt='',_pp='',_lb=false;
const ph=()=>`${D.shop.logo===false?'':`<img class="lg" src="${LOGO}" alt="">`}<h4>${e(D.shop.name)}</h4><div class="c" dir="ltr" style="font-weight:700">${e(D.shop.phones)}</div><div class="hr"></div>`;
const qrT=t=>{if(D.shop.qr===false||!HAS('qr'))return'';const u=AN.qr(t);return u?`<img class="qrb" src="${u}" alt=""><div class="c">بۆ دۆزینەوەی پسوڵەکە سکانی بکە</div>`:''};
function paper(t,h,acts,phone){_ph=h;_pt=t;_pp=phone||'';_lb=false;
sh(`${shh(t)}<div class="paper">${h}</div><div class="acts"><button class="bt ok" onclick="doPrint()">${I('print')} چاپ</button>${HAS('shareImage')?`<button class="bt gh" onclick="paperShare()">${I('share')} ناردن وەک وێنە</button>`:''}${acts||''}</div>`)}
const PRN=()=>{try{return JSON.parse(localStorage.getItem('hp-prn'))}catch(x){return null}};
function setPaper(){const w=D.shop.paper;document.documentElement.style.setProperty('--pw',w=='a4'?'190mm':w+'mm')}

/* HTML ـی پسوڵە دەکات بە وێنە (بۆ پرینتەری گەرمی و واتسئاپ) — نووسینی کوردی وەک خۆی دەردەچێت */
const _wait=ms=>new Promise(r=>setTimeout(r,ms));
async function paperImg(h,dots,cls){const w=dots/2,d=document.createElement('div');d.className='paper '+(cls||'');d.style.cssText=`width:${w}px;position:fixed;top:0;left:-3000px;`;d.innerHTML=h;document.body.appendChild(d);
try{if(document.fonts)await Promise.all([document.fonts.load('700 14px Vazirmatn','ک'),document.fonts.load('700 14px Vazirmatn','5')]);await Promise.all([...d.querySelectorAll('img')].map(i=>i.decode?i.decode().catch(()=>0):0));
const H=Math.ceil(d.offsetHeight)+2;d.style.cssText=`width:${w}px`;const x=new XMLSerializer().serializeToString(d);
const ff=`@font-face{font-family:Vazirmatn;font-weight:100 900;src:url(data:font/woff2;base64,${FONT64.ar}) format('woff2');unicode-range:U+0600-06FF,U+0750-077F,U+0870-08FF,U+200C-200E,U+FB50-FEFC}@font-face{font-family:Vazirmatn;font-weight:100 900;src:url(data:font/woff2;base64,${FONT64.la}) format('woff2');unicode-range:U+0000-00FF,U+2000-200B,U+2010-206F,U+20AC,U+2212}`;
const svg=`<svg xmlns="http://www.w3.org/2000/svg" width="${w*2}" height="${H*2}" viewBox="0 0 ${w} ${H}"><foreignObject x="0" y="0" width="${w}" height="${H}"><div xmlns="http://www.w3.org/1999/xhtml"><style>${ff}${PCSS}</style>${x}</div></foreignObject></svg>`;
const im=new Image();im.src='data:image/svg+xml;charset=utf-8,'+encodeURIComponent(svg);await im.decode();const c=document.createElement('canvas');c.width=w*2;c.height=H*2;const g=c.getContext('2d');
for(let k=0;k<2;k++){g.fillStyle='#fff';g.fillRect(0,0,c.width,c.height);g.drawImage(im,0,0);if(!k)await _wait(120)}return c}finally{d.remove()}}
const dotsW=()=>D.shop.paper=='58'?384:576;
async function doPrint(copies){const p=PRN();
if(p&&HAS('printRaster')&&D.shop.paper!='a4'){toast('دەچێتە پرینتەر...');try{const c=await paperImg(_ph,dotsW(),_lb?'lb':'');AN.printRaster(p.t,p.a,c.toDataURL('image/png'),copies||1,!_lb)}catch(x){toast('پسوڵەکە ئامادە نەکرا: '+x.message,'no')}return}
$('prt').innerHTML=Array(copies||1).fill(`<div class="paper ${_lb?'lb':''}" style="break-after:page">${_ph}</div>`).join('');setTimeout(()=>{if(AN&&AN.print)AN.print(D.shop.name||'HtaPhone');else window.print()},150)}
function onPrint(ok,msg){toast(ok?'چاپ کرا':'چاپ نەکرا: '+(msg||''),ok?'':'no')}
async function paperShare(){try{const c=await paperImg(_ph,720);AN.shareImage(c.toDataURL('image/jpeg',.9),_pt+' — '+D.shop.name,_pp?wn(_pp):'')}catch(x){toast('وێنەکە دروست نەکرا','no')}}

/* هەڵبژاردنی پرینتەر */
function prnPick(){sh(`${shh('پرینتەری پسوڵە')}<p class="sub">پرینتەرەکە سەرەتا لە ڕێکخستنی بلووتووسی مۆبایلەکەدا جووت (Pair) بکە، پاشان لێرە هەڵیبژێرە.</p><div id="btl" class="sub" style="padding:14px 0">گەڕان بەدوای پرینتەر...</div>
<div class="f"><label>یان پرینتەری وایفای / تۆڕ (IP)</label><div class="inb"><input id="pip" dir="ltr" inputmode="decimal" placeholder="192.168.1.100"><button class="bt sm" onclick="const v=$('pip').value.trim();if(!/^\\d+(\\.\\d+){3}(:\\d+)?$/.test(v))return toast('IP دروست نییە','no');prnSet('ip',v,v)">هەڵبژاردن</button></div></div>
<button class="bt gh w" style="margin-top:14px" onclick="localStorage.removeItem('hp-prn');cs();R()">چاپی ئاسایی ئەندرۆید بەکاربهێنە</button>`);AN.btList()}
let BT=[];
function onBt(l,err){BT=l||[];const x=$('btl');if(!x)return;x.innerHTML=err?`<span class="neg">${e(err)}</span>`:BT.map((b,i)=>`<div class="li" style="color:var(--tx)" onclick="prnSet('bt',BT[${i}].a,BT[${i}].n)">${av('','','print')}<div class="mid"><b>${e(b.n)}</b><small class="num">${e(b.a)}</small></div></div>`).join('')||'هیچ ئامێرێکی جووتکراو نییە'}
function prnSet(t,a,nm){localStorage.setItem('hp-prn',JSON.stringify({t,a,n:nm}));cs();R();toast('پرینتەر هەڵبژێردرا: '+nm)}
function prnTest(){_ph=ph()+`<div class="c"><b>تاقیکردنەوەی پرینتەر</b></div>${rw('بەروار',fd(new Date())+' · '+ft(new Date()))}${rw('پیتەکان','ڕ ڵ ێ ۆ ە ڤ پ چ ژ گ')}<div class="ft">${e(D.shop.foot)}</div>`;_lb=false;doPrint()}

/* لەیبڵی بارکۆد بۆ کاڵا */
function newSku(){let c;do{c='2'+String(Date.now()).slice(-7)+p2(Math.floor(Math.random()*100))}while(D.items.some(i=>i.sku==c));return c}
function labelForm(id){const it=D.items.find(i=>i.id==id);if(!it)return;if(!it.sku){it.sku=newSku();S()}
const b=HAS('barcode')?AN.barcode(it.sku):'';_ph=`<div class="t">${e(it.name)}</div>${b?`<img src="${b}" alt="">`:''}<div class="k">${e(it.sku)}</div><div class="p">${n(it.sell)} IQD</div>`;_lb=true;
sh(`${shh('لەیبڵی کاڵا')}<div class="paper lb">${_ph}</div>${b?'':'<p class="sub neg">ئەم کۆدە ناکرێت بە بارکۆد — تەنها پیتی ئینگلیزی و ژمارە بەکاربهێنە.</p>'}<div class="f"><label>چەند دانە چاپ بکرێت؟</label><input id="lbn" type="number" inputmode="numeric" value="${Math.max(1,Math.min(50,it.qty))}"></div><button class="bt ok w" style="margin-top:14px" onclick="doPrint(Math.max(1,Math.min(100,+$('lbn').value||1)))">${I('print')} چاپکردنی لەیبڵ</button>`)}
