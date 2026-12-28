/* before the page of the game: what the Android app gives it, as far as an iPhone has it (App.swift) */
/* the owner's own app is made out of the same one by ios/own.py: its version ends with .00, and it opens the full game */
if(/^app \d+\.\d+\.00 /.test(IOS_.device)&&!/[?&]full/.test(location.search))location.replace('index.html?full');
{const post=o=>{try{webkit.messageHandlers.app.postMessage(o)}catch(e){}};
/* the last part of the log also stays here: when iOS has closed the page, the next start sends it (below) */
const T_='zr-tail',kept=(()=>{try{return localStorage.getItem(T_)||''}catch(e){return''}})(),away=/^app \d+\.\d+\.00 /.test(IOS_.device)&&!/[?&]full/.test(location.search),live=v=>{if(!away)try{localStorage.setItem('zr-live',v)}catch(e){}},fell=(()=>{try{return localStorage.getItem('zr-live')==='1'}catch(e){return false}})();live(1);document.addEventListener('visibilitychange',()=>live(document.hidden?0:1));window.addEventListener('pagehide',()=>live(0));let tail='',told=0;
const say=t=>{post({k:'log',t});tail=(tail+t).slice(-60000);if(!away)try{localStorage.setItem(T_,tail)}catch(e){}};
window.AndroidLog={device:()=>IOS_.device,state:()=>IOS_.state+(window.IOS_SOUND?' | '+window.IOS_SOUND():''),add:t=>say(String(t)),share:()=>post({k:'share'})};
window.AndroidUpdate={version:()=>IOS_.version,works:()=>post({k:'works'}),apply:()=>post({k:'apply'})};
if(!navigator.vibrate)navigator.vibrate=()=>{post({k:'buzz'});return true};
/* tilting: an iPhone counts the other way round and asks for it at a touch */
/* sound also with the switch at the side on silent, as other games do it; the microphone needs the other kind */
const AS=navigator.audioSession,kind=t=>{try{if(AS)AS.type=t}catch(e){}};kind('playback');
const MD=navigator.mediaDevices;if(MD&&MD.getUserMedia){const g=MD.getUserMedia.bind(MD);MD.getUserMedia=async o=>{kind('play-and-record');try{const s=await g(o);for(const t of s.getTracks()){const f=t.stop.bind(t);t.stop=()=>{f();kind('playback')}}return s}catch(e){kind('playback');throw e}}}
/* the owner's own iPhone has no account. It sends its log to the control app with a code that is typed in once (project/secret, never in the repository); firestore.rules lets only this code write, and only the owner read */
const LK='zr-link',link=()=>{try{return(localStorage.getItem(LK)||'').split('/')}catch(e){return[]}};
window.iosLink=link;
const send=async(why,fps,log)=>{const[p,c]=link();if(!c)throw'no code';let n=0;try{n=(+localStorage.getItem('zr-rn')||0)%10;localStorage.setItem('zr-rn',n+1)}catch(e){}
const S=v=>({stringValue:v}),I=v=>({integerValue:String(v)}),r=await fetch('https://firestore.googleapis.com/v1/projects/'+p+'/databases/(default)/documents/reports/iphone-'+c+'-'+n,{method:'PATCH',headers:{'content-type':'application/json'},body:JSON.stringify({fields:{name:S('ئایفۆن'),ver:S((/=== page (\S+)/.exec(tail)||[0,'?'])[1].slice(0,20)),why:S(why),dev:S(IOS_.device.slice(0,400)),fps:I(Math.round(fps||0)),t:I(Date.now()),log:S(log.slice(-50000))}})});if(!r.ok)throw'answer '+r.status};
const iosReport=window.iosReport=async(why,fps,LG)=>{LG.info('--- report '+why);LG.dev();LG.flush();await send(why,fps,tail)};
iosReport.on=()=>!!link()[1];
iosReport.slow=async(fps,LG)=>{if(!iosReport.on()||Date.now()-told<6e5)return;told=Date.now();try{await iosReport('slow',fps,LG)}catch(e){told=Date.now()-54e4;LG.info('report '+e)}};
if(fell&&!away&&kept&&iosReport.on())setTimeout(()=>send('crash',0,kept).then(()=>say('I 0 crash report sent\n'),e=>say('I 0 crash report '+e+'\n')),6000);
const add=window.addEventListener.bind(window);
window.addEventListener=(n,f,o)=>n!=='devicemotion'?add(n,f,o):add(n,e=>{const q=e.accelerationIncludingGravity;f({accelerationIncludingGravity:q&&q.x!=null?{x:-q.x,y:-q.y,z:-q.z}:null})},o);
add('touchend',()=>{try{DeviceMotionEvent.requestPermission().catch(()=>{})}catch(e){}},{once:true});
add('error',e=>say('E 0 page '+e.message+' '+(e.filename||'')+':'+e.lineno+'\n'));
add('unhandledrejection',e=>say('E 0 promise '+(e.reason&&(e.reason.stack||e.reason.message)||e.reason)+'\n'));
/* do the packed pictures (ASTC) really show? One white block, flat and in an array, is drawn and read back; where it stays black (the simulator) the game takes its other pictures */
let ok='?';try{const gl=document.createElement('canvas').getContext('webgl2'),x=gl.getExtension('WEBGL_compressed_texture_astc'),B=new Uint8Array(16).fill(255);B[0]=252;B[1]=253;
if(x){ok='';const sh=(t,q)=>{const o=gl.createShader(t);gl.shaderSource(o,'#version 300 es\nprecision highp float;precision highp sampler2DArray;'+q);gl.compileShader(o);return o};
for(const[T,F,G]of[[gl.TEXTURE_2D,'sampler2D','vec2(.5)'],[gl.TEXTURE_2D_ARRAY,'sampler2DArray','vec3(.5,.5,0.)']]){const p=gl.createProgram();gl.attachShader(p,sh(gl.VERTEX_SHADER,'void main(){gl_Position=vec4(vec2(gl_VertexID&1,gl_VertexID>>1)*4.-1.,0.,1.);}'));gl.attachShader(p,sh(gl.FRAGMENT_SHADER,'uniform '+F+' t;out vec4 c;void main(){c=vec4(texture(t,'+G+').rgb,1.);}'));gl.linkProgram(p);gl.useProgram(p);
gl.bindTexture(T,gl.createTexture());gl.texParameteri(T,gl.TEXTURE_MIN_FILTER,gl.LINEAR);if(T===gl.TEXTURE_2D){gl.texStorage2D(T,1,0x93D4,6,6);gl.compressedTexSubImage2D(T,0,0,0,6,6,0x93D4,B)}else{gl.texStorage3D(T,1,0x93D4,6,6,1);gl.compressedTexSubImage3D(T,0,0,0,0,6,6,1,0x93D4,B)}
gl.viewport(0,0,8,8);gl.drawArrays(gl.TRIANGLES,0,3);const o=new Uint8Array(4);gl.readPixels(2,2,1,1,gl.RGBA,gl.UNSIGNED_BYTE,o);const v=Math.min(o[0],o[1],o[2]);ok+=(ok?' ':'')+v+(v<200?'!':'')}
if(ok.includes('!')){const P=WebGL2RenderingContext.prototype,g=P.getExtension;P.getExtension=function(n){return/astc/.test(n)?null:g.call(this,n)};const h=P.getSupportedExtensions;P.getSupportedExtensions=function(){return h.call(this).filter(n=>!/astc/.test(n))}}}
}catch(e){ok='failed '+e}
say('I 0 packed pictures '+ok+'\n');
/* a trial build: signing in with Google is not there yet, so the game opens without it; films and photos are the phone's own */
document.addEventListener('DOMContentLoaded',()=>{const s=document.createElement('style');s.textContent='#mm .gp.md{display:none!important}';document.head.append(s);/* shown, the gate also hides the menu: it stays shut for good *//* the code is typed in once, under the log or on the page of playing together: it opens both */const S_=[],say_=t=>S_.forEach(f=>f(t)),old='بۆ یاری ئۆنلاین کۆدە نوێیەکە بنووسە.';
const field=(put,text)=>{const d=document.createElement('div'),i=document.createElement('input'),k=document.createElement('button'),m=document.createElement('small');d.style.cssText='display:flex;gap:.5rem;margin-top:.6rem';i.placeholder='کۆدی ئەپی کۆنترۆڵ';i.dir='ltr';i.autocapitalize='off';i.autocomplete='off';i.spellcheck=false;i.style.cssText='flex:1;min-width:0;font:inherit;font-size:16px;padding:.5rem .8rem;border-radius:.7rem;border:1px solid #ffffff40;background:#0006;color:#fff;-webkit-user-select:text;user-select:text';k.type='button';k.textContent='بەستنەوە';d.append(i,k);const st=t=>m.textContent=t||text();S_.push(st);st();put(d,m);
k.onclick=async()=>{const q=/([a-z0-9-]{4,40})\/([a-z0-9]{16,40})(?:\/([\w-]{30,50}))?/i.exec(i.value.trim());if(!q)return say_('کۆدەکە تەواو نییە، هەمووی کۆپی بکە');let o='';try{o=localStorage.getItem(LK)||'';localStorage.setItem(LK,q[1].toLowerCase()+'/'+q[2].toLowerCase()+(q[3]?'/'+q[3]:''))}catch(e){}say_('...');try{await send('hand',0,tail);i.value='';say_();if(window.onLink)onLink()}catch(e){try{localStorage.setItem(LK,o)}catch(z){}say_(/403/.test(e)?'قبووڵ نەکرا: کۆدەکە هەڵەیە یان یاساکان Publish نەکراون':'نەنێردرا، ئینتەرنێتەکە بپشکنە')}}};
const pl=document.getElementById('plog');if(pl)field((d,m)=>pl.parentNode.after(d,m),()=>iosReport.on()?'بەستراوەتەوە: ئەگەر یارییەکە لاگ بکات یان دابخرێت، لۆگەکە خۆی بۆ ئەپی کۆنترۆڵ دەچێت.'+(link()[2]?'':' '+old):'کۆدەکە جارێک بنووسە، پاشان لۆگەکان خۆیان بۆ ئەپی کۆنترۆڵ دەچن.');
const n0=document.getElementById('nx0');if(n0){n0.replaceChildren();const p=document.createElement('p');p.textContent='بۆ یاریکردن پێکەوە، کۆدەکە جارێک لێرە بنووسە. گووگڵ پێویست نییە.';const q=document.createElement('button');q.id='nin';q.hidden=true;n0.append(p,q);field((d,m)=>n0.append(d,m),()=>iosReport.on()&&!link()[2]?old:'')}
const g=document.getElementById('gate');if(g){g.hidden=true;Object.defineProperty(g,'hidden',{get:()=>true,set(){}})}})}
