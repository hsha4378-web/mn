// Keeps a running log of how the game performs, so that a slow phone can be looked at from far away. It leaves the phone when the player shares it,
// and as a report to the owner of the game when it has been slow for a while (main.js report(), said in the settings).
//   P  every 5 s of play: frames per second, frame times, time of each part of the frame (ms), the graphics chip, what is drawn
//   S  a single frame that took much longer than the others, and what it spent its time on
//   E  errors     I  things that happened (car, place, quality, pause …)     D  the phone (heat, memory)
// The text goes to the app's own file (MainActivity.Log); in a browser it only stays in memory. h: what main.js lends.
const now=()=>performance.now(),f1=v=>(Math.round(v*10)/10).toString(),B=()=>window.AndroidLog;
export class Log{
  constructor(){this.t0=now();this.mem=[];this.out=[];this.A={};this.F={};this.sub={};this.sf={};this.ms=[];this.gp=[];this.q=[];this.n=0;this.at=0;this.per=0;this.devT=0;this.spT=0;this.same={};this.ready=false;
    addEventListener('error',e=>this.err((e.message||'?')+' '+String(e.filename||'').split('/').pop()+':'+(e.lineno||0)+' '+String(e.error&&e.error.stack||'').split('\n').slice(1,4).map(s=>s.trim().replace(/https?:\/\/[^/]*\//,'')).join(' < ')));
    addEventListener('unhandledrejection',e=>this.err('promise '+(e.reason&&(e.reason.stack||e.reason.message)||e.reason)));
    for(const k of['warn','error']){const o=console[k].bind(console);console[k]=(...a)=>{o(...a);this.err(k+' '+a.map(v=>v&&v.message||String(v)).join(' '))}}}
  line(k,s){const t=((now()-this.t0)/1000).toFixed(1),l=k+' '+t+' '+s;this.mem.push(l);if(this.mem.length>1500)this.mem.splice(0,300);this.out.push(l);if(k==='E'||this.out.length>40)this.flush()}
  info(s){this.line('I',s)}
  /* the same error again and again is only counted */
  err(s){s=String(s).replace(/\s+/g,' ').slice(0,420);const c=this.same[s]=(this.same[s]||0)+1;if(c<4||c%200===0)this.line('E',(c>1?'x'+c+' ':'')+s)}
  /* a stage of the start, written down at once: after a crash the last one tells how far it came */
  step(s){const m=performance.memory;this.info('step '+s+(m?' heap '+Math.round(m.usedJSHeapSize/1048576)+' of '+Math.round(m.jsHeapSizeLimit/1048576):''));this.dev();this.flush()}
  flush(){const b=B();if(!this.out.length)return;const s=this.out.join('\n')+'\n';this.out=[];if(b)try{b.add(s)}catch(e){}}
  dev(){const b=B();if(b)try{this.line('D',b.state())}catch(e){}}
  begin(g,h){this.g=g;this.h=h;const r=g.r,gl=this.gl=r.getContext(),x=gl.getExtension('WEBGL_debug_renderer_info');this.tq=gl.getExtension('EXT_disjoint_timer_query_webgl2');
    this.info('=== start '+new Date().toISOString()+' '+(B()?B().device():'browser')+' | gpu '+(x?gl.getParameter(x.UNMASKED_RENDERER_WEBGL):gl.getParameter(gl.RENDERER))+' | screen '+innerWidth+'x'+innerHeight+' @'+devicePixelRatio+' | cores '+navigator.hardwareConcurrency+' | gpu timer '+(this.tq?'yes':'no')+' | '+h.set());this.wrap(r.shadowMap,'render','shadow');this.dev();this.flush()}
  /* measures every call of o[k] as well, inside the part of the frame it belongs to */
  wrap(o,k,name){const f=o[k],L=this;o[k]=function(...a){const t=now(),r=f.apply(this,a),d=now()-t;L.sf[name]=(L.sf[name]||0)+d;L.sf['#'+name]=(L.sf['#'+name]||0)+1;return r}}
  frame(){this.F={};this.sf={};this.c=this.s0=now()}
  m(k){const t=now();this.F[k]=(this.F[k]||0)+t-this.c;this.c=t}
  /* the graphics chip: one frame in eight */
  gpu(on){if(!this.tq)return;const gl=this.gl,X=this.tq;if(on){if(this.n%8||this.q.length>3||this.qa)return;const q=gl.createQuery();gl.beginQuery(X.TIME_ELAPSED_EXT,q);this.qa=q}else if(this.qa){gl.endQuery(X.TIME_ELAPSED_EXT);this.q.push(this.qa);this.qa=null}
    while(!on&&this.q.length&&gl.getQueryParameter(this.q[0],gl.QUERY_RESULT_AVAILABLE)){const q=this.q.shift();if(!gl.getParameter(X.GPU_DISJOINT_EXT))this.gp.push(gl.getQueryParameter(q,gl.QUERY_RESULT)/1e6);gl.deleteQuery(q)}}
  /* ms: from the last frame to this one (its cost is that of the frame before) */
  end(ms){const js=now()-this.s0,L=this.L,I=this.g.r.info,cur={js,F:this.F,sf:this.sf,pr:I.programs?I.programs.length:0,tx:I.memory.textures,ge:I.memory.geometries};this.L=cur;if(!L||ms>3000){this.n++;return}
    if(!this.h.live()){this.clear();return}
    this.n++;this.ms.push(ms);this.per+=ms;this.A.js=(this.A.js||0)+js;for(const k in this.F)this.A[k]=(this.A[k]||0)+this.F[k];for(const k in this.sf){this.sub[k]=(this.sub[k]||0)+this.sf[k]}
    const mean=this.per/this.ms.length;if(ms>Math.max(55,mean*2.2)&&this.ms.length>5&&(now()-this.spT>400||ms>200)){this.spT=now();const T=o=>Object.entries(o).filter(e=>e[0][0]!=='#'&&e[1]>2).sort((a,b)=>b[1]-a[1]).slice(0,5).map(e=>e[0]+(o['#'+e[0]]>1?'x'+o['#'+e[0]]:'')+' '+f1(e[1])).join(', '),d=(k,n)=>cur[k]!==L[k]?` ${n}${cur[k]>L[k]?'+':''}${cur[k]-L[k]}`:'';
      this.line('S',f1(ms)+'ms js '+f1(L.js)+' ['+T(L.F)+'] ('+T(L.sf)+')'+d('pr','programs')+d('tx','textures')+d('ge','geometries')+(L.js<ms*.4?' OUTSIDE-JS':'')+' | '+this.h.where())}
    if(this.per>=5000)this.sum()}
  sum(){const M=this.ms.slice().sort((a,b)=>a-b),n=M.length,q=p=>f1(M[Math.min(n-1,n*p|0)]),I=this.g.r.info,A=this.A,S=this.sub,av=v=>f1(v/n),G=this.gp;const js=A.js;delete A.js;/* slow for half a minute, not only for a moment */const fps=n*1000/this.per;this.lo=fps<Math.min(24,(this.cap||60)*.8)?(this.lo||0)+1:Math.max(0,(this.lo||0)-1);if(this.lo>=6){this.lo=0;if(this.slow)setTimeout(()=>this.slow(fps),0)}
    this.line('P','fps '+f1(n*1000/this.per)+' ms '+q(.5)+'/'+q(.95)+'/'+f1(M[n-1])+' slow '+M.filter(v=>v>40).length+' | js '+av(js)+' ['+Object.entries(A).filter(e=>e[1]/n>.08).sort((a,b)=>b[1]-a[1]).map(e=>e[0]+' '+av(e[1])).join(' ')+'] ('+Object.entries(S).filter(e=>e[0][0]!=='#').map(e=>e[0]+' '+av(e[1])+'x'+S['#'+e[0]]).join(' ')+') | gpu '+(G.length?f1(G.reduce((a,b)=>a+b,0)/G.length)+' max '+f1(Math.max(...G)):'?')+' | calls '+I.render.calls+' tri '+Math.round(I.render.triangles/1000)+'k prog '+(I.programs?I.programs.length:0)+' tex '+I.memory.textures+' geo '+I.memory.geometries+(performance.memory?' heap '+Math.round(performance.memory.usedJSHeapSize/1e6)+'M':'')+' | '+this.h.stat()+' | '+this.h.where());
    this.clear();if(now()-this.devT>30000){this.devT=now();this.dev()}this.flush()}
  /* what goes into a report: the beginning of this start and the last part */
  text(n){const h=this.mem.slice(0,6).join('\n');let s=this.mem.slice(6).join('\n');if(s.length>n-h.length-10)s='…\n'+s.slice(s.length-(n-h.length-10));return(h+'\n'+s).slice(0,n)}
  clear(){this.A={};this.sub={};this.ms=[];this.gp=[];this.per=0}
  /* the player hands the file on: Android's own share sheet; in a browser a download */
  /* which phone it is, said again at the end: the start of a long log is cut away */
  who(){const g=this.g,gl=this.gl;if(!g)return'';const x=gl.getExtension('WEBGL_debug_renderer_info');return(B()?B().device():'browser')+' | gpu '+gl.getParameter(x?x.UNMASKED_RENDERER_WEBGL:gl.RENDERER)+' | screen '+innerWidth+'x'+innerHeight+' @'+devicePixelRatio}
  share(){this.info('--- shared '+this.who());this.dev();this.flush();const b=B();if(b){b.share();return}this.file(this.mem.join('\n'))}
  file(s){const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([s],{type:'text/plain'}));a.download='drive-kurdistan-log.txt';a.click()}
  /* the report of somebody else, handed on: the app can only share its own log, so it goes to the end of that */
  pass(s){const b=B();s='\n=== REPORT '+s+'\n=== END OF REPORT\n';this.flush();if(b){b.add(s);b.share()}else this.file(s)}
}
export const LG=new Log();
