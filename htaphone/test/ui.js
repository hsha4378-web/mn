const {chromium}=require('playwright');const fs=require('fs');const A=require('path').resolve(__dirname,'../app/src/main/assets/index.html'),OUT=fs.mkdtempSync(require('os').tmpdir()+'/hta-');fs.mkdirSync(OUT+'/shots');
// تاقیکردنەوەی ڕووکار: node test/ui.js (Playwright ی پێویستە)، وێنەکان لە OUT دادەنرێن
(async()=>{const x=await chromium.launchPersistentContext(fs.mkdtempSync(OUT+'/prof-'),{viewport:{width:393,height:851},deviceScaleFactor:1});const b=x;const p=await x.newPage();
const errs=[];p.on('pageerror',e=>errs.push(e.stack.slice(0,300)));p.on('console',m=>m.type()=='error'&&errs.push(m.text()));p.on('dialog',d=>d.accept());
const img=fs.readFileSync(require('path').resolve(__dirname,'../app/src/main/res/mipmap-xxxhdpi/ic_launcher.png'));await p.route('https://htamedia.local/**',r=>r.fulfill({body:img,contentType:'image/png'}));
await p.addInitScript(()=>{let c=0;window.__c=[];const L=k=>(...a)=>{__c.push([k,...a])};const ls=localStorage;window.Android={statusBar(){},saveFile:L('save'),print:L('print'),openUrl:L('url'),copy(){},share:L('share'),delMedia(){},
loadData:()=>ls.getItem('NAT')||'',saveData:t=>{ls.setItem('NAT',t);return true},takePhoto:cb=>setTimeout(()=>mediaCb(cb,'IMG_'+(++c)+'.jpg'),20),pickImage(){},recStart:()=>setTimeout(()=>onRec('start'),10),recStop:()=>onRec('done','{"f":"A.m4a","dur":7}'),recCancel:()=>onRec('cancel'),play(){},stopPlay(){},scan:cb=>setTimeout(()=>scanCb(cb,window.__scan),10),
exportZip(){},shareZip(){},importZip(){},autoBackup:L('auto'),backupAs:L('bk'),cleanMedia(){},setReminders:L('rem'),askNotif(){},qr:()=>'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAAAAACoWZBhAAAAGklEQVR4nGP4DwQMIPwfhBlgHBQZGCAjA2IBAK2XJ9kAAAAASUVORK5CYII=',barcode:()=>'',printRaster:L('ras'),shareImage:L('shi'),btList:()=>onBt([{n:'XP-P323B',a:'00:11:22:33:44:55'}]),
pinHas:r=>!!ls.getItem('P'+r),pinSet:(r,p)=>p?ls.setItem('P'+r,p):ls.removeItem('P'+r),pinCheck:p=>ls.getItem('Powner')==p?'owner':ls.getItem('Pstaff')==p?'staff':'',bioReady:()=>false,bio(){},ready(){}}});
await p.goto('file://'+A);const ev=s=>p.evaluate(s),w=t=>p.waitForTimeout(t);const shot=async(n,h)=>{await w(260);await ev("$('toast').className=''");await w(230);await p.screenshot({path:OUT+'/shots/v6-'+n+'.png'});const o=await ev("document.documentElement.scrollWidth-innerWidth");if(o>0)errs.push(n+' overflow '+o)};
const eq=(a,b,m)=>{if(JSON.stringify(a)!==JSON.stringify(b))errs.push('ASSERT '+m+': '+JSON.stringify(a)+' != '+JSON.stringify(b))};
await shot('empty');
// v5-format data loads
await ev(`(()=>{const T=k=>addDays(td(),-k),I2=(d)=>new Date(d+'T11:00').toISOString();
['گڵاسی iPhone 13|6291041500213|1500|5000|24','کڤەری سیلیکۆنی A54||2000|6000|2','چارجەری 25W سامسۆنگ|8806092|9000|15000|11','کابڵی Type-C|77001|1000|3000|40','ئێرپۆد پرۆ|99120|22000|35000|0','پاوەربانک 20000|5512|14000|25000|6'].forEach((l,i)=>{const[a,s,b,p,q]=l.split('|');D.items.push({id:uid(),name:a,cat:D.cats[i%5],sku:s,buy:+b,sell:+p,qty:+q,min:3})});
D.custs.push({id:1,name:'ڕێبوار ئەحمەد',phone:'07501234567',due:T(0)},{id:2,name:'هێمن عومەر',phone:'07701112233'});
[[6,140000,0],[5,95000,0],[4,210000,60000],[3,60000,0],[2,175000,0],[1,120000,0],[0,86000,25000]].forEach(([k,t,o],i)=>D.sales.push({id:uid(),no:i+1,date:I2(T(k)),cid:o?1:0,cust:o?'ڕێبوار ئەحمەد':'',phone:'',items:[{id:1,name:'چارجەری 25W سامسۆنگ',q:2,p:t/2,c:t/3}],disc:0,total:t,t0:t,cost:t*2/3,pay:'cash',debt:!!o,paid:t-o,pd:t-o,war:0}));
D.reps.push({id:51,no:1,date:I2(T(9)),cust:'هێمن عومەر',phone:'07701112233',dev:'Galaxy A54',prob:'شاشە',imei:'',pass:'',acc:'',est:60000,st:'done',dd:I2(T(5)),parts:[],pm:[{date:T(5),amt:60000,m:'cash'}],price:60000,war:30,cid:2},{id:52,no:2,date:I2(T(2)),cust:'سۆران',phone:'0750',dev:'iPhone 11',prob:'باتری',est:35000,st:'work',due:T(1)+'T17:00',pm:[],parts:[],price:0},{id:53,no:3,date:I2(T(1)),cust:'شیلان',phone:'0750',dev:'Redmi Note 12',prob:'شەحن ناکات',est:20000,st:'ready',pm:[],parts:[],price:0});D.shop.usd=140000;S();R()})()`);
await shot('home');await p.evaluate(()=>scrollTo(0,560));await shot('home2');
eq(await ev("cashDay(td()).net"),61000,'cash');
// intake
await ev("scrollTo(0,0);repNew()");await p.fill('#rn','کاروان');await p.fill('#rp','07701112233');await w(50);eq(await ev("$('wch').textContent.includes('گەرەنتی ماوە')"),true,'warranty');await p.fill('#rd','iPhone 13 Pro');await p.fill('#rpr','شاشە شکاوە');await p.fill('#re','50');
await ev("toIqd('re')");eq(await ev("$('re').value"),'70000','usd');await ev("window.__scan='356789101112131';scanTo('ri')");await w(60);await shot('intake');
await p.click('#rck button:nth-child(1)');await p.click('#rck button:nth-child(1)');await p.click('#rck button:nth-child(2)');
await p.evaluate(()=>$('rpt').scrollIntoView({block:'center'}));const bx=await (await p.$('#rpt')).boundingBox();const P=i=>[bx.x+bx.width*(24+36*((i-1)%3))/120,bx.y+bx.height*(24+36*Math.floor((i-1)/3))/120];await p.mouse.move(...P(1));await p.mouse.down();await p.mouse.move(...P(3),{steps:9});await p.mouse.move(...P(5),{steps:6});await p.mouse.move(...P(8),{steps:6});await p.mouse.up();eq(await ev('RF.pt'),'1-2-3-5-8','pattern');
await ev("mCam('new',0)");await w(60);await shot('intake2');
// kill + restore draft
for(let q=0;q<6;q++){await p.reload();await w(300);if(await p.evaluate(()=>localStorage.length))break}await ev("repNew()");eq(await ev("[$('rn').value,RF.pt,MD.length,RF.ck[0]]"),['کاروان','1-2-3-5-8',1,2],'draft');
await ev("sgOpen('واژۆی کڕیار',s=>{RF.sig=s;$('rsg').innerHTML=sigSvg(s)})");await w(100);await p.mouse.move(60,300);await p.mouse.down();for(let i=0;i<30;i++)await p.mouse.move(60+i*9,300+60*Math.sin(i/2.5));await p.mouse.up();await shot('sign');await ev("sgDone()");
await ev("repSave()");await shot('ticket');const rid=await ev("D.reps[D.reps.length-1].id");eq(await ev("D.reps[D.reps.length-1].no"),4,'no');eq(await ev("draft()"),null,'draft cleared');
await ev("localStorage.setItem('hp-prn','{\"t\":\"bt\",\"a\":\"x\",\"n\":\"XP\"}');doPrint()");await w(1500);let r=await ev("__c.filter(x=>x[0]=='ras').pop()");fs.writeFileSync(OUT+'/shots/v6-raster80.png',Buffer.from(r[3].split(',')[1],'base64'));
await ev("D.shop.paper='58';doPrint()");await w(1200);r=await ev("__c.filter(x=>x[0]=='ras').pop()");fs.writeFileSync(OUT+'/shots/v6-raster58.png',Buffer.from(r[3].split(',')[1],'base64'));await ev("D.shop.paper='80'");
await ev(`repView(${rid})`);await shot('repview');await ev(`repSt(${rid},'ready')`);await w(500);await ev(`repView(${rid});$('fdebt').click()`);await p.fill('#fp','70000');await p.fill('#fpn','20000');await ev(`repGive(${rid})`);eq(await ev(`rOwe(gR(${rid}))`),50000,'rep debt');
// used
await ev("cs();usedNew()");await p.fill('#um','iPhone 12');await p.fill('#us','128GB');await p.fill('#ui','490154203237518');await p.fill('#uf','ئازاد');await p.fill('#uby','300000');await p.fill('#usl2','380000');await shot('usednew');await ev("usedSave()");await shot('contract');
eq(await ev("cashDay(td()).buy"),300000,'buy');await ev("cs();go('used')");await shot('used');await ev("go('sale');window.__scan='490154203237518';AN.scan('sale')");await w(80);await ev("addC(D.items[0].id)");await shot('sale');await ev("checkout()");await shot('checkout');await ev("done()");await shot('receipt');
eq(await ev("[D.items.filter(i=>i.u)[0].qty,L.sale().includes('iPhone 12')]"),[0,false],'used sold');await ev("cs();F.us='out';go('used');usedView(D.items.filter(i=>i.u)[0].id)");await shot('usedview');
await ev(`cs();window.__scan='HTA:R${rid}';AN.scan('find')`);await w(80);eq(await ev("$('shc').textContent.includes('iPhone 13 Pro')"),true,'qr');
await ev("cs();find()");await p.fill('#fq','iphone');await shot('find');for(const g of ['reps','debts','items','more','acc','set','hist','sups']){await ev(`cs();go('${g}')`);await shot('p-'+g)}
await ev("scrollTo(0,900)");await shot('p-set2');await ev("go('debts');stmt(1)");await shot('stmt');await ev("labelForm(D.items[1].id)");await shot('label');
// lock
await ev("cs();pinNew('owner')");for(const s of ['1234','1234'])for(const k of s){await ev(`pinK('${k}')`);await w(260)}await ev("pinNew('staff')");for(const s of ['5678','5678'])for(const k of s){await ev(`pinK('${k}')`);await w(260)}
for(let q=0;q<6;q++){await p.reload();await w(300);if(await p.evaluate(()=>localStorage.length))break}await shot('lock');for(const k of '5678'){await ev(`pinK('${k}')`);await w(260)}eq(await ev("[ROLE,$('lock').classList.contains('show')]"),['staff',false],'staff');eq(await ev("$('m').textContent.includes('قازانج')"),false,'hidden profit');await ev("go('acc')");eq(await ev('cur'),'home','acc blocked');await shot('staff');await ev("go('more')");await ev("lockNow()");for(const k of '1234'){await ev(`pinK('${k}')`);await w(260)}
await ev("TH='dark';theme();go('home')");await shot('dark');await ev(`repView(${rid})`);await shot('dark2');await ev("cs();go('acc')");await shot('dark3');
await p.setViewportSize({width:1000,height:700});await ev("TH='light';theme();go('home')");await shot('tablet');await p.setViewportSize({width:320,height:640});for(const g of ['home','sale','acc','set'])
{await ev(`go('${g}')`);await shot('s-'+g)}
eq(await ev("(()=>{localStorage.removeItem('NAT');return readDB().reps.length})()"),4,'fallback');
console.log(await ev("JSON.stringify(__c.filter(x=>x[0]=='rem').pop())"));console.log('ERRS',errs,OUT);await b.close();process.exit(errs.length?1:0)})();
