// Engine, wind, tyres and a driving score in a Kurdish mode are synthesised; steps, doors, breaking glass, birds, rain and water are recordings.
let x=null,A={};export const snd={on:true,music:true};
const SC=[0,1,4,5,7,8,10],nt=(i,b=73.42)=>b*2**((SC[(i%7+7)%7]+12*Math.floor(i/7))/12);
export function init(){
  if(x){/* an iPhone also says «interrupted», after a call or another app */if(x.state!=='running')x.resume().catch(()=>{});return}
  const X=window.AudioContext||window.webkitAudioContext;if(!X)return;x=new X();const sr=x.sampleRate,G=(v,to)=>{const g=x.createGain();g.gain.value=v;g.connect(to);return g};
  A.cp=x.createDynamicsCompressor();A.cp.threshold.value=-14;A.out=G(snd.on?.9:0,x.destination);A.cp.connect(A.out);A.mu=G(snd.music?.34:0,A.cp);A.fx=G(.9,A.cp);
  const d=x.createDelay(1);d.delayTime.value=.38;const fb=G(.34,d);d.connect(fb);A.dl=G(.3,d);d.connect(A.mu);
  const nb=x.createBuffer(1,sr*2,sr),n=nb.getChannelData(0);for(let i=0;i<n.length;i++)n[i]=Math.random()*2-1;A.nb=nb;
  const loop=(f0,am)=>{const b=x.createBuffer(1,sr,sr),q=b.getChannelData(0);let mx=0;const ph=am.map(()=>Math.random()*6);for(let i=0;i<sr;i++){const t=i/sr*Math.PI*2*f0;let v=0;for(let h=0;h<am.length;h++)v+=am[h]*Math.sin(t*(h+1)*.5+ph[h]);v*=1+.22*Math.sin(t*.5)+.1*Math.sin(t*.25);v+=n[i%2205*1]*.05;q[i]=Math.tanh(v*1.5);mx=Math.max(mx,Math.abs(q[i]))}for(let i=0;i<sr;i++)q[i]/=mx;return b};
  const run=(b,to,r=1)=>{const s=x.createBufferSource();s.buffer=b;s.loop=true;s.playbackRate.value=r;s.connect(to);s.start();return s};
  A.lp=x.createBiquadFilter();A.lp.type='lowpass';A.lp.frequency.value=600;A.lp.Q.value=.8;A.eg=G(0,A.fx);A.lp.connect(A.eg);A.g1=G(.8,A.lp);A.g2=G(0,A.lp);
  A.e1=run(loop(56,[.35,1,.3,.75,.25,.5,.15,.35,.1,.2]),A.g1);A.e2=run(loop(56,[.1,.6,.2,1,.2,.9,.25,.8,.2,.6,.15,.5,.1,.4]),A.g2);
  const band=(f,q)=>{const b=x.createBiquadFilter();b.type='bandpass';b.frequency.value=f;b.Q.value=q;const g=G(0,A.fx);b.connect(g);run(nb,b);return[b,g]};
  A.wind=band(700,.5);A.tyre=band(1900,3);A.nos=band(2600,1);A.rain=band(5200,.4);
  A.pl={};A.next=x.currentTime+.1;A.st=0;A.d=14;setInterval(mus,60);records();speech();
}
/* recordings: short ones stand one after the other in fx.ogg, the others are loops for the surroundings, heard twice so that they lie around the listener */
let FX=null,TB=null;const LO={};
async function records(){const get=async n=>x.decodeAudioData(await(await fetch('snd/'+n+'.ogg')).arrayBuffer());try{const t=await(await fetch('snd/snd.json')).json();FX=await get('fx');TB=t;for(const n of['wind','birds','rain','roof','stream','night']){const b=await get(n),g=x.createGain();g.gain.value=0;g.connect(A.fx);for(const s of[-1,1]){const q=x.createBufferSource(),p=x.createStereoPanner();q.buffer=b;q.loop=true;q.loopStart=t[n][0];q.loopEnd=t[n][0]+t[n][1];p.pan.value=s*.8;q.connect(p);p.connect(g);q.start(0,t[n][0]+(s>0?t[n][1]*.47:0))}LO[n]=g}}catch(e){}}
/* the lines of voice2 and voice3 came later and lie in files of their own, so that an update stays small */
/* people speaking: every line is a small recording of its own in voice.bin, unpacked only when it is said. voice.json: words → who has read them → place, size, seconds */
let VT=null,VB=[];const VQ=new Map(),VP=new Map();
/* for the log of an iPhone: what became of the voices */
const VN={said:0,played:0,no:0,err:''};export const about=()=>'sound '+(x?x.state+' '+x.currentTime.toFixed(0)+'s':'none')+(snd.on?'':' off')+' records '+(TB?1:0)+' lines '+(VT?Object.keys(VT).length:0)+' said '+VN.said+' played '+VN.played+' busy '+VP.size+' refused '+VN.no+(VN.err?' | '+VN.err:'');
async function speech(){try{const[t,b]=await Promise.all([fetch('snd/voice.json').then(r=>r.json()),fetch('snd/voice.bin').then(r=>r.arrayBuffer())]);VT=t;VB[0]=b;for(const n of[1,2]){const[t2,b2]=await Promise.all([fetch('snd/voice'+(n+1)+'.json').then(r=>r.json()),fetch('snd/voice'+(n+1)+'.bin').then(r=>r.arrayBuffer())]);VB[n]=b2;for(const k in t2)for(const w in t2[k])(VT[k]=VT[k]||{})[w]=[...t2[k][w],n]}}catch(e){VN.err='files '+e}}
export const said=(t,who)=>VT&&VT[t]&&(who?VT[t][who]:Object.keys(VT[t]));
/* key: who speaks (he breaks off what he was saying); v 0..1, p from left to right; gives the seconds it takes, 0 when it is not heard */
export function voice(key,t,who,v,p,r=1){const e=said(t,who);if(x&&e&&snd.on&&v>=.02&&x.state!=='running'){VN.no++;x.resume().catch(()=>{})}if(!x||x.state!=='running'||!e||!snd.on||v<.02)return 0;const n_=performance.now();/* one whose end was never told does not keep the others silent */for(const[k,q]of VP)if(n_>q.till)hush(k);const o=VP.get(key);if(!o&&VP.size>3)return 0;hush(key);const c={till:n_+e[2]/r*1000+4000};VP.set(key,c);VN.said++;
  const id=who+t,go=b=>{if(VP.get(key)!==c)return;const s=c.s=x.createBufferSource(),g=c.g=x.createGain(),q=x.createStereoPanner();s.buffer=b;s.playbackRate.value=r;g.gain.value=v*1.5;q.pan.value=p*.8;s.connect(g);g.connect(q);q.connect(A.fx);s.onended=()=>{if(VP.get(key)===c)VP.delete(key)};s.start();VN.played++};
  const b=VQ.get(id);if(b)go(b);else x.decodeAudioData(VB[e[3]||0].slice(e[0],e[0]+e[1])).then(b=>{VQ.set(id,b);if(VQ.size>24)VQ.delete(VQ.keys().next().value);go(b)}).catch(q=>{VN.err='line '+q;VP.delete(key);/* what cannot be unpacked is played by the page itself */try{const a=new Audio(URL.createObjectURL(new Blob([VB[e[3]||0].slice(e[0],e[0]+e[1])],{type:window.IOS_?'audio/mpeg':'audio/ogg'})));a.volume=Math.min(1,v);a.playbackRate=r;a.onended=a.onerror=()=>URL.revokeObjectURL(a.src);a.play().catch(()=>{})}catch(z){}});return e[2]/r}
