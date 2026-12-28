// The main story: «The key of three towns». The grandfather left a locked chest; its three keys are with three old friends in Sirwan, Halabja and Khurmal. On the way the player learns
// everything the game has: a house, hens, jobs, a shop, the road between the towns. Everybody in it is invented. Built on js/story.js; kept in S.saga {n step, b counters at its start, pk choices, d done, let letters read}.
// h: what Story gets, and also tot (the counters of js/goals.js), home, shop, seen, calm, letter, car (see SAGA in main.js).
import {Story} from './story.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
export const PRIZE=8000,CAR='ute',CARPAY=2500;
const JOBS=['taxi','bus','amb','post','help','plough','cargo','cam'];
/* where the people stand: beside the road next to these places */
const OLD=[-241.2,-206.9],SMITH=[-60,-300],HAL=[4225,8512],HAL2=[2920,6773],DOC=[3600,7600],KHU=[8962,-5465],COW=[8763,-4993],TREE=[-364,-586];
/* the letters: they open before the step with the same number (let) */
export const LETTER=[
  ['نامەکەی باپیرم','ئازیزەکەم،\n\nئەگەر ئەم نامەیە دەخوێنیتەوە، من چوومەتە سەفەرێکی دوور. سندوقێکم بۆت بەجێ هێشتووە، بەڵام داخراوە.\n\nسێ کلیلی هەیە و هەر یەکەی لای هاوڕێیەکی کۆنمە: یەکێک لە سیروان، یەکێک لە هەڵەبجە و یەکێک لە خورماڵ. کلیلەکە بە پارە نادەن، بە متمانە دەیدەن.\n\nسەرەتا بچۆ چایخانەکە، لای مام سالار.\n\nباپیرت، یوسف'],
  ['بەشی دووەم · کابرای دەوڵەمەند','لە پشتی کلیلەکە بە خەتی باپیرم نووسراوە:\n\n«کوڕی یەکێک لە هاوڕێکانم هەمیشە وای زانیوە سندوقەکە پڕ لە زێڕە. لێی مەترسە، بەڵام چاوت لێی بێت. تووڕەیی ئەو لە خەمەوە هاتووە.»'],
  ['بەشی سێیەم · هەڵەبجە','ئازیزەکەم،\n\nڕێگای هەڵەبجە درێژە. من بە بارهەڵگرێکی کۆن سەد جار پێیدا ڕۆیشتووم.\n\nمام کەریم لە بازاڕە. ئەو کەسەیە کە لە سەختترین ڕۆژدا دەستی گرتم. ئەگەر داوای شتێکی لێت کرد، بۆی بکە.'],
  ['بەشی چوارەم · خورماڵ','ئازیزەکەم،\n\nدایە ئامینە هەموو چیرۆکەکە دەزانێت. قسەی کەمە و چاوی تیژە.\n\nکە گەیشتیتە خورماڵ، بە پەلە مەڕۆ. لە کانییەکان ئاو بخۆرەوە و سەیری چیاکان بکە.'],
  ['بەشی کۆتایی · سندوقەکە','سێ کلیلەکەم لەلایە.\n\nدایە ئامینە وتی: «سندوقەکە لە ژێر دار تووە گەورەکەی سیروانە، لەو شوێنەی کە هەر سێکیان بە منداڵی یارییان دەکرد.»'],
  ['ناو سندوقەکە','نە زێڕ و نە پارە.\n\nوێنەیەکی کۆنی سێ هاوڕێ لە بەردەم بارهەڵگرێک، سوێچێک، و نامەیەک:\n\n«ئازیزەکەم، گەنجەکە ئەو ڕێگایە بوو کە پێیدا هاتیت. ئێستا ماڵت هەیە، کارت هەیە و لە هەر سێ شارەکە کەسێک ناوت دەزانێت. کاروانەکەم لە سەر ڕێگا جێ مەهێڵە.»']];
