/* Coins sent by the owner to a Gmail address: Google sign-in (MainActivity.Google), then Firebase over plain requests. Who may write what is decided by the server
   (firestore.rules), not here. The keys of the project are in cloud.json, which is in the app but not in the repository. */
const K='zr-cloud',get=()=>{try{return JSON.parse(localStorage.getItem(K))}catch(e){return null}},put=v=>{try{v?localStorage.setItem(K,JSON.stringify(v)):localStorage.removeItem(K)}catch(e){}};
export const mailOk=s=>{const m=String(s).trim().toLowerCase();return/^[^@\s\/?#]+@[^@\s\/?#]+\.[a-z]{2,}$/.test(m)?m:null};
const fail=e=>{throw{cloud:e}};
/* at: when the server got it */const flat=d=>({...Object.fromEntries(Object.entries(d.fields||{}).map(([k,v])=>[k,v.integerValue!==undefined?+v.integerValue:v.stringValue])),at:Date.parse(d.updateTime)||0});
export class Cloud{
  constructor(){this.s=get();this.cfg=null;this.tok=null;this.until=0;this.ready=fetch('cloud.json').then(r=>r.ok?r.json():null).then(c=>this.cfg=c).catch(()=>null)}
  get mail(){return this.s&&this.s.mail||''}
  /* may he play with others: signed in with Google, or an iPhone that knows the code of the control app */get on(){return!!(this.s&&(this.s.mail||this.s.guest===2))}
  /* an iPhone without Google (js/ios.js): a nameless account, let in by the code (firestore.rules, guests); link = [project, secret, key] */
  async guest(link){await this.ready;const[project,code,key]=link||[];if(!key||this.mail)return this.on;if(!this.cfg)this.cfg={project,key};if(this.on)return true;
    if(!this.s){const[st,j]=await this.call('https://identitytoolkit.googleapis.com/v1/accounts:signUp?key='+key,{method:'POST',headers:{'content-type':'application/json'},body:'{"returnSecureToken":true}'});if(st!==200||!j||!j.idToken)fail(/ADMIN_ONLY|NOT_ALLOWED|CONFIGURATION/.test(j&&j.error&&j.error.message||'')?'anon':'net');
      this.tok=j.idToken;this.until=Date.now()+(+j.expiresIn-60)*1000;this.s={mail:'',guest:1,rt:j.refreshToken,uid:j.localId};put(this.s)}
    await this.set('guests/'+this.s.uid,{k:code});this.s.guest=2;put(this.s);return true}
  async call(url,o={}){let r;try{r=await fetch(url,o)}catch(e){fail('net')}let j=null;try{j=await r.json()}catch(e){}return[r.status,j]}
  async signIn(){await this.ready;if(!this.cfg)fail('cfg');if(!window.AndroidGoogle)fail('app');
    const g=await new Promise((res,rej)=>{window.onGoogle=(t,c)=>t?res(t):rej({cloud:c===10?'setup':c===12501||c===16?'cancel':c===7?'net':'sign'});window.AndroidGoogle.signIn(this.cfg.cid)});
    const[st,j]=await this.call('https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key='+this.cfg.key,{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({postBody:'id_token='+encodeURIComponent(g)+'&providerId=google.com',requestUri:'http://localhost',returnSecureToken:true})});
    if(st!==200||!j||!j.email)fail('sign');this.tok=j.idToken;this.until=Date.now()+(+j.expiresIn-60)*1000;this.s={mail:j.email.toLowerCase(),rt:j.refreshToken,uid:j.localId};put(this.s)}
  signOut(){this.s=null;this.tok=null;put(null)}
  async token(){await this.ready;if(!this.cfg)fail('cfg');if(!this.s)fail('out');if(this.tok&&Date.now()<this.until)return this.tok;
    const[st,j]=await this.call('https://securetoken.googleapis.com/v1/token?key='+this.cfg.key,{method:'POST',headers:{'content-type':'application/x-www-form-urlencoded'},body:'grant_type=refresh_token&refresh_token='+encodeURIComponent(this.s.rt)});
    if(st!==200){if(st===400){this.signOut();fail('out')}fail('net')}if(j.user_id&&this.s.uid!==j.user_id){this.s.uid=j.user_id;put(this.s)}this.tok=j.id_token;this.until=Date.now()+(+j.expires_in-60)*1000;return this.tok}
  url(path){return'https://firestore.googleapis.com/v1/projects/'+this.cfg.project+'/databases/(default)/documents/'+path.split('/').map(encodeURIComponent).join('/')}
  async doc(path,field){const t=await this.token(),[st,j]=await this.call(this.url(path),{headers:{authorization:'Bearer '+t}});
    if(st===404&&j&&!/does not exist/i.test(j.error&&j.error.message||''))return{v:0,at:null};if(st!==200)fail(st===403?'deny':st===404?'db':'net');return{v:+(j.fields&&j.fields[field]&&j.fields[field].integerValue||0),at:j.updateTime}}
  /* writes only if nobody has written since it was read; false means read again */
  async write(path,field,v,at){const t=await this.token(),[st]=await this.call(this.url(path)+(at?'?currentDocument.updateTime='+encodeURIComponent(at):'?currentDocument.exists=false'),{method:'PATCH',headers:{authorization:'Bearer '+t,'content-type':'application/json'},body:JSON.stringify({fields:{[field]:{integerValue:String(v)}}})});
    if(st===200)return true;if(st===400||st===409)return false;fail(st===403?'deny':st===404?'db':'net')}
  /* collects what was sent and not yet collected; add(n) keeps the coins */
  async claim(add){for(let i=0;i<3;i++){const w=await this.doc('wallet/'+this.mail,'total'),k=await this.doc('taken/'+this.mail,'n'),n=w.v-k.v;if(n<=0)return 0;
      if(await this.write('taken/'+this.mail,'n',w.v,k.at)){add(n);return n}}fail('net')}
  /* plain sheets of text fields, for the rooms of the online game (js/net.js) */
  async req(path,o={},q=''){const t=await this.token();return this.call(this.url(path)+q,{...o,headers:{authorization:'Bearer '+t,'content-type':'application/json'}})}
  async id(){await this.token();return this.s.uid}
  async read(path,only=[]){const[st,j]=await this.req(path,{},only.length?'?'+only.map(k=>'mask.fieldPaths='+k).join('&'):'');if(st===404&&!/does not exist/i.test(j&&j.error&&j.error.message||''))return null;if(st!==200)fail(st===403?'deny':st===404?'db':'net');return flat(j)}
  /* the clock of the server, known from the last write: the clocks of the phones do not agree */now(){return Date.now()+(this.skew||0)}
  /* part: only these fields, the others stay */async set(path,o,part){const[st,j]=await this.req(path,{method:'PATCH',body:JSON.stringify({fields:Object.fromEntries(Object.entries(o).map(([k,v])=>[k,typeof v==='number'?{integerValue:String(v)}:{stringValue:v}]))})},part?'?currentDocument.exists=true&'+Object.keys(o).map(k=>'updateMask.fieldPaths='+k).join('&'):'');if(st===200&&j&&j.updateTime)this.skew=Date.parse(j.updateTime)-Date.now();if(st!==200)fail(st===403?'deny':st===404?'db':'net')}
  async list(path,q=''){const[st,j]=await this.req(path,{},q);if(st!==200)fail(st===403?'deny':'net');const L=(j.documents||[]).map(d=>({...flat(d),id:d.name.split('/').pop()}));L.next=j.nextPageToken;return L}
  /* the sheets of a list whose field holds just this */
  async where(from,field,v,limit=60){const t=await this.token(),[st,j]=await this.call(this.url('').slice(0,-1)+':runQuery',{method:'POST',headers:{authorization:'Bearer '+t,'content-type':'application/json'},body:JSON.stringify({structuredQuery:{from:[{collectionId:from}],where:{fieldFilter:{field:{fieldPath:field},op:'EQUAL',value:{stringValue:v}}},limit}})});if(st!==200)fail(st===403?'deny':'net');return j.filter(q=>q.document).map(q=>({...flat(q.document),id:q.document.name.split('/').pop()}))}
  /* one sheet and when it was written last; with that, del takes it away only if nobody has written since */
  async look(path){const[st,j]=await this.req(path);if(st===404)return[null,''];if(st!==200)fail(st===403?'deny':'net');return[flat(j),j.updateTime]}
  async del(path,at){if(!at){const[st]=await this.req(path,{method:'DELETE'});return st===200}const t=await this.token(),u=this.url(path),[st]=await this.call(this.url('').slice(0,-1)+':commit',{method:'POST',headers:{authorization:'Bearer '+t,'content-type':'application/json'},body:JSON.stringify({writes:[{delete:decodeURIComponent(u.slice(u.indexOf('projects/'))),currentDocument:{updateTime:at}}]})});return st===200}
  /* the owner's side */
  async send(mail,n){for(let i=0;i<3;i++){const w=await this.doc('wallet/'+mail,'total');if(await this.write('wallet/'+mail,'total',w.v+n,w.at))return w.v+n}fail('net')}
}
