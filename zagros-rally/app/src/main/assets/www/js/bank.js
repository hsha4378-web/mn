/* Coins that are sold by hand, without a shop of apps and without the internet. Every game has a number of its own; the seller makes a code for that number and that sum, signed with the
   seller's key. The game only knows the public half (PUB), so nobody can make codes from what is in here. The key itself is never in the game or the repository: the seller pastes it once
   into the same field, which opens the seller's side and the test mode on that phone only. A code works once, and only in the game it was made for. */
const PUB=["EaoypodONLSgvJ_x1i3R5-uPiNFXi0OoOlqJRAqryCI","DWvESeO6Y_sqiy4Dn1YbZY927yf0FGsjBSph6BfHVks"],AB='0123456789ABCDEFGHJKMNPQRSTVWXYZ',KO='zr-owner',KB='zr-bank',KS='zr-sales',ALG={name:'ECDSA',hash:'SHA-256'},CV={name:'ECDSA',namedCurve:'P-256'},MAX=1e7;
const get=(k,d)=>{try{return JSON.parse(localStorage.getItem(k))??d}catch(e){return d}},put=(k,v)=>{try{localStorage.setItem(k,JSON.stringify(v));return true}catch(e){return false}};
const west=s=>String(s).replace(/[٠-٩]/g,c=>c.charCodeAt(0)-0x660).replace(/[۰-۹]/g,c=>c.charCodeAt(0)-0x6f0),norm=s=>west(s).toUpperCase().replace(/O/g,'0').replace(/[IL]/g,'1');
const enc=b=>{let s='',v=0,n=0;for(const x of b){v=v<<8|x;n+=8;while(n>=5){n-=5;s+=AB[v>>n&31]}v&=(1<<n)-1}return n?s+AB[v<<5-n&31]:s},dec=s=>{const b=[];let v=0,n=0;for(const c of s){const i=AB.indexOf(c);if(i<0)return null;v=v<<5|i;n+=5;if(n>=8){n-=8;b.push(v>>n&255)}v&=(1<<n)-1}return new Uint8Array(b)};
/* the last sign of a number checks the others, so that a slip of the pen is seen before anything is sold */
const chk=s=>{let n=7;for(let i=0;i<7;i++)n+=AB.indexOf(s[i])*(2*i+1);return AB[n&31]},msg=(id,h)=>new TextEncoder().encode('kd1|'+id+'|'+enc(h));
export const idOk=s=>{const q=norm(s).replace(/[^0-9A-Z]/g,'');return q.length===8&&[...q].every(c=>AB.includes(c))&&chk(q)===q[7]?q:null},num=s=>+west(s).replace(/[^0-9]/g,'');
const priv=d=>crypto.subtle.importKey('jwk',{kty:'EC',crv:'P-256',x:PUB[0],y:PUB[1],d},CV,false,['sign']),pub=()=>crypto.subtle.importKey('jwk',{kty:'EC',crv:'P-256',x:PUB[0],y:PUB[1]},CV,false,['verify']);
/* the game given to other people: nothing can turn it into the owner's */
export const PUB_GAME=typeof location!=='undefined'&&new URLSearchParams(location.search).has('pub');
export class Bank{
  constructor(){const b=get(KB,null);this.b=b&&idOk(b.id||'')?{used:[],...b}:null;if(!this.b){const r=crypto.getRandomValues(new Uint8Array(7));let s='';for(const x of r)s+=AB[x&31];this.b={id:s+chk(s),used:[]};put(KB,this.b)}}
  get owner(){return!PUB_GAME&&!!get(KO,null)}
  get id(){return this.b.id}
  get sales(){return get(KS,[])}
  sold(s){put(KS,[s,...this.sales].slice(0,300))}
  /* what was put into the field: a code, or the seller's key. add(n) gives the coins and says whether they were really kept */
  async take(t,add){t=String(t);const o=/KDOWNER-([\w-]{43})/.exec(t.replace(/\s/g,''));if(o)return PUB_GAME?{e:'bad'}:this.open(o[1]);
    const c=/KD1([0-9A-Z]{116})/.exec(norm(t).replace(/[\s\u200b-\u200f\u202a-\u202e\u2066-\u2069]/g,'')),b=c&&dec(c[1]);if(!b)return{e:'bad'};
    const h=b.slice(0,8),n=new DataView(h.buffer).getUint32(4),k=enc(h);if(this.b.used.includes(k))return{e:'used'};
    if(!await crypto.subtle.verify(ALG,await pub(),b.slice(8,72),msg(this.id,h)))return{e:'other'};if(this.b.used.includes(k))return{e:'used'};
    this.b.used.push(k);if(!put(KB,this.b)){this.b.used.pop();return{e:'full'}}if(add(n)===false){this.b.used.pop();put(KB,this.b);return{e:'full'}}return{n}}
  async open(d){try{const m=new Uint8Array(8);if(!await crypto.subtle.verify(ALG,await pub(),await crypto.subtle.sign(ALG,await priv(d),m),m))return{e:'key'}}catch(e){return{e:'key'}}return put(KO,d)?{owner:1}:{e:'full'}}
  async make(id,n){id=idOk(id);if(!id)return{e:'id'};if(!(n>=1&&n<=MAX)||n%1)return{e:'n'};const h=crypto.getRandomValues(new Uint8Array(8));new DataView(h.buffer).setUint32(4,n);
    const s=new Uint8Array(await crypto.subtle.sign(ALG,await priv(get(KO,'')),msg(id,h))),b=new Uint8Array(72);b.set(h);b.set(s,8);const c='KD1'+enc(b);put(KS,[{t:Date.now(),id,n,c},...this.sales].slice(0,300));return{c,id,n}}
}
