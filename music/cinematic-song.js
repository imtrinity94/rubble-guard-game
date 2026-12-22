// "Iron Banner (Full Version)": original cinematic war piece built on the game's B theme. D minor, 92 bpm, 48 bars, lifting to E minor for the climax.
const BPM=92,U=15/BPM,BASE=293.66,f=n=>BASE*Math.pow(2,n/12);
const P=m=>m.split(" ").map(x=>{const [n,l]=x.split("/");return [n==="r"?null:+n,+l]});
const THEME=["0/6 3/2 7/8","8/4 7/4 5/4 7/4","3/6 5/2 7/4 10/4","12/16","12/6 10/2 8/8","7/4 8/4 10/4 12/4","15/8 14/4 12/4","12/16"].map(P);
const TCH=[[0,"m"],[8,"M"],[3,"M"],[8,"M"],[5,"m"],[8,"M"],[7,"M"],[0,"m"]];
const INTER=["7/8 5/4 3/4","2/8 0/8","3/8 5/4 7/4","8/16","10/8 8/4 7/4","5/8 3/8","2/4 3/4 5/4 7/4","7/16"].map(P);
const ICH=[[3,"M"],[0,"m"],[3,"M"],[8,"M"],[10,"M"],[5,"m"],[7,"M"],[7,"M"]];
const CALL=[P("0/6 3/2 7/8"),P("8/4 7/4 5/4 7/4"),P("r/16"),P("r/16")];
// sections: [name, bars, melody, chords, transpose, flags]
const PLAN=[["opening",4,CALL,[[0,"m"],[0,"m"],[8,"M"],[7,"M"]],0,{drone:1,horn:1,timpRoll:3}],
 ["first",8,THEME,TCH,0,{strings:1,horn:1,pulse:1,drumsLight:1}],
 ["rise",4,null,[[5,"m"],[8,"M"],[10,"M"],[7,"M"]],0,{strings:1,ost:1,drums:1,swell:1,snareRoll:1}],
 ["full",8,THEME,TCH,0,{strings:1,brass:1,lowBrass:1,ost:1,drums:1,choir:1,harm:1}],
 ["interlude",8,INTER,ICH,0,{strings:1,soloStr:1,bell:1,choirSoft:1}],
 ["battle",4,null,[[0,"m"],[1,"M"],[0,"m"],[7,"M"]],0,{ost:1,drums:1,snareRoll:1,swell:1,lowBrass:1,stabs:1}],
 ["climax",8,THEME,TCH.slice(0,7).concat([[0,"M"]]),2,{strings:1,brass:1,lowBrass:1,ost:1,drums:1,choir:1,harm:1,octave:1}],
 ["ending",4,[P("12/16"),P("r/16"),P("r/16"),P("r/16")],[[0,"M"],[0,"M"],[0,"M"],[0,"M"]],2,{strings:1,brass:1,choir:1,timpRoll:2,final:1}]];
