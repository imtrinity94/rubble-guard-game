// "Hold the Yard (Full Version)": original synth action track built on the game's main hook. E minor, 128 bpm, 72 bars.
const BPM=128,U=15/BPM,BASE=329.63,f=n=>BASE*Math.pow(2,n/12);
const P=m=>m.split(" ").map(x=>{const [n,l]=x.split("/");return [n==="r"?null:+n,+l]});
const HOOK=["0/3 3/3 7/2 10/4 7/4","5/3 7/3 3/2 2/8","0/3 3/3 7/2 10/4 12/4","14/8 15/4 14/4","12/3 10/3 7/2 10/8","8/3 7/3 5/2 3/8","2/3 3/3 5/2 7/4 10/4","7/12 r/4"].map(P);
const HCH=[[0,"m"],[8,"M"],[0,"m"],[10,"M"],[5,"m"],[8,"M"],[10,"M"],[0,"m"]];
const VERSE=["7/4 r/2 7/2 10/4 8/4","7/6 5/2 3/8","3/4 r/2 3/2 7/4 5/4","3/6 2/2 0/8","7/4 r/2 7/2 10/4 8/4","7/6 5/2 3/8","3/4 r/2 3/2 7/4 5/4","2/4 3/4 5/4 7/4"].map(P);
const VCH=[[0,"m"],[8,"M"],[5,"m"],[7,"M"],[0,"m"],[8,"M"],[5,"m"],[7,"M"]];
const BRIDGE=["12/8 15/8","14/8 10/8","12/8 8/4 7/4","7/16"].map(P),BCH=[[8,"M"],[10,"M"],[5,"m"],[7,"M"]];
// sections: [name, bars, melody, chords, flags]
const PLAN=[["intro",8,null,HCH,{arp:1,pad:1,filt:1,kickFrom:4}],["verse",8,VERSE,VCH,{arp:1,pad:1,kick:1,clap:1,sub:1}],["build",4,null,HCH.slice(0,4),{arp:1,pad:1,roll:1,riser:1}],
  ["drop",16,HOOK,HCH,{arp:1,pad:1,kick:1,clap:1,sub:1,bass:1,hats:1,harm2:1}],["break",8,HOOK,HCH,{pad:1,bell:1}],["bridge",4,BRIDGE,BCH,{pad:1,arp:1,kick:1,sub:1}],["build",4,null,BCH,{arp:1,pad:1,roll:1,riser:1}],
  ["drop",16,HOOK,HCH,{arp:1,pad:1,kick:1,clap:1,sub:1,bass:1,hats:1,harm:1,oct:1,perc:1}],["outro",8,HOOK.slice(0,4).concat(HOOK.slice(0,4)),HCH,{arp:1,pad:1,filtOut:1,kickTo:4}]];