/* one line for each talk */
const L=[
  /*0*/'تۆ منداڵەکەی یوسفیت؟ چاوەکانت هەر چاوی ئەون! کلیلی یەکەم لای وەستا عومەرە. بەڵام سەرەتا ماڵێک بۆ خۆت دابنێ، کەسێک کە ماڵی نەبێت ڕێگاش نادۆزێتەوە.',
  /*1*/'هێلکەی مریشکەکانی یوسف! تامی هەر ئەو تامەیە. ئێستا گوێ بگرە: وەستا عومەر تەمبەڵی خۆش ناوێت. کەمێک کار بکە، پاشان بچۆ لای.',
  /*2*/'بیستم کارت کردووە و کەس گلەیی نەبوو. باپیرت سی ساڵ لەمەوبەر ئەم کلیلەی دایە دەستم و وتی: بیدە بەو کەسەی دەستی ڕەق بووە بە کار. فەرموو، هی تۆیە.',
  /*3*/'من سەروەرم. ئەو کلیلە بۆ تۆ هیچ نییە، بەڵام من پێنج سەد کۆینی پێ دەدەم. بیر بکەرەوە، پارەی ئاسانە!',
  /*4*/'باشە، باشە! سەروەر پارەی دامێ دەفتەرەکە بهێنم! خۆم هیچ نازانم، تەنها قەرزارم!',
  /*5*/'باپیرت لەم بازاڕەدا دوکانێکی هەبوو، هەموو کەس قەرزی لێ دەکرد و کەسیش لێی نەدەترسا! تۆش دوکانێک بکەرەوە، با ناوی یوسف بگەڕێتەوە بۆ بازاڕ.',
  /*6*/'دوکانەکەت دەبینم و دڵم خۆش دەبێت. ئێستا کاتی ڕێگایە. مام کەریم لە بازاڕی هەڵەبجە چاوەڕێتە. بەتاڵ مەڕۆ، بارێک لەگەڵ خۆت ببە، یوسف هەرگیز بەتاڵ نەدەڕۆیشت!',
  /*7*/'یوسف… ئەم ناوە ساڵانێکە کەس لێرە نەیوتووە. باوەڕت پێ دەکەم، بەڵام فریای شتێکم بکەوە: ئەم دەرمانە بۆ هاوسەرەکەمە، پێش ئەوەی درەنگ بێت بیگەیەنە.',
  /*8*/'سوپاس، ڕێک لە کاتی خۆیدا! بە مام کەریم بڵێ با دڵنیا بێت.',
  /*9*/'کە هەموو شت ڕووخا، یوسف بە بارهەڵگرەکەی هاتەوە و نان و پەتووی بۆ هەمووان هێنا. پارەی لە کەس وەرنەگرت. ئەمە کلیلی دووەمە. بڕۆ خورماڵ، لای دایە ئامینە.',
  /*10*/'تۆ منداڵەکەی یوسفیت؟ درەنگ هاتیت، بەڵام هاتیت. پیرم و مانگاکەم «گوڵە» لێم ون بووە. بیهێنەرەوە، پاشان قسە دەکەین.',
  /*11*/'گوڵە گیان! دڵت وەک باپیرت پاکە. سەروەر کوڕی منە. باوکی و یوسف بەیەکەوە کاروانیان دامەزراند، و کە باوکی مرد، سەروەر وای زانی یوسف بەشەکەی خواردووە. ئەمە کلیلی سێیەمە. تکایە لێی تووڕە مەبە.',
  /*12*/'دایکم هەموو شتێکی پێ وتیت؟ … هەموو ژیانم وام زانی فێڵمان لێ کراوە. ئێستا سێ کلیلەکە لای تۆیە. بڕیار هی تۆیە.',
  /*13*/'من و تۆ کاروانەکە دەست پێ دەکەینەوە! دایکم ئەمڕۆ دوای بیست ساڵ پێکەنی. سوپاس هاوڕێم.',
  /*14*/'تەنها خۆتی کردەوە؟ مافی خۆتە. بەڵام کورسییەک بۆ سەروەر بهێڵەرەوە، یوسف هەر وای دەکرد. ئێستا تۆ خاوەنی کاروانی سێ شاریت!'];