export function hush(key){const c=VP.get(key);if(!c)return;VP.delete(key);if(c.s){c.g.gain.setTargetAtTime(0,x.currentTime,.03);c.s.stop(x.currentTime+.15)}}
function rec(k,v,r=1,cut=0,d=0){if(!TB||!TB[k]||v<.004)return;const[o,l]=TB[k],s=x.createBufferSource(),g=x.createGain();s.buffer=FX;s.playbackRate.value=r;g.gain.value=v;let e=s;if(cut){const b=x.createBiquadFilter();b.type='lowpass';b.frequency.value=cut;s.connect(b);e=b}e.connect(g);g.connect(A.fx);s.start(x.currentTime+d,o,l)}
const rr=(a,b)=>a+Math.random()*(b-a);let foot_=0,thun=20;
/* what is heard around: day, night, rain, snow 0..1, stream = nearness of water, in = inside a car, up = height in the air, v = speed 0..1 */
export function amb(o,dt){if(!x)return;const q=o.in?.32:1,n=o.on?1:0,dry=1-o.rain;const L=(k,v,t=.6)=>{if(LO[k])set(LO[k].gain,v*n,t)};L('birds',.62*q*(1-o.night)*dry*(1-o.snow)*(o.up?0:1));L('night',.5*q*o.night*dry*(1-o.snow)*(o.up?0:1));L('wind',(.22+.5*o.snow+.55*o.up)*q+(o.in?0:.5*o.v));L('rain',1.05*o.rain*(o.in?.34:1));L('roof',o.in?.6*o.rain:0);L('stream',1.1*q*o.stream);
  if(o.rain>.6&&n&&(thun-=dt)<0){thun=rr(16,48);rec(Math.random()<.6?'thunder':'thunder2',rr(.25,.7)*(o.in?.6:1),rr(.8,1.05),o.in?900:0)}}
