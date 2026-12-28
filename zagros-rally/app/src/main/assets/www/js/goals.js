// The long goals: what has been done over the whole life of the game is counted (career.js count()), and each goal that is reached brings money and a name. Kept in S.career.tot / .ach.
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
/* [counter, how many (three steps), name, what is counted, reward of the first step] */
export const GOAL=[
  ['cargo',[3,15,50],'کاروانچی','بارم گەیاندە شارێکی تر',250],['sight',[3,8,14],'گەشتیار','شوێنی ناسراوم بینی',200],
  ['amb',[5,25,100],'فریاگوزار','نەخۆشم گەیاند',200],['taxi',[10,50,200],'شۆفێری شار','نەفەرم گەیاند',150],['bus',[5,25,80],'پاسەوانی کات','گەشتی پاسم کرد',150],['post',[5,25,80],'دەستی سووک','کارتۆنم گەیاند',150],
  ['cam',[5,20,60],'چاوی شار','کامێرام دانا',200],['help',[5,25,80],'پیاوچاک','یارمەتیم دا',150],['plough',[3,12,40],'جووتیار','زەویم بۆ دراوسێ کێڵا',150],['crop',[3,15,50],'خاوەن کێڵگە','بەرهەمم دروێنە کرد',200],
  ['milk',[100,1000,5000],'شیرەمەنی سیروان','لیتر شیرم دۆشی',150],['egg',[50,300,1500],'مریشکدار','هێلکەم کۆکردەوە',120],['graze',[2,10,40],'شوان','جار مێگەلم لەوەڕاند',200],['wolf',[1,5,20],'گورگ ڕاوێن','گورگم ڕاونا',200],
  ['shop',[1000,10000,60000],'بازرگان','فرۆشم لە دوکانەکانم کرد',250],['send',[5,25,80],'گەیاندن تا بەردەرگا','داواکاریم بۆ ماڵان برد',200],['cars',[1,6,20],'وەستای سەیارە','سەیارەم چاک کرد و فرۆشت',300],
  ['wish',[3,15,50],'منداڵی باش','داوای خێزانم جێبەجێ کرد',150],['meal',[3,15,50],'سەر سفرە','جار لەگەڵ خێزان نانم خوارد',120],['mate',[3,12,40],'هاوڕێی گیانی','جار ئارامم برد',150],
  ['bake',[3,15,60],'وەستای نان','نانم بۆ نانەواخانە کرد',150],['pig',[3,15,50],'کۆترباز','کۆترەکانم فڕاند',150],
  ['ride',[1,5,25],'دڵشاد','سواری یارییەکانی شاری یاری بووم',100],
  ['story',[1,2,4],'گێڕەرەوە','چیرۆکم تەواو کرد',300],['good',[5,30,120],'کاری بێ خەوش','کارم بە ٩٥٪ یان باشتر تەواو کرد',250],['km',[20,100,400],'گەڕیدە','کیلۆمەترم لێخوڕی',150]];
const RANK=['','برۆنزی','زیوی','زێڕین'],MUL=[0,1,4,12],COL=['#6d7782','#c98b57','#cfd6dc','#ffc93a'];
export class Goals{
  constructor(h){this.h=h;if(h.pub)GOAL.splice(GOAL.findIndex(g=>g[0]==='cam'),1);this.t=0}
  get C(){const C=this.h.career();if(!C.tot){C.tot={};for(const k in C.n)C.tot[k==='farm'?'plough':k]=C.n[k]}C.ach=C.ach||{};return C}
  have(k){return k==='km'?this.h.km():this.C.tot[k]||0}
  add(k,n){const C=this.C;C.tot[k]=(C.tot[k]||0)+n;this.t=0}
  check(){const C=this.C,h=this.h;for(const[k,S,n,,p]of GOAL){const l=C.ach[k]||0;if(l<3&&this.have(k)>=S[l]){C.ach[k]=l+1;const v=p*MUL[l+1];h.earn(v);h.sfx('buy');h.toast('🏅 '+n+' · '+RANK[l+1],'+'+h.ku(v));h.save();return}}}
  update(dt){if((this.t-=dt)<0){this.t=3;if(!this.h.quiet())this.check()}}
  html(){const C=this.C;let m=0;for(const k in C.ach)m+=C.ach[k];return`<h3>ئامانجەکانم · ${fa(m)} لە ${fa(GOAL.length*3)} مەدالیا</h3>`+GOAL.map(([k,S,n,t,p])=>{const l=C.ach[k]||0,v=Math.floor(this.have(k)),a=S[Math.min(l,2)];return`<p class="${l>2?'ok':''}"><span><u class="md" style="background:${COL[l]}"></u>${n}<small>${fa(a)} ${t}</small></span><i><u style="width:${Math.min(1,v/a)*100}%;background:${COL[Math.min(3,l+1)]}"></u></i><b>${l>2?'تەواو':fa(Math.min(v,a))+'/'+fa(a)}</b><em>${l>2?RANK[3]:this.h.ku(p*MUL[l+1])}</em></p>`}).join('')}
}
