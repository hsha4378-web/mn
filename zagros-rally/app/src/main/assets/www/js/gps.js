// Where the player really stands, from the phone (MainActivity.Place). It is asked only after a touch on the button, stays in the game and is never saved or written to the log.
const KX=Math.cos(35.254*Math.PI/180)*111320,KY=110850;
/* the zero of the map of Sirwan, as in tools/sirwan */
export const toXZ=(la,lo)=>[(lo-45.94)*KX,-(la-35.254)*KY];
const GOOD=12,FAIR=60;
export class Here{
  /* h: found(fix) once, move(fix) with every later one, fail(why) */
  constructor(h){this.h=h;this.on=false;this.fix=null;this.got=false;window.onPlace=(la,lo,a)=>this.take(la,lo,a);window.onPlaceNo=w=>this.no(w)}
  get can(){return!!window.AndroidPlace}
  start(){this.stop();if(!this.can){this.h.fail('app');return}this.on=true;this.got=false;this.fix=null;this.wait();window.AndroidPlace.start()}
  /* the first fixes are rough: a good one is taken at once, a fair one after a few seconds */
  wait(){clearTimeout(this.t1);clearTimeout(this.t2);this.late=false;this.t1=setTimeout(()=>{this.late=true;this.tell()},7000);this.t2=setTimeout(()=>{if(!this.got)this.no(this.fix?'rough':'none')},40000)}
  take(la,lo,a){if(!this.on||!isFinite(la)||!isFinite(lo))return;const[x,z]=toXZ(la,lo),f=this.fix,now=performance.now();if(f&&a>f.a*2.5&&a>GOOD&&now-f.t<9000)return;this.fix={x,z,a,t:now};if(this.got)this.h.move(this.fix);else this.tell()}
  tell(){const f=this.fix;if(!this.on||this.got||!f||f.a>(this.late?FAIR:GOOD))return;this.got=true;clearTimeout(this.t2);this.h.found(f)}
  no(w){if(!this.on)return;if(w==='wait'){this.wait();return}this.stop();this.h.fail(w)}
  stop(){clearTimeout(this.t1);clearTimeout(this.t2);if(this.on&&this.can)window.AndroidPlace.stop();this.on=false;this.got=false;this.fix=null}
}