/* is: something to be reached in the game itself: gives [how much there is, how much it takes]; let: the letter that opens before it */
export const SAGA=[{id:'saga',n:'کلیلی سێ شار',L,prize:PRIZE,end:'',S:[
  {let:0,ch:1,who:'مام سالار',room:'tea',id:'old',D:OLD,go:'بچۆ چایخانە و لەگەڵ مام سالار قسە بکە',yes:'باسی باپیرم بۆ بکە',t:0},
  {ch:1,is:h=>[h.home()?1:0,1],go:'لە بەردەم ماڵێک بوەستە و «بکە بە ماڵم» دابگرە',pay_:50},
  {ch:1,is:(h,b)=>[h.tot('egg')-(b.egg||0),5],cnt:['egg'],go:'پێنج هێلکە لە کوولانەکەت کۆ بکەرەوە',pay_:60},
  {ch:1,who:'مام سالار',room:'tea',id:'old',D:OLD,egg:4,go:'چوار هێلکە ببە بۆ مام سالار لە چایخانە',yes:'هێلکەکانی بدەرێ',t:1},
  {ch:1,is:(h,b)=>[JOBS.reduce((n,k)=>n+h.tot(k)-(b[k]||0),0),2],cnt:JOBS,go:'دوو کار بە باشی تەواو بکە: تەکسی، پۆست، پاس یان هەر کارێکی تر',pay_:100},
  {ch:1,who:'وەستا عومەر',k:'k2',side:1,D:SMITH,go:'وەستا عومەر چاوەڕێتە، کلیلی یەکەم لای ئەوە',yes:'من منداڵەکەی یوسفم',t:2},
  {let:1,ch:2,who:'سەروەر',k:'m4',tint:['#e9e6de','#23262c'],side:1,D:[-150,-240],go:'کابرایەکی کراس سپی دەیەوێت بتبینێت',t:3,key:'sell',pick:[['نەفرۆشرێت، هی باپیرمە',8,0],['بیری لێ دەکەمەوە',0,0]]},
  {ch:2,who:'کوڕەکە',k:'m1',tint:['#3f5b2c','#2a2d33'],side:1,D:[-95,-360],run:1,go:'کوڕێک دەفتەرەکەی باپیرتی فڕاند! بە پێ لێی نزیک ببەوە و بیگرە',yes:'بیگرە',t:4},
  {ch:2,who:'کوڕەکە',k:'m1',tint:['#3f5b2c','#2a2d33'],here:1,D:[-95,-360],go:'دەفتەرەکەت وەرگرتەوە. چی لەگەڵ کوڕەکە دەکەیت؟',key:'boy',pick:[['لێی خۆش ببە',12,0],['قەرزەکەی بدەرەوە',20,-60]]},
  {ch:2,who:'مام سالار',room:'tea',id:'old',D:OLD,go:'بگەڕێوە لای مام سالار و دەفتەرەکەی پێ نیشان بدە',yes:'دەفتەرەکەی نیشان بدە',t:5},
  {ch:2,is:h=>[h.shop()?1:0,1],go:'لە بازاڕی سیروان دوکانێک بەکرێ بگرە یان بیکڕە',pay_:150},
  {ch:2,is:(h,b)=>[h.tot('shop')-(b.shop||0),100],cnt:['shop'],go:'لە دوکانەکەت بە ١٠٠ کۆین شت بفرۆشە',pay_:150},
  {ch:2,who:'مام سالار',room:'tea',id:'old',D:OLD,go:'هەواڵی دوکانەکە بۆ مام سالار ببە',yes:'ناوی یوسف گەڕایەوە بازاڕ',t:6},
  {let:2,ch:3,is:(h,b)=>[h.tot('cargo')-(b.cargo||0),1],cnt:['cargo'],go:'بارێک بگەیەنە شارێکی تر: «کارەکانم»، بەشی گواستنەوەی بار',pay_:200},
  {ch:3,who:'مام کەریم',k:'k1',side:1,D:HAL,go:'بچۆ بازاڕی هەڵەبجە، مام کەریم لەوێیە',yes:'یوسف ناردوومی',t:7},
  {ch:3,who:'پەرستارەکە',k:'w2',side:1,D:DOC,by:240,bad:['درەنگ کەوتیت!','دەرمانەکە شکا!','بگەڕێوە لای مام کەریم'],go:'دەرمانەکە بگەیەنە پەرستارەکە، بە پەلە و بە بێ پێکدادان',yes:'فەرموو، دەرمانەکە',t:8},
  {ch:3,who:'مام کەریم',k:'k1',side:1,D:HAL,go:'بگەڕێوە لای مام کەریم',yes:'دەرمانەکە گەیشت',t:9},
  {let:3,ch:4,is:h=>[h.seen(),4],go:'لە ڕێگادا سەردانی شوێنە جوانەکان بکە، تا چوار شوێنت بینیبێت',pay_:200},
  {ch:4,who:'دایە ئامینە',k:'w3',side:1,D:KHU,go:'بچۆ بازاڕی خورماڵ، لای دایە ئامینە',yes:'سڵاو دایە',t:10},
  {ch:4,who:'گوڵەی مانگا',cow:1,D:COW,go:'لە دەوروبەری خورماڵ بەدوای گوڵەدا بگەڕێ',yes:'گوریسەکەی بگرە'},
  {ch:4,who:'دایە ئامینە',k:'w3',side:1,D:KHU,lead:1,cown:'گوڵە',go:'گوڵە بە پێ بەرەوە بۆ دایە ئامینە',yes:'فەرموو، گوڵەکەت',t:11},
  {let:4,ch:5,who:'سەروەر',k:'m4',tint:['#e9e6de','#23262c'],side:1,D:[-340,-560],go:'سەروەر لە سیروان، نزیک دار تووەکە چاوەڕێتە',t:12,key:'end',pick:[['با پێکەوە بیکەینەوە',25,0],['ئەمە تەنها هی منە',-5,0]]},
  {ch:5,who:'سندوقەکە',pipe:1,box:1,side:1,D:TREE,go:'سندوقەکە لە ژێر دار تووەکەیە، بیکەرەوە',fix:['کلیلی سیروان','کلیلی هەڵەبجە','کلیلی خورماڵ'],yes:'سندوقەکە بکەرەوە'},
  {let:5,ch:5,who:'مام سالار',room:'tea',id:'old',D:OLD,go:'نامەکەی باپیرت بۆ مام سالار بخوێنەرەوە',yes:'سندوقەکەم کردەوە',t:13}]}];
