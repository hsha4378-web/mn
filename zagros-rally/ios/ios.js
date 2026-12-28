/* before the page of the game: what the Android app gives it, as far as an iPhone has it (App.swift) */
{const post=o=>{try{webkit.messageHandlers.app.postMessage(o)}catch(e){}};
window.AndroidLog={device:()=>IOS_.device,state:()=>IOS_.state,add:t=>post({k:'log',t:String(t)}),share:()=>post({k:'share'})};
if(!navigator.vibrate)navigator.vibrate=()=>{post({k:'buzz'});return true};
/* tilting: an iPhone counts the other way round and asks for it at a touch */
const add=window.addEventListener.bind(window);
window.addEventListener=(n,f,o)=>n!=='devicemotion'?add(n,f,o):add(n,e=>{const q=e.accelerationIncludingGravity;f({accelerationIncludingGravity:q&&q.x!=null?{x:-q.x,y:-q.y,z:-q.z}:null})},o);
add('touchend',()=>{try{DeviceMotionEvent.requestPermission().catch(()=>{})}catch(e){}},{once:true});
add('error',e=>post({k:'log',t:'E 0 page '+e.message+' '+(e.filename||'')+':'+e.lineno+'\n'}));
add('unhandledrejection',e=>post({k:'log',t:'E 0 promise '+(e.reason&&(e.reason.stack||e.reason.message)||e.reason)+'\n'}));
/* a trial build: signing in with Google is not there yet, so the game opens without it; films and photos are the phone's own */
document.addEventListener('DOMContentLoaded',()=>{const s=document.createElement('style');s.textContent='#mm .gp.md{display:none!important}';document.head.append(s);/* shown, the gate also hides the menu: it stays shut for good */const g=document.getElementById('gate');if(g){g.hidden=true;Object.defineProperty(g,'hidden',{get:()=>true,set(){}})}})}
