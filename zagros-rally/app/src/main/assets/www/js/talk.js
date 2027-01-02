// A real conversation: the camera goes to the face of the one who speaks, his words stand in one place below, and the player picks his own answers. Nobody uses it at the moment: it waits for the new story.
// q: {p the person (none: on the phone), who, L lines, pick the last answers}. L: a string is said to the player; a list after it holds his answers [answer, what is said to it, trust].
// h: play(p,clip), sfx, trust(v), me() where the player stands, stop() lets go of the controls
export class Talk{
  constructor(h){this.h=h;this.on=null;this.k=0;const $=i=>document.getElementById(i);this.e=$('dlg');this.n=$('dlw');this.t=$('dlt');this.b=$('dlb');
    this.b.onclick=e=>{const b=e.target.closest('button');if(b){e.stopPropagation();this.tap(+b.dataset.i)}};this.t.onclick=()=>{if(this.A&&this.A.length===1)this.tap(0)}}
  /* done(i): i is the chosen one of the last answers; lost(): it was broken off */
  open(q,done,lost){if(this.on)this.close();const h=this.h;h.stop();h.hide();this.on={...q,i:0,done,lost};this.k=0;document.body.classList.add('dl_');this.e.hidden=false;this.e.classList.toggle('ph',!q.p);this.n.textContent=q.who;if(q.p&&q.p.cur==='idle')h.play(q.p,'talk',this.on.up=1);this.show()}
  /* the line with number i and what can be answered to it */
  show(){const o=this.on,L=o.L,s=L[o.i],n=L[o.i+1],last=o.i>=L.length-1;this.say(s,Array.isArray(n)?n.map(q=>q[0]):last&&o.pick?o.pick:['بەردەوام بە'],!Array.isArray(n)&&!(last&&o.pick))}
  say(t,A,plain){this.A=A;this.at=performance.now();this.t.textContent=t;this.t.style.animation='none';void this.t.offsetWidth;this.t.style.animation='';this.b.replaceChildren(...A.map((a,i)=>{const b=document.createElement('button');b.type='button';b.dataset.i=i;b.textContent=a;if(plain)b.className='g';return b}))}
  tap(i){const o=this.on,h=this.h;if(!o||performance.now()-this.at<180)return;h.sfx('tap');const L=o.L;if(o.re){o.re=0;return this.step()}
    const n=L[o.i+1];if(Array.isArray(n)){const a=n[i];if(!a)return;o.i++;if(a[2])h.trust(a[2]);if(a[1]){o.re=1;return this.say(a[1],o.i>=L.length-1&&o.pick?o.pick:['بەردەوام بە'],true)}return this.step()}
    if(o.i>=L.length-1)return this.end(i);o.i++;this.show()}
  step(){const o=this.on;if(o.i>=o.L.length-1)return this.end(0);o.i++;this.show()}
  end(i){const f=this.on.done;this.shut();f&&f(i)}
  shut(){const o=this.on;if(!o)return;this.on=null;this.e.hidden=true;document.body.classList.remove('dl_');if(o.up&&o.p)this.h.play(o.p,'idle')}
  close(){const o=this.on;if(!o)return;this.shut();o.lost&&o.lost()}
  /* over the table into his face; k runs from 0 to 1 so that the picture comes slowly nearer */
  view(eye,look,dt,ray){const p=this.on.p,m=this.h.me(),sit=p.cur==='sit',y=p.y+(sit?1.18:1.6);this.k=Math.min(1,this.k+dt*.12);let x=m.x-p.x,z=m.z-p.z;const l=Math.hypot(x,z)||1;x/=l;z/=l;/* from the side of the player where nothing is in the way; it stays with that side */let X=x,Z=z,d=0;for(const a of this.on.sd===undefined?[.37,-.37,.9,-.9,1.6,-1.6,0]:[this.on.sd]){const c=Math.cos(a),s=Math.sin(a),q=x*c+z*s,w=z*c-x*s,f=ray(p.x,y,p.z,q,0,w,2)-.2;if(f>d+.15){d=f;X=q;Z=w;this.on.sd_=a}if(d>1.6)break}if(this.on.sd===undefined)this.on.sd=this.on.sd_||0;d=Math.max(.6,Math.min(1.75-this.k*.35,d));
    eye.set(p.x+X*d,y+.04,p.z+Z*d);look.set(p.x,y-.17,p.z);/* he turns to the one he talks to */if(!sit){const a=Math.atan2(X*.6+x*.4,Z*.6+z*.4)-p.yaw;p.yaw+=Math.atan2(Math.sin(a),Math.cos(a))*Math.min(1,dt*7)}}
}
