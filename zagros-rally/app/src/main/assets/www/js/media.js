// Pictures and films of the game. A picture is drawn once more for itself: at full size, without the buttons. A film is made by the phone's
// own video chip from the finished screen (Recorder.java), so the game has nothing more to draw. h: what main.js lends.
const A=()=>window.AndroidMedia,$=id=>document.getElementById(id),fa=n=>String(n).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
/* shorter side of the film, bits a second */
export const FILM={hi:[1080,16e6],lo:[720,7e6]};
export class Media{
  constructor(h){this.h=h;this.on=false;this.wait=false;this.t0=0;this.busy=false;window.onFilm=w=>this.film(w);window.onShot=ok=>this.shot_(ok);
    $('rec').onclick=()=>this.stop();$('mrec').onclick=()=>{h.menu(0);this.on?this.stop():this.start()};$('mpic').onclick=()=>{h.menu(0);this.photo()};this.ui()}
  /* 1 pictures, 2 films; the app before 8.3.0 has neither */
  can(b){const a=A();try{return!!(a&&a.can()&b)}catch(e){return false}}
  ui(){document.body.classList.toggle('filming',this.on);document.body.classList.toggle('bare',this.on&&!!this.h.S.fbare);$('rec').hidden=!this.on;$('mrec').classList.toggle('on',this.on);$('mrec').lastElementChild.textContent=this.on?'وەستاندنی ڤیدیۆ':'ڤیدیۆ'}
  start(){const h=this.h;if(!this.can(2))return h.toast('ڤیدیۆ لەم مۆبایلەدا نییە',window.AndroidMedia?'':'ئەپە نوێیەکە دابنێ');if(this.wait)return;this.wait=true;const q=FILM[h.S.fq]||FILM.hi;h.info('film ask '+q);A().film(...q)}
  stop(){if(!this.on)return;this.end=true;$('rec').classList.add('end');A().stop()}
  film(w){const h=this.h;this.wait=false;h.info('film '+w);
    if(w==='on'){this.on=true;this.end=false;this.t0=performance.now();$('rec').classList.remove('end');this.tick();clearInterval(this.iv);this.iv=setInterval(()=>this.tick(),500);h.resume()}
    else{const was=this.on;this.on=false;clearInterval(this.iv);if(w==='off')h.toast('ڤیدیۆکە هەڵگیرا','لە گەلەری، فۆڵدەری Drive Kurdistan');else{if(!was)h.resume();if(w==='err')h.toast('ڤیدیۆکە تۆمار نەکرا',was?'':'دووبارە هەوڵ بدەرەوە')}}
    this.ui()}
  tick(){const s=Math.floor((performance.now()-this.t0)/1000);$('rect').textContent=fa((s/60|0)+':'+String(s%60).padStart(2,'0'))}
  photo(){const h=this.h;if(this.busy)return;if(!this.can(1))return h.toast('وێنەگرتن لەم مۆبایلەدا نییە',window.AndroidMedia?'':'ئەپە نوێیەکە دابنێ');this.busy=true;clearTimeout(this.to);this.to=setTimeout(()=>{this.busy=false},12000);
    /* not in the middle of a touch: the frame after */requestAnimationFrame(()=>{let c;try{c=h.draw()}catch(e){h.info('photo '+e);return this.shot_(false)}const f=$('flash');f.classList.remove('a');void f.offsetWidth;f.classList.add('a');h.sfx('snap');
      c.toBlob(b=>{c.width=c.height=1;if(!b)return this.shot_(false);const r=new FileReader();r.onload=()=>A().photo(r.result.slice(r.result.indexOf(',')+1));r.onerror=()=>this.shot_(false);r.readAsDataURL(b)},'image/jpeg',.95)})}
  shot_(ok){if(!this.busy)return;this.busy=false;clearTimeout(this.to);this.h.toast(ok?'وێنەکە هەڵگیرا':'وێنەکە هەڵنەگیرا',ok?'لە گەلەری، فۆڵدەری Drive Kurdistan':'دووبارە هەوڵ بدەرەوە')}
}
