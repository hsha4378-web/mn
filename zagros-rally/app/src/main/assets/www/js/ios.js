/* before the page of the game: what the Android app gives it, as far as an iPhone has it (App.swift) */
/* the owner's own app is made out of the same one by ios/own.py: its version ends with .00, and it opens the full game */
if(/^app \d+\.\d+\.00 /.test(IOS_.device)&&!/[?&]full/.test(location.search))location.replace('index.html?full');
{const post=o=>{try{webkit.messageHandlers.app.postMessage(o)}catch(e){}};
window.AndroidLog={device:()=>IOS_.device,state:()=>IOS_.state,add:t=>post({k:'log',t:String(t)}),share:()=>post({k:'share'})};
window.AndroidUpdate={version:()=>IOS_.version,works:()=>post({k:'works'}),apply:()=>post({k:'apply'})};
if(!navigator.vibrate)navigator.vibrate=()=>{post({k:'buzz'});return true};
/* tilting: an iPhone counts the other way round and asks for it at a touch */
const add=window.addEventListener.bind(window);
window.addEventListener=(n,f,o)=>n!=='devicemotion'?add(n,f,o):add(n,e=>{const q=e.accelerationIncludingGravity;f({accelerationIncludingGravity:q&&q.x!=null?{x:-q.x,y:-q.y,z:-q.z}:null})},o);
add('touchend',()=>{try{DeviceMotionEvent.requestPermission().catch(()=>{})}catch(e){}},{once:true});
add('error',e=>post({k:'log',t:'E 0 page '+e.message+' '+(e.filename||'')+':'+e.lineno+'\n'}));
add('unhandledrejection',e=>post({k:'log',t:'E 0 promise '+(e.reason&&(e.reason.stack||e.reason.message)||e.reason)+'\n'}));
/* do the packed pictures (ASTC) really show? One white block, flat and in an array, is drawn and read back; where it stays black (the simulator) the game takes its other pictures */
let ok='?';try{const gl=document.createElement('canvas').getContext('webgl2'),x=gl.getExtension('WEBGL_compressed_texture_astc'),B=new Uint8Array(16).fill(255);B[0]=252;B[1]=253;
if(x){ok='';const sh=(t,q)=>{const o=gl.createShader(t);gl.shaderSource(o,'#version 300 es\nprecision highp float;precision highp sampler2DArray;'+q);gl.compileShader(o);return o};
for(const[T,F,G]of[[gl.TEXTURE_2D,'sampler2D','vec2(.5)'],[gl.TEXTURE_2D_ARRAY,'sampler2DArray','vec3(.5,.5,0.)']]){const p=gl.createProgram();gl.attachShader(p,sh(gl.VERTEX_SHADER,'void main(){gl_Position=vec4(vec2(gl_VertexID&1,gl_VertexID>>1)*4.-1.,0.,1.);}'));gl.attachShader(p,sh(gl.FRAGMENT_SHADER,'uniform '+F+' t;out vec4 c;void main(){c=vec4(texture(t,'+G+').rgb,1.);}'));gl.linkProgram(p);gl.useProgram(p);
gl.bindTexture(T,gl.createTexture());gl.texParameteri(T,gl.TEXTURE_MIN_FILTER,gl.LINEAR);if(T===gl.TEXTURE_2D){gl.texStorage2D(T,1,0x93D4,6,6);gl.compressedTexSubImage2D(T,0,0,0,6,6,0x93D4,B)}else{gl.texStorage3D(T,1,0x93D4,6,6,1);gl.compressedTexSubImage3D(T,0,0,0,0,6,6,1,0x93D4,B)}
gl.viewport(0,0,8,8);gl.drawArrays(gl.TRIANGLES,0,3);const o=new Uint8Array(4);gl.readPixels(2,2,1,1,gl.RGBA,gl.UNSIGNED_BYTE,o);const v=Math.min(o[0],o[1],o[2]);ok+=(ok?' ':'')+v+(v<200?'!':'')}
if(ok.includes('!')){const P=WebGL2RenderingContext.prototype,g=P.getExtension;P.getExtension=function(n){return/astc/.test(n)?null:g.call(this,n)};const h=P.getSupportedExtensions;P.getSupportedExtensions=function(){return h.call(this).filter(n=>!/astc/.test(n))}}}
const l=gl.getExtension('WEBGL_lose_context');l&&l.loseContext()}catch(e){ok='failed '+e}
post({k:'log',t:'I 0 packed pictures '+ok+'\n'});
/* a trial build: signing in with Google is not there yet, so the game opens without it; films and photos are the phone's own */
document.addEventListener('DOMContentLoaded',()=>{const s=document.createElement('style');s.textContent='#mm .gp.md{display:none!important}';document.head.append(s);/* shown, the gate also hides the menu: it stays shut for good */const g=document.getElementById('gate');if(g){g.hidden=true;Object.defineProperty(g,'hidden',{get:()=>true,set(){}})}})}
