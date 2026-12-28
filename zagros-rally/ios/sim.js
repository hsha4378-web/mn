/* only in the build for the simulator (.github/workflows/ios.yml): starts the game by itself and writes down what it sees */
{const say=t=>webkit.messageHandlers.app.postMessage({k:'log',t:'T '+t+'\n'}),nap=t=>new Promise(r=>setTimeout(r,t));
(async()=>{say('begin '+isSecureContext+' '+!!(navigator.mediaDevices&&navigator.mediaDevices.getUserMedia)+' '+typeof Worker);
while(!(window.Z&&Z.m&&!Z.busy&&Z.mode!=='load'))await nap(500);
const st=()=>JSON.stringify([Z.mode,Z.foot,Z.P&&Math.round(Z.P.x),Z.P&&Math.round(Z.P.z),Z.P&&+(+Z.P.v||0).toFixed(1),innerWidth,innerHeight]);
let n=0;const t0=performance.now(),f=()=>{n++;requestAnimationFrame(f)};requestAnimationFrame(f);setInterval(()=>{say('state '+st()+' fps '+(n/5).toFixed(1));n=0},5000);
await nap(12000);const z=document.getElementById('zero');if(z&&!z.hidden){say('zero');document.getElementById('zn').click();await nap(3000)}
say('astc '+!!Z.g.r.getContext().getExtension('WEBGL_compressed_texture_astc')+' workers '+(Z.w?Z.w.wk.length+' '+(Z.w.wke||''):'?'));
const pic=n=>{Z.g.render();const c=Z.g.r.domElement,o=document.createElement('canvas');o.width=700;o.height=Math.round(700*c.height/c.width);o.getContext('2d').drawImage(c,0,0,o.width,o.height);say('pic '+n+' '+o.toDataURL('image/jpeg',.8))};
say('env '+JSON.stringify(Z.g.seen)+' hemi '+!!Z.g.hl);{const e=Z.g.envs[1],a=new Uint16Array(4),L=[];const t=Z.g.r.properties.get(e);say('envtex '+[e.image.width,e.image.height,e.type,e.format,e.mapping,!!t.__webglTexture].join(' '))}
Z.S.lrn=1;if(Z.mode==='menu')Z.start();say('started '+st());setInterval(()=>{const L=document.getElementById('letter');if(!L.hidden)document.getElementById('ltx').click()},1500);await nap(15000);
try{const G=Z.g,h=!!(G.hl&&G.hl.visible),mt=h?0:1;pic('now');G.hemi(!h);await nap(3000);pic('other');G.hemi(h);G.scene.overrideMaterial=new (await import('./js/three.module.min.js')).MeshStandardMaterial({color:0xaaaaaa,roughness:.9});await nap(3000);pic('grey');G.scene.overrideMaterial=null;G.sun.castShadow=false;await nap(3000);pic('noshadow');G.sun.castShadow=true}catch(e){say('pics failed '+e)}
try{const x=new AudioContext();for(const q of['fx','wind','rain'])say('sound '+q+' '+(await x.decodeAudioData(await(await fetch('snd/'+q+'.ogg')).arrayBuffer())).duration.toFixed(2));const V=await(await fetch('snd/voice.json')).json(),k=Object.keys(V)[5],e=Object.values(V[k])[0],B=await(await fetch('snd/voice.bin')).arrayBuffer();say('voice '+(await x.decodeAudioData(B.slice(e[0],e[0]+e[1]))).duration.toFixed(2)+' of '+e[2])}catch(e){say('sound failed '+e)}
dispatchEvent(new KeyboardEvent('keydown',{code:'ArrowUp'}));await nap(15000);dispatchEvent(new KeyboardEvent('keyup',{code:'ArrowUp'}));say('driven '+st());
await nap(8000);const m=document.getElementById('mo');if(m)m.click();say('end')})().catch(e=>say('failed '+(e.stack||e)))}
