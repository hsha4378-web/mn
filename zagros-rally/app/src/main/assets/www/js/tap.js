// Listens to the finished sound of the game while it is filmed (js/audio.js tap): 16 bit, two channels, in pieces of 4096 with their start time.
const N=4096;
registerProcessor('tap',class extends AudioWorkletProcessor{
  constructor(){super();this.b=new Int16Array(N*2);this.n=0;this.t=0;this.on=true;this.port.onmessage=()=>{this.on=false}}
  process(I){const i=I[0],l=i&&i[0],r=i&&i[1]||l,c=v=>v>1?32767:v<-1?-32768:v*32767|0;if(!this.n)this.t=currentTime;const k=l?l.length:128;
    for(let j=0;j<k;j++){const q=(this.n+j)*2;this.b[q]=l?c(l[j]):0;this.b[q+1]=l?c(r[j]):0}
    if((this.n+=k)>=N){const b=this.b.buffer;this.port.postMessage({t:this.t,b},[b]);this.b=new Int16Array(N*2);this.n=0}return this.on}
});
