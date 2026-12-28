// Halabja, and then Khurmal, on the map of Sirwan: tools/halabja/join.py and tools/khurmal/join.py wrote their files in the metres of Sirwan's map. Everything of theirs is put behind what is there,
// so that every number (house, street, crossing) and every code of Sirwan stays what it was.
/* a: what is there {meta,h,cover,roads,rivers}, heights already added up; b: the same of the next town, whose W, H and x0, z0 are those of the wider ground. That ground keeps what a has */
export function joinMaps(a,b){const M=a.meta,J=b.meta,{W,H}=J,w=M.W,hh=M.H,Q=new Int16Array(b.h),K=new Uint8Array(b.cover);
  for(let j=0;j<H;j++){let v=0;for(let i=0;i<W;i++)Q[j*W+i]=v+=Q[j*W+i]}const x0=J.x0??M.x0,z0=J.z0??M.z0,oi=(M.x0-x0)/M.C,oj=(M.z0-z0)/M.C;for(let j=0;j<hh;j++)Q.set(a.h.subarray(j*w,j*w+w),(j+oj)*W+oi);
  for(let j=0;j<hh/2;j++)K.set(a.cover.subarray(j*w/2*3,(j+1)*w/2*3),((j+oj/2)*W/2+oi/2)*3);
  const n0=M.nodes.length,e0=M.edges.length,p0=M.city.pylons.length,A=new Float32Array(a.roads),B=new Float32Array(b.roads),RA=new Float32Array(a.rivers),RB=new Float32Array(b.rivers),L=[],EL=[];
  /* the streets that cross the border between the two old squares */
  for(const[[x,z],j,k,hw,one,out]of J.links){let n=-1,d=9;for(let i=0;i<n0;i++){const q=Math.hypot(M.nodes[i][0]-x,M.nodes[i][1]-z);if(q<d){d=q;n=i}}if(n<0)continue;const p=M.nodes[n],q=J.nodes[j],s=out?[p,q]:[q,p];for(const v of s)L.push(...v,0);EL.push([out?n:n0+j,out?n0+j:n,k,2,hw,one])}
  const R=new Float32Array(A.length+B.length+L.length);R.set(A);R.set(B,A.length);R.set(L,A.length+B.length);const V=new Float32Array(RA.length+RB.length);V.set(RA);V.set(RB,RA.length);
  for(const n of J.nodes)M.nodes.push(n);for(const[x,y,...r]of J.edges)M.edges.push([x+n0,y+n0,...r]);M.edges.push(...EL);M.rivers.push(...J.rivers);M.lakes.push(...J.lakes);M.towns.push(...J.towns);
  const C=M.city;if(C.sf)C.sf+=(J.sf||'0'.repeat(B.length/4))+'0'.repeat(L.length/4);for(const k of['urban','orch','pylons'])C[k].push(...J[k]);C.wires.push(...J.wires.map(q=>q.map(i=>i+p0)));C.cross.push(...J.cross.map(([i,s])=>[i+e0,s]));
  const mo={parks:J.parks,pitch:J.pitch,paths:J.paths,parking:J.parking,mosque:J.mosque,e0,n0,center:J.center,home:J.home,nt:J.nt||0,x:J.x,z:J.z,hb:J.hb||0};if(C.more)(C.more.next=C.more.next||[]).push(mo);else C.more=mo;M.falls=[...(M.falls||[]),...(J.falls||[])];M.W=W;M.H=H;M.x0=x0;M.z0=z0;const a0=M.x0,b0=M.z0,a1=a0+W*M.C,b1=b0+H*M.C;M.region=[[a0,b0],[a1,b0],[a1,b1],[a0,b1]];return{meta:M,h:Q,cover:K,roads:R,rivers:V}}