const CH=['','نامەکە','کابرای دەوڵەمەند','هەڵەبجە','خورماڵ','سندوقەکە'];
export class Saga extends Story{
  constructor(h){super(h,SAGA,'q');this.wait=4;this.ck=0}
  get R(){const S=this.h.S,R=S.saga=S.saga||{n:0,on:0};if(!R.d){R.d={};R.i=0;R.pk={};R.let=[]}return R}
  /* the last words depend on what was done with the chest */
  line(s){return s.t===13&&this.R.pk.end===1?14:s.t}
  end(){const h=this.h;h.count('story',1);h.car(CAR,CARPAY)}
  /* how far a step of the game itself is */
  far(s){const R=this.R;if(!R.b){R.b={};for(const k of s.cnt||[])R.b[k]=this.h.tot(k)}const[v,n]=s.is(this.h,R.b);return[Math.max(0,Math.min(v,n)),n]}
  row(){const R=this.R,s=this.step,n=this.T.S.length;if(!s)return[['','«'+this.T.n+'»','تەواو بوو · نامەکان دەتوانیت دووبارە بخوێنیتەوە',[['q:let','نامەکان']],2]];const f=s.is&&this.far(s);
    return[['saga','چیرۆکی سەرەکی: '+this.T.n,'بەشی '+fa(s.ch)+' لە ٥ · '+CH[s.ch]+' · '+s.go+(f&&f[1]>1?' ('+fa(f[0])+'/'+fa(f[1])+')':''),R.let.length?[['q:let','نامەکە']]:[],2]]}
  nav(){const s=this.step;if(s&&s.is){this.h.toast('چیرۆک',s.go);return}super.nav()}
  /* the letter of this step (once), or the last one again */
  open(i){const R=this.R;this.shown=i;if(!R.let.includes(i)){R.let.push(i);this.h.save()}this.h.letter(...LETTER[i],()=>{const s=this.step;if(s&&!this.again){this.h.toast('چیرۆک',s.go);if(this.h.calm()&&!s.is)super.nav()}this.again=0})}
  do(k){if(k==='q:let'){const L=this.R.let;if(!L.length)return;this.again=1;const i=this.step?L[L.length-1]:((this.lk=(this.lk??-1)+1)%LETTER.length);return this.open(i)}if(k.startsWith('q:go'))return;super.do(k)}
  next(s){const R=this.R;delete R.b;if(s.is&&s.pay_){this.h.earn(s.pay_)}super.next(s);const n=this.step;if(n&&n.let!==undefined&&!R.let.includes(n.let)){this.call=0;this.wait=5}else if(this.call)this.call=5}
  update(dt,me){const h=this.h,s=this.step;if(!s)return super.update(dt,me);
    /* a letter waits until there is time to read it */
    if(s.let!==undefined&&!this.R.let.includes(s.let)){if(h.calm()&&!h.inside())this.wait-=dt;if(this.wait<0){this.wait=4;this.open(s.let)}return null}
    if(s.is){this.w=Math.max(0,this.w-dt);const o=this.old;if(o&&(o.t-=dt)<0){h.gone(o.p);this.old=null}if(this.call&&(this.call-=dt)<=0){this.call=0;h.toast('چیرۆک',s.go)}
      if((this.ck-=dt)>0||this.w>0||this.call)return null;this.ck=1;const[v,n]=this.far(s);if(v>=n){this.next(s);h.toast('ئافەرین!',s.pay_?'+'+h.ku(s.pay_)+' کۆین':'')}return null}
    return super.update(dt,me)}
}