const third=n=>{const S=[0,2,3,5,7,8,10],o=Math.floor(n/12),d=((n%12)+12)%12;let i=S.indexOf(d);if(i<0)return n-3;i-=2;return S[(i+7)%7]+12*(i<0?o-1:o)};
const triad=(r,q)=>[r,r+(q==="m"?3:4),r+7];
function O(c,type,fr,t,end,det=0){const o=c.createOscillator();o.type=type;o.frequency.value=fr;o.detune.value=det;o.start(t);o.stop(end);return o}
function E(c,t,v,a,hold,rel,out){const g=c.createGain();g.gain.setValueAtTime(0,t);g.gain.linearRampToValueAtTime(v,t+a);g.gain.setValueAtTime(v,t+Math.max(a,hold));g.gain.linearRampToValueAtTime(0,t+hold+rel);g.connect(out);return g}
function LP(c,fr,q,out){const l=c.createBiquadFilter();l.type="lowpass";l.frequency.value=fr;l.Q.value=q;l.connect(out);return l}
async function renderSong(){
  const bars=PLAN.reduce((a,p)=>a+p[1],0),dur=bars*16*U+4,sr=44100,c=new OfflineAudioContext(2,Math.ceil(dur*sr),sr);
  const nb=c.createBuffer(1,sr,sr);{const d=nb.getChannelData(0);for(let i=0;i<d.length;i++)d[i]=Math.random()*2-1}
  const ir=c.createBuffer(2,sr*2.4|0,sr);for(let ch=0;ch<2;ch++){const d=ir.getChannelData(ch);for(let i=0;i<d.length;i++)d[i]=(Math.random()*2-1)*Math.pow(1-i/d.length,3)}
  const master=c.createGain(),comp=c.createDynamicsCompressor(),verb=c.createConvolver(),vs=c.createGain(),duck=c.createGain(),tone=c.createBiquadFilter();
  master.gain.value=.42;comp.threshold.value=-12;comp.ratio.value=3.5;comp.attack.value=.005;comp.release.value=.15;master.connect(comp).connect(c.destination);
  verb.buffer=ir;vs.gain.value=.24;vs.connect(verb).connect(master);tone.type="lowpass";tone.frequency.value=18000;tone.connect(duck);duck.connect(master);duck.connect(vs);
  const N=(t,d,type,fr,v,out,q=1)=>{const s=c.createBufferSource(),fl=c.createBiquadFilter(),g=c.createGain();s.buffer=nb;fl.type=type;fl.frequency.value=fr;fl.Q.value=q;g.gain.setValueAtTime(v,t);g.gain.exponentialRampToValueAtTime(.001,t+d);s.connect(fl).connect(g).connect(out||master);s.start(t,Math.random()*.4,d+.05)};
  // one shared echo for the lead
  const echo=c.createGain(),dl=c.createDelay(1),fb=c.createGain();dl.delayTime.value=U*3;fb.gain.value=.32;echo.connect(dl).connect(fb).connect(dl);fb.connect(vs);
  const ws=c.createWaveShaper(),cur=new Float32Array(256);for(let i=0;i<256;i++){const x=i/128-1;cur[i]=Math.tanh(2.2*x)}ws.curve=cur;const subBus=c.createGain();subBus.connect(ws).connect(master);
  const lead=(n,t,len,v,soft)=>{const g=E(c,t,v,.01,len*.9,.12,tone),lp=LP(c,soft?1800:3400,3,g);for(const d of [-10,10])O(c,soft?"triangle":"sawtooth",f(n),t,t+len+.2,d).connect(lp);
    g.connect(echo)};
  const bell=(n,t,len)=>{const g=E(c,t,.08,.004,.05,len*1.6,master);g.connect(vs);O(c,"sine",f(n+12),t,t+len*2).connect(g);const g2=E(c,t,.03,.004,.02,len,master);O(c,"sine",f(n+12)*3.01,t,t+len).connect(g2)};
  const kick=(t,v=1)=>{duck.gain.setValueAtTime(.2,t);duck.gain.linearRampToValueAtTime(1,t+U*3.2);const o=O(c,"sine",170,t,t+.45),g=E(c,t,v,.002,.06,.32,master);o.frequency.exponentialRampToValueAtTime(44,t+.14);o.connect(g);N(t,.02,"highpass",3000,.25*v)};
  const sub=(n,t,len,glide)=>{const o=O(c,"sine",f(n-36),t,t+len+.1),g=E(c,t,.55,.005,len*.85,.08,subBus);if(glide!=null)o.frequency.exponentialRampToValueAtTime(f(glide-36),t+len);
    o.connect(g)};
  const clap=(t,v=.5)=>{for(const k of [0,.008,.017])N(t+k,.16,"bandpass",1300,v*.7,master,.8);N(t,.25,"bandpass",1100,v*.4,vs,.6)};
  let bar0=0;
  for(const [name,len,mel,chs,F] of PLAN){
    for(let b=0;b<len;b++){
      const B=bar0+b,t0=.05+B*16*U,[root,q]=chs[b%chs.length],chord=triad(root,q),last=b===len-1,second=b>=8;
      // gradual filter on intro and outro
      if(F.filt&&b===0){tone.frequency.setValueAtTime(500,t0);tone.frequency.exponentialRampToValueAtTime(16000,t0+len*16*U)}
      if(F.filtOut&&b===0){tone.frequency.setValueAtTime(16000,t0);tone.frequency.exponentialRampToValueAtTime(600,t0+len*16*U)}
      if(name==="drop"&&b===0){tone.frequency.setValueAtTime(18000,t0);const o=O(c,"sine",120,t0,t0+2),g=E(c,t0,.7,.002,.1,1.6,master);o.frequency.exponentialRampToValueAtTime(30,t0+1.6);o.connect(g);N(t0,1.8,"lowpass",900,.6,vs)}
      if(mel){let p=0;for(const [n,l] of mel[b%mel.length]){const t=t0+p*U;p+=l;if(n===null)continue;
        if(F.bell)bell(n,t,l*U);else{lead(n,t,l*U,name==="verse"?.075:.09,name==="verse");if(F.harm||F.harm2&&second)lead(third(n),t,l*U,.04);if(F.oct&&second)lead(n+12,t,l*U,.035,1)}}}
      if(F.pad){const pl=16*U;for(const n of chord){const g=E(c,t0,name==="break"?.04:.025,name==="break"?1:.3,pl-.3,.5,F.bell?master:duck);if(F.bell)g.connect(vs);const lp=LP(c,name==="break"?1500:2200,1,g);for(const d of [-14,14])O(c,"sawtooth",f(n-12),t0,t0+pl+.6,d).connect(lp)}}
      for(let s=0;s<16;s++){const t=t0+s*U;
        if(F.arp){const g=E(c,t,.045,.003,U*.8,.04,tone),lp=LP(c,1200+1400*Math.sin(B*16+s),6,g);O(c,"sawtooth",f(chord[[0,1,2,1][s%4]]+[0,12][s>>3&1]),t,t+U).connect(lp)}
        const kOn=F.kick||F.kickFrom!=null&&b>=F.kickFrom||F.kickTo!=null&&b<F.kickTo;
        if(kOn&&s%4===0)kick(t);
        if(F.clap&&(s===4||s===12))clap(t);
        if(F.hats){if(s%4===2)N(t,.14,"highpass",7000,.12);N(t,.03,"highpass",9500,s%2?.06:.03)}else if(kOn&&s%2===1)N(t,.04,"highpass",9000,.1);
        if(F.perc&&(s===3||s===11||s===14))N(t,.06,"bandpass",4200,.18,master,4);
        // 808-style bass beat: syncopated hits with a slide into the next chord on the last bar of each 4
        if(F.sub){const pat={0:6,6:4,10:2,12:4}[s];if(pat){const nx=chs[(b+1)%chs.length][0],glide=s===12&&b%4===3?nx:null;sub(root+(s===12&&b%2?12:0),t,pat*U,glide==null?null:glide)}}
        // rolling saw bass in the drops, off the kick
        if(F.bass&&s%4!==0){const g=E(c,t,.13,.003,U*.7,.03,duck),lp=LP(c,700+500*(s%4===2),5,g);O(c,"sawtooth",f(root-24+(s%8===6?12:0)),t,t+U).connect(lp)}
        // build: snare roll speeding up and a white-noise riser
        if(F.roll){const every=b<2?4:b<3?2:1;if(s%every===0)N(t,.1,"bandpass",1800,.12+.18*(b*16+s)/(len*16),master,.8)}}
      if(F.riser&&b===0){const s=c.createBufferSource(),fl=c.createBiquadFilter(),g=c.createGain(),T=len*16*U;s.buffer=nb;s.loop=true;fl.type="bandpass";fl.Q.value=2;fl.frequency.setValueAtTime(400,t0);fl.frequency.exponentialRampToValueAtTime(9000,t0+T);g.gain.setValueAtTime(0,t0);g.gain.linearRampToValueAtTime(.3,t0+T);g.gain.linearRampToValueAtTime(0,t0+T+.02);s.connect(fl).connect(g).connect(master);s.start(t0);s.stop(t0+T+.05)}
    }
    bar0+=len}
  window.__buf=await c.startRendering();return [window.__buf.duration.toFixed(1),bars]}
function chunk(i,secs){const b=window.__buf,sr=b.sampleRate,a=i*secs*sr,n=Math.min(b.length-a,secs*sr);if(n<=0)return "";const L=b.getChannelData(0),R=b.getChannelData(1),o=new Int16Array(n*2);
  for(let k=0;k<n;k++){o[2*k]=Math.max(-1,Math.min(1,L[a+k]))*32767;o[2*k+1]=Math.max(-1,Math.min(1,R[a+k]))*32767}let s='';const u=new Uint8Array(o.buffer);for(let k=0;k<u.length;k+=32768)s+=String.fromCharCode(...u.subarray(k,k+32768));return btoa(s)}