const set=(p,v,t=.06)=>p.setTargetAtTime(v,x.currentTime,t);
export function engine(o){ // {rpm 0..1, load, v 0..1, skid, nos, rain, on}
  if(!x)return;const pt=(.62+o.rpm*2.2)*(o.p||1);set(A.e1.playbackRate,pt,.03);set(A.e2.playbackRate,pt,.03);set(A.g1.gain,.75-o.rpm*.4);set(A.g2.gain,.08+o.rpm*.55);set(A.lp.frequency,420+o.rpm*2900+o.load*900+o.tun*600);
  set(A.eg.gain,o.on?(.13+.13*o.load+.05*o.tun)*(o.jet?.35:1):0,.1);/* a jet is mostly rushing air */set(A.wind[1].gain,o.on?o.v*o.v*.2+(o.jet?.1+.3*o.load:0):0,.15);set(A.wind[0].frequency,400+o.v*900+(o.jet?700*o.load:0));set(A.tyre[1].gain,o.on?o.skid*.12:0);set(A.nos[1].gain,o.on&&o.nos?.16:0,.08);set(A.rain[1].gain,o.rain&&!LO.rain?.045:0,.3)}
/* the horn sounds for as long as it is pressed; p = pitch */
let HN=null;export function horn(on,p=1){if(!x||x.state!=='running'&&on)return;if(!on){if(HN){const t=x.currentTime;HN.g.gain.cancelScheduledValues(t);HN.g.gain.setTargetAtTime(0,t,.025);for(const o of HN.o)o.stop(t+.25);HN=null}return}if(HN)return;const g=x.createGain(),b=x.createBiquadFilter(),t=x.currentTime;b.type='lowpass';b.frequency.value=2100*Math.sqrt(p);b.Q.value=.7;g.gain.value=0;g.gain.setTargetAtTime(.17,t,.012);b.connect(g);g.connect(A.fx);const o=[415,331,p<.7?247:0].filter(f=>f).map(f=>{const q=x.createOscillator();q.type='sawtooth';q.frequency.setValueAtTime(f*p*.97,t);q.frequency.exponentialRampToValueAtTime(f*p,t+.05);const w=x.createGain();w.gain.value=.5;q.connect(w);w.connect(b);q.start(t);return q});HN={g,o}}
export function apply(){if(!x)return;set(A.out.gain,snd.on?.9:0);set(A.mu.gain,snd.music?.34:0)}
/* the finished sound, for a film: f(milliseconds on the clock of performance.now(), Int16 of two channels) */
let tap_=null,mod_=null;
export const rate=()=>{init();return x?x.sampleRate:0};
export async function tap(f){if(!x||tap_)return;const me=tap_={};try{await(mod_=mod_||x.audioWorklet.addModule('js/tap.js'))}catch(e){mod_=tap_=null;throw e}if(tap_!==me)return;
  const n=me.n=new AudioWorkletNode(x,'tap',{numberOfInputs:1,numberOfOutputs:1,channelCount:2,channelCountMode:'explicit'});
  n.port.onmessage=e=>{const s=x.getOutputTimestamp?x.getOutputTimestamp():null,p=s&&s.performanceTime>0?s.performanceTime+(e.data.t-s.contextTime)*1000:performance.now()+(e.data.t-x.currentTime)*1000;f(p,new Uint8Array(e.data.b))};
  A.out.connect(n);n.connect(x.destination)}