const third=n=>{const S=[0,2,3,5,7,8,10],o=Math.floor(n/12),d=((n%12)+12)%12;let i=S.indexOf(d);if(i<0)return n-3;i-=2;return S[(i+7)%7]+12*(i<0?o-1:o)};
const triad=(r,q)=>[r,r+(q==="m"?3:4),r+7];
function O(c,type,fr,t,end,det=0){const o=c.createOscillator();o.type=type;o.frequency.value=fr;o.detune.value=det;o.start(t);o.stop(end);return o}
function E(c,t,v,a,hold,rel,out){const g=c.createGain();g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(v,t+a);g.gain.setValueAtTime(v,t+Math.max(a,hold));g.gain.linearRampToValueAtTime(0,t+hold+rel);g.connect(out);return g}
function F(c,type,fr,q,out){const l=c.createBiquadFilter();l.type=type;l.frequency.value=fr;l.Q.value=q;l.connect(out);return l}
async function renderSong(){
  const bars=PLAN.reduce((a,p)=>a+p[1],0),dur=bars*16*U+7,sr=44100,c=new OfflineAudioContext(2,Math.ceil(dur*sr),sr);
  const nb=c.createBuffer(1,sr,sr);{const d=nb.getChannelData(0);for(let i=0;i<d.length;i++)d[i]=Math.random()*2-1}
  const ir=c.createBuffer(2,sr*4|0,sr);for(let ch=0;ch<2;ch++){const d=ir.getChannelData(ch);for(let i=0;i<d.length;i++)d[i]=(Math.random()*2-1)*Math.pow(1-i/d.length,2.2)}
  const master=c.createGain(),comp=c.createDynamicsCompressor(),verb=c.createConvolver(),vs=c.createGain();
  master.gain.value=.4;comp.threshold.value=-14;comp.ratio.value=3;comp.attack.value=.01;comp.release.value=.3;master.connect(comp).connect(c.destination);verb.buffer=ir;vs.gain.value=.5;vs.connect(verb).connect(master);
  const N=(t,d,type,fr,v,out,q=1)=>{const s=c.createBufferSource(),fl=c.createBiquadFilter(),g=c.createGain();s.buffer=nb;fl.type=type;fl.frequency.value=fr;fl.Q.value=q;g.gain.setValueAtTime(v,t);g.gain.exponentialRampToValueAtTime(.001,t+d);s.connect(fl).connect(g).connect(out||master);s.start(t,Math.random()*.4,d+.05)};
  const send=g=>{g.connect(vs);return g};
  // instruments
  const brass=(n,t,len,v)=>{const g=send(E(c,t,v,.09,len*.93,.4,master)),lp=c.createBiquadFilter();lp.type="lowpass";lp.frequency.setValueAtTime(600,t);lp.frequency.linearRampToValueAtTime(2800,t+.3);lp.frequency.linearRampToValueAtTime(2000,t+len);lp.connect(g);
    const vib=O(c,"sine",5,t,t+len+.6),vg=c.createGain();vg.gain.setValueAtTime(0,t);vg.gain.linearRampToValueAtTime(f(n)*.008,t+.5);vib.connect(vg);for(const d of [-9,0,9]){const o=O(c,"sawtooth",f(n),t,t+len+.6,d);vg.connect(o.frequency);o.connect(lp)}};
  const horn=(n,t,len,v)=>{const g=send(E(c,t,v,.15,len*.93,.5,master)),lp=F(c,"lowpass",1100,1,g);const vib=O(c,"sine",4.6,t,t+len+.7),vg=c.createGain();vg.gain.setValueAtTime(0,t);vg.gain.linearRampToValueAtTime(f(n)*.006,t+.6);vib.connect(vg);
    for(const [ty,d] of [["sawtooth",-4],["triangle",4]]){const o=O(c,ty,f(n),t,t+len+.7,d);vg.connect(o.frequency);o.connect(lp)}};
  const lowBrass=(n,t,len)=>{const g=send(E(c,t,.09,.06,len*.9,.3,master)),lp=F(c,"lowpass",650,1.5,g);for(const d of [-6,6])O(c,"sawtooth",f(n-24),t,t+len+.4,d).connect(lp)};
  const strings=(notes,t,len,v)=>{for(const n of notes){const g=send(E(c,t,v,.7,len-.2,1,master)),lp=F(c,"lowpass",1800,.7,g);for(const d of [-13,-5,5,13])O(c,"sawtooth",f(n-12),t,t+len+1.3,d).connect(lp)}};
  const soloStr=(n,t,len)=>{const g=send(E(c,t,.07,.25,len*.95,.6,master)),lp=F(c,"lowpass",2600,1,g);const vib=O(c,"sine",5.8,t,t+len+.7),vg=c.createGain();vg.gain.setValueAtTime(0,t);vg.gain.linearRampToValueAtTime(f(n)*.009,t+.4);vib.connect(vg);for(const d of [-4,4]){const o=O(c,"sawtooth",f(n),t,t+len+.7,d);vg.connect(o.frequency);o.connect(lp)}};
  const choir=(notes,t,len,v)=>{for(const n of notes)for(const fm of [730,1090]){const g=send(E(c,t,v,1,len-.2,1.2,master)),bp=F(c,"bandpass",fm,6,g);for(const d of [-11,0,11])O(c,"sawtooth",f(n-12),t,t+len+1.4,d).connect(bp)}};
  const ost=(n,t)=>{const g=E(c,t,.06,.004,U*.55,.05,master),lp=F(c,"lowpass",1500,1,g);O(c,"sawtooth",f(n-12),t,t+U,-6).connect(lp);O(c,"sawtooth",f(n-12),t,t+U,6).connect(lp)};
  const bell=(n,t,len)=>{const g=send(E(c,t,.06,.003,.05,len*1.5,master));O(c,"sine",f(n+12),t,t+len*2).connect(g);const g2=send(E(c,t,.02,.003,.02,len*.7,master));O(c,"sine",f(n+12)*4.02,t,t+len).connect(g2)};
  const taiko=(t,v=.9)=>{const o=O(c,"sine",82,t,t+1.6),g=send(E(c,t,v,.002,.05,1.1,master));o.frequency.exponentialRampToValueAtTime(46,t+.6);o.connect(g);N(t,.28,"lowpass",500,.5*v)};
  const timp=(n,t,v=.5)=>{const o=O(c,"sine",f(n-24),t,t+1.2),g=send(E(c,t,v,.003,.04,.9,master));o.connect(g);N(t,.12,"lowpass",350,.3*v)};
  const snare=(t,v)=>{N(t,.13,"bandpass",2200,v,master,.9);N(t,.2,"bandpass",1800,v*.4,vs,.8)};
  const swell=(t,len)=>{const s=c.createBufferSource(),fl=c.createBiquadFilter(),g=c.createGain();s.buffer=nb;s.loop=true;fl.type="highpass";fl.frequency.value=4500;g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(.22,t+len);g.gain.linearRampToValueAtTime(0,t+len+.05);s.connect(fl).connect(g).connect(vs);s.connect(fl);s.start(t);s.stop(t+len+.1);N(t+len,1.8,"highpass",3500,.25,vs)};
  let bar0=0;
  for(const [name,len,mel,chs,tr,X] of PLAN){
    for(let b=0;b<len;b++){
      const B=bar0+b,t0=.05+B*16*U,[r0,q]=chs[b%chs.length],root=r0+tr,chord=triad(root,q),bl=16*U,loud=X.brass?1:0;
      if(X.drone&&b===0){const g=send(E(c,t0,.06,2,len*bl-1,2,master)),lp=F(c,"lowpass",500,1,g);for(const d of [-7,7])O(c,"sawtooth",f(root-24),t0,t0+len*bl+2.5,d).connect(lp)}
      if(X.strings)strings(chord,t0,bl,X.brass?.03:.026);
      if(X.choir)choir(chord,t0,bl,.028);if(X.choirSoft)choir(chord,t0,bl,.016);
      if(X.lowBrass)lowBrass(root,t0,bl*.5),lowBrass(root+(b%2?7:0),t0+bl*.5,bl*.5);
      if(mel){let p=0;for(const [n0,l] of mel[b%mel.length]){const t=t0+p*U,lnt=l*U;p+=l;if(n0===null)continue;const n=n0+tr;
        if(X.horn)horn(n-12,t,lnt,name==="opening"?.11:.1);
        if(X.brass){brass(n-12,t,lnt,.1);if(X.harm)brass(third(n)-12,t,lnt,.045);if(X.octave)brass(n,t,lnt,.04)}
        if(X.soloStr)soloStr(n-12,t,lnt);if(X.bell)bell(n,t,lnt)}}
      for(let s=0;s<16;s++){const t=t0+s*U;
        if(X.pulse&&s%4===0)ost(root,t);
        if(X.ost)ost(chord[[0,0,2,0,1,0,2,0][s%8]]+(s%8===0?0:12),t);
        if(X.drums&&(s===0||s===6||s===8||s===12&&b%2||s===14&&b%4===3))taiko(t,name==="climax"?1:.85);
        if(X.drumsLight&&(s===0||s===8))taiko(t,.5);
        if(X.drums&&s%4===2)N(t,.05,"bandpass",5000,.06,master,3);
        if(X.snareRoll){const k=b/len+s/16/len,every=k<.5?2:1;if(s%every===0)snare(t,.08+.25*k)}
        if(X.stabs&&(s===0||s===3||s===6||s===10))brass(chord[0],t,U*1.4,.09),brass(chord[1],t,U*1.4,.06)}
      if(X.timpRoll&&b===X.timpRoll){for(let k=0;k<32;k++)timp(root,t0+k*U/2,.12+.5*k/32)}
      if(X.swell&&b===len-1)swell(t0,bl);
      if(X.final&&b===len-1){taiko(t0+bl,1);brass(root-12,t0+bl,.8,.12);brass(root,t0+bl,.8,.06);N(t0+bl,3,"highpass",3000,.3,vs)}
      if(name==="climax"&&b===0){taiko(t0,1.1);N(t0,3,"highpass",3500,.35,vs)}
      if(name==="full"&&b===0){N(t0,2.5,"highpass",3500,.3,vs)}}
    bar0+=len}
  window.__buf=await c.startRendering();return [window.__buf.duration.toFixed(1),bars]}
function chunk(i,secs){const b=window.__buf,sr=b.sampleRate,a=i*secs*sr,n=Math.min(b.length-a,secs*sr);if(n<=0)return "";const L=b.getChannelData(0),R=b.getChannelData(1),o=new Int16Array(n*2);
  for(let k=0;k<n;k++){o[2*k]=Math.max(-1,Math.min(1,L[a+k]))*32767;o[2*k+1]=Math.max(-1,Math.min(1,R[a+k]))*32767}let s='';const u=new Uint8Array(o.buffer);for(let k=0;k<u.length;k+=32768)s+=String.fromCharCode(...u.subarray(k,k+32768));return btoa(s)}