export function untap(){const n=tap_&&tap_.n;tap_=null;if(!n)return;n.port.onmessage=null;n.port.postMessage(0);try{A.out.disconnect(n)}catch(e){}n.disconnect()}
export function pause(p){if(x)p?x.suspend().catch(()=>{}):x.resume().catch(()=>{})}
function env(g,t,v,l,a=.004){g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(v,t+a);g.gain.exponentialRampToValueAtTime(.0006,t+l)}
function osc(f,t,l,v,ty='sine',f2,to=A.fx,cut){const o=x.createOscillator(),g=x.createGain();o.type=ty;o.frequency.setValueAtTime(f,t);if(f2)o.frequency.exponentialRampToValueAtTime(f2,t+l);env(g,t,v,l);if(cut){const b=x.createBiquadFilter();b.type='lowpass';b.Q.value=6;b.frequency.setValueAtTime(cut,t);b.frequency.exponentialRampToValueAtTime(cut*.25,t+l);o.connect(b);b.connect(g)}else o.connect(g);g.connect(to);o.start(t);o.stop(t+l+.02)}
function nz(t,l,f,v,ty='bandpass',f2,to=A.fx){const s=x.createBufferSource(),b=x.createBiquadFilter(),g=x.createGain();s.buffer=A.nb;b.type=ty;b.frequency.setValueAtTime(f,t);if(f2)b.frequency.exponentialRampToValueAtTime(f2,t+l);env(g,t,v,l);s.connect(b);b.connect(g);g.connect(to);s.start(t,Math.random());s.stop(t+l+.02)}
function pl(i,t,v,to=A.mu){if(!A.pl[i]){const sr=x.sampleRate,N=Math.round(sr/nt(i)),L=sr*1.6|0,b=x.createBuffer(1,L,sr),d=b.getChannelData(0);let p=0;for(let k=0;k<L;k++){if(k<N){p=(Math.random()*2-1)*.7+p*.3;d[k]=p}else d[k]=(d[k-N]+(k>N?d[k-N-1]:0))*.4985}A.pl[i]=b}const s=x.createBufferSource(),g=x.createGain();s.buffer=A.pl[i];g.gain.value=v;s.connect(g);g.connect(to);g.connect(A.dl);s.start(t)}
export let mood=0;export const setMood=m=>mood=m;
const BASS=[0,0,0,0,-2,-2,1,1],RIFF=[[14,0,15,14,0,16,15,14],[18,0,17,16,17,0,16,15],[16,0,15,14,15,16,0,14],[14,15,16,18,0,17,16,15]];
function mus(){
  if(x.state!=='running')return;if(!snd.music||document.hidden){A.next=x.currentTime+.1;return}if(A.next<x.currentTime-.4)A.next=x.currentTime+.05;
  while(A.next<x.currentTime+.2){const s=A.st,t=A.next,b=s%16,bar=s>>4,B=BASS[bar%8],sec=(bar>>2)%4;
    if(mood){if(b%4===0)osc(150,t,.2,.95,'sine',42,A.mu);if(b%8===4){nz(t,.18,1800,.5,'bandpass',900,A.mu);osc(210,t,.1,.25,'triangle',120,A.mu)}if(b%2)nz(t,.045,8500,.17,'highpass',0,A.mu);if(b===14&&bar%2)nz(t,.2,7000,.14,'highpass',0,A.mu);
      if(b%2===0)osc(nt(B,36.71)*(b%8===6?2:1),t,.2,.5,'sawtooth',0,A.mu,520+320*Math.sin(s*.07))}
    else if(b===0)osc(nt(B,73.42),t,2.4,.18,'triangle',0,A.mu);
    if(b===0&&bar%2===0)for(const k of[0,2,4])osc(nt(B+k+7),t,3.6,.055,'sawtooth',0,A.mu,900);
    if(b%2===0&&(mood||bar%2===0)){const n=RIFF[(sec+(bar&1))%4][b>>1];if(n&&(mood||Math.random()<.75))pl(n+(sec===3?0:-7+7*(sec%2)),t,.5)}
    A.st++;A.next+=mood?.118:.15}
}
export function sfx(k,n=0){
  if(!x||x.state!=='running')return;const t=x.currentTime;
  if(k==='step'||k==='soft'){const s=k==='soft';foot_=(foot_+1+(Math.random()*3|0))%(s?6:8);rec((s?'g':'c')+foot_,(s?.52:.44)*(.35+.65*n),rr(.93,1.08))}
  if(k==='land'){rec('c'+(Math.random()*8|0),.3*n+.1,.9);rec('thud',.55*n,1.5)}
  if(k==='jump')rec('whoosh',.22*n,1.25);
  if(k==='fall'){rec('thud',.75*n+.1,rr(.95,1.15));rec('whoosh',.16,.8)}
  /* animals */if(TB&&TB['z_'+k])rec('z_'+k,n,rr(.93,1.08));
  if(k==='coo'){const f=rr(390,470);[[0,.22,.6],[.27,.42,1],[.74,.2,.55]].forEach(([d,l,v])=>{osc(f*(v===1?1.12:1),t+d,l,.16*n*v,'sine',f*(v===1?.96:.93));osc(f*2.01,t+d,l*.8,.02*n*v,'triangle',f*1.9)})}
  if(k==='chirp')for(let i=0,d=0,c=2+Math.random()*4|0;i<c;i++){const f=rr(3300,4600);osc(f,t+d,.055,.07*n,'sine',f*rr(1.1,1.35));osc(f*1.22,t+d+.045,.05,.05*n,'sine',f*.95);d+=rr(.11,.24)}
  /* hunting */if(k==='shot'){nz(t,.09,5200,1.5*n,'lowpass',900);nz(t,.55,1500,1.15*n,'lowpass',110);osc(120,t,.3,.95*n,'sine',34);nz(t+.16,1.5,620,.3*n,'lowpass',120);nz(t+.42,1.3,420,.14*n,'lowpass',110)}
  if(k==='bow'){osc(150,t,.16,.3*n,'triangle',92);osc(310,t,.07,.14*n,'sawtooth',170,A.fx,1500);rec('whoosh',.34*n,1.7)}if(k==='bowup')for(let i=0;i<5;i++)nz(t+i*.13,.05,1500+i*260,.09*n,'bandpass',900);
  if(k==='flush')for(let i=0;i<11;i++)nz(t+i*.052,.045,900,.42*n*(1-i*.07),'bandpass',420);
  if(k==='kew')for(let i=0,d=0;i<7;i++){const f=rr(880,960)*(1+i*.02);osc(f,t+d,.075,.11*n,'sawtooth',f*.72,A.fx,2300);if(i>1)osc(f*1.12,t+d+.1,.055,.09*n,'sawtooth',f*.9,A.fx,2300);d+=i>1?.3:.24}
  if(k==='quack')for(let i=0;i<4;i++){const f=rr(330,380);osc(f,t+i*.2,.13,.16*n*(1-i*.14),'sawtooth',f*.74,A.fx,1700);osc(f*2.6,t+i*.2,.1,.05*n,'square',f*2,A.fx,2400)}
  if(k==='goose')for(let i=0;i<3;i++){const f=rr(290,330);osc(f,t+i*.42,.1,.17*n,'sawtooth',f*1.6,A.fx,1900);osc(f*1.55,t+i*.42+.1,.16,.17*n,'sawtooth',f*1.25,A.fx,1900)}
  if(k==='falcon')for(let i=0;i<5;i++)osc(2500,t+i*.12,.09,.06*n,'triangle',1900);
  if(k==='crackle')for(let i=0;i<3;i++)nz(t+rr(0,.25),.018,rr(1400,3800),.24*n,'bandpass',900);
  if(k==='water'){nz(t,.2+.25*n,900,.3*n,'bandpass',2600);nz(t+.05,.35,2400,.12*n,'bandpass',700);osc(300,t+.02,.12,.09*n,'sine',620)}
  if(k==='hoof'){osc(rr(300,360),t,.05,.12*n,'triangle',160);nz(t,.045,rr(1300,1800),.4*n,'bandpass',700)}
  if(k==='open')rec('latch',.75*n,rr(1.1,1.2),3800);
  if(k==='close'){rec('door',.9*n,rr(.88,.96),2300);rec('thud',.35*n,1.9,700)}
  if(k==='start'){for(let i=0;i<5;i++){osc(66+i*3,t+i*.105,.1,.13,'sawtooth',88,A.fx,900);nz(t+i*.105,.08,1500,.05,'bandpass',900)}osc(58,t+.55,.5,.22,'sawtooth',96,A.fx,700)}
  if(k==='coin'){osc(1180+n*70,t,.09,.12,'triangle');osc(1770+n*105,t+.05,.2,.11,'triangle')}
  if(k==='near'){nz(t,.38,500,.5,'bandpass',2600);osc(520+n*60,t,.18,.09,'triangle',900+n*90)}
  if(k==='pass')nz(t,.3,900,.22,'bandpass',350);
  if(k==='brush'){for(let i=0;i<4;i++)nz(t+i*rr(.03,.07),rr(.08,.2),rr(3200,5200),.24*n*(1-i*.17),'bandpass',rr(1500,2600));osc(rr(80,110),t,.1,.22*n,'sine',50)}
  if(k==='scrape'){nz(t,.25,2600,.45,'bandpass',1200);osc(110,t,.14,.4,'square',50,A.fx,500)}
  if(k==='hit'){nz(t,.18+n*.5,900+n*900,.25+n*.9,'lowpass',90);osc(120-n*30,t,.12+n*.3,.25+n*.6,'sine',32);nz(t+.02,.1+n*.2,3400,.1+n*.3,'bandpass',1500);rec('metal',.2+.65*n,rr(.72,1.12),n<.3?3000:0);if(n>.3)rec('wood',.35*n,rr(.7,.9),1800);if(n>.55)rec('glass',.6*n,rr(.95,1.2),0,.03);if(n>.75)rec('debris',.6*n,rr(.95,1.1),0,.05)}
  if(k==='crash'){nz(t,1.5,1400,1.3,'lowpass',90);osc(95,t,.8,1,'sine',28);rec('metal',.9,.7);rec('glass',.7,1,0,.04);rec('debris',.8,.9,0,.08);osc(640,t+.02,.3,.2,'square',90,A.fx,1500)}
  if(k==='ring')for(const d of[0,.42])for(let i=0;i<4;i++)osc(i%2?1245:988,t+d+i*.075,.075,.1*n,'triangle');
  if(k==='snap'){osc(2100,t,.03,.12,'square',900);osc(1500,t+.07,.04,.1,'square',500)}if(k==='tap')osc(660,t,.06,.1,'triangle',880);if(k==='no')osc(190,t,.16,.16,'square',140,A.fx,700);
  if(k==='buy')[14,16,18,21].forEach((d,i)=>pl(d,t+i*.07,.8,A.fx));
  if(k==='check')[14,18,21].forEach((d,i)=>osc(nt(d),t+i*.08,.4,.13,'triangle'));
  if(k==='horn'){const v=n||1;osc(415,t,.5,.08*v,'sawtooth',400,A.fx,1600);osc(330,t,.5,.08*v,'sawtooth',318,A.fx,1600)}
  if(k==='siren'){const v=.13*(n||1);osc(620,t,.55,v,'triangle',1050,A.fx,2600);osc(1050,t+.55,.55,v,'triangle',620,A.fx,2600)}
  if(k==='gear'){rec('latch',.55,1.75,5200);nz(t,.05,2600,.16,'bandpass',1100);osc(150,t+.02,.07,.22,'sine',70)}
  if(k==='blink'){nz(t,.022,n?3400:2500,.32,'bandpass',n?2600:1900);osc(n?1250:930,t,.018,.05,'triangle')}
  if(k==='switch'){nz(t,.03,3000,.3,'bandpass',1800);osc(700,t,.02,.05,'triangle')}
  if(k==='heart'){osc(62,t,.15,.62*n,'sine',40);osc(54,t+.2,.19,.46*n,'sine',36)}
  if(k==='dead'){osc(118,t,2.8,.4,'sawtooth',36,A.fx,520);osc(59,t,3.4,.5,'sine',29);for(const f of[146.8,174.6,220,293.7])osc(f,t+.25,3.6,.06,'triangle',f*.94,A.fx)}
  if(k==='heal')[15,17,19,22].forEach((d,i)=>{pl(d,t+i*.09,.6,A.fx);osc(nt(d,146.83),t+i*.09,.7,.06,'sine')});
  if(k==='beep')osc(1080,t,.42,.05*n,'square',1080,A.fx,2400);
  if(k==='tick')osc(880,t,.12,.14,'square',0,A.fx,1800);if(k==='go')osc(1320,t,.5,.18,'square',0,A.fx,2600);
}
