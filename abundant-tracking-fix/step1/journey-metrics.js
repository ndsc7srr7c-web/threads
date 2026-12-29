(()=>{
 'use strict';
 if(window.abInspection||window.navigator?.webdriver||window.navigator?.globalPrivacyControl||window.navigator?.doNotTrack==='1'||window.doNotTrack==='1')return;
 const storage='ab-journey-v1',life=1800000,topLevel=window.top===window;
 const routes=/^\/(?:en|ja|zh-Hans|zh-Hant|vi|th)(?=\/|$)/;
 const locale=location.pathname.match(routes)?.[0].slice(1)||'ko';
 const path=location.pathname.replace(routes,'').replace(/\/index\.html$/,'/').replace(/\/$/,'');
 const isHome=path===''&&!!document.querySelector('main .editorial-hero'),isBooking=path==='/booking';
 const valid=v=>v&&/^[a-f0-9]{32}$/.test(v.key)&&Number.isSafeInteger(v.at)&&Date.now()>=v.at&&Date.now()-v.at<life;
 const read=()=>{try{const v=JSON.parse(sessionStorage.getItem(storage));return valid(v)?v:null}catch{return null}};
 let memory=read();
 const current=()=>read()||(valid(memory)?memory:null);
 function save(v){memory=v;try{sessionStorage.setItem(storage,JSON.stringify(v))}catch{}}
 function send(v){
  try{const body=JSON.stringify({key:v.key,locale:v.locale,device:v.device,reach:v.reach,depth:v.depth,last:v.last,seq:v.seq,flags:v.flags});
   fetch('/api/journey',{method:'POST',keepalive:true,credentials:'omit',referrerPolicy:'origin',headers:{'Content-Type':'application/json'},body}).catch(()=>{});
  }catch{}
 }
 function set(patch,force=false){
  const v=current();if(!v)return;
  const next={...v,...patch,reach:v.reach|(patch.reach||0),depth:Math.max(v.depth,patch.depth||0),flags:v.flags|(patch.flags||0)};
  if(!force&&next.reach===v.reach&&next.depth===v.depth&&next.last===v.last&&next.flags===v.flags)return;
  next.seq=v.seq+1;save(next);send(next);
 }
 function ensure(){
  if(!isHome||!topLevel||document.visibilityState!=='visible')return null;
  let v=current();if(v)return v;
  try{v={key:Array.from(crypto.getRandomValues(new Uint8Array(16)),x=>x.toString(16).padStart(2,'0')).join(''),at:Date.now(),locale,device:matchMedia('(max-width:760px)').matches?'mobile':'desktop',reach:0,depth:0,last:-1,seq:1,flags:0};lastDepth=depth();save(v);send(v);return v}catch{return null}
 }
 // A popup booking frame is not an intentional navigation. Count only an
 // actual trusted form interaction; the server alone records saved receipts.
 if(isBooking){
  const form=document.getElementById('f');
  if(form){
   const interacted=e=>{if(!e.isTrusted)return;set({flags:4|16})};
   ['input','change','submit'].forEach(type=>form.addEventListener(type,interacted,true));
   form.addEventListener('formdata',e=>{const v=current();if(v)e.formData.set('journeyKey',v.key)});
  }
 }
 if(!topLevel)return;
 if(!isHome){
  if(document.visibilityState==='visible')set({flags:isBooking?4:/^\/cases(?:\/|$)/.test(path)?2:1});
  document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible')set({flags:isBooking?4:/^\/cases(?:\/|$)/.test(path)?2:1})});
  return;
 }
 // The first matching selector wins: the cost table is nested inside FAQ.
 const zones=[
  [5,'#cost-compare table'],[0,'main .editorial-hero'],[1,'#ab-channels'],[2,'main .areas,main .ask-area'],[3,'#portfolio'],[4,'#consultation-guide,#visit-planning'],[6,'#reviews'],[7,'#director'],[8,'main .academy-callout'],[9,'#press'],[10,'#location'],[11,'#contact'],[12,'footer']
 ];
 function depth(){const max=document.documentElement.scrollHeight-window.innerHeight;return max>0?Math.max(0,Math.min(100,Math.floor(window.scrollY/max*100+.05))):100}
 function zone(){
  if(document.visibilityState!=='visible')return -1;
  // Sample a meaningful reading area, avoiding fixed navigation/overlays.
  const y=window.innerHeight*.45,x=window.innerWidth*.5;
  const e=document.elementFromPoint(x,y);if(!e)return -1;
  for(const [id,selector] of zones)if(e.closest(selector))return id;
  return -1;
 }
 let timer=null,lastDepth=0,raf=0;
 function observe(){
  if(document.visibilityState!=='visible'||!ensure())return;
  lastDepth=Math.max(lastDepth,depth());
  const v=current();if(v&&Math.floor(lastDepth/5)>Math.floor(v.depth/5))set({depth:lastDepth});
  if(timer!==null)clearTimeout(timer);
  timer=setTimeout(()=>{timer=null;const region=zone(),v=current();if(v&&region>=0)set({reach:1<<region,last:region,depth:Math.max(lastDepth,depth())});},800);
 }
 function scroll(){if(!raf)raf=requestAnimationFrame(()=>{raf=0;observe()})}
 function flush(){if(timer!==null){clearTimeout(timer);timer=null}const v=current();if(v)set({depth:Math.max(lastDepth,depth())},true)}
 window.addEventListener('scroll',scroll,{passive:true});
 window.addEventListener('resize',scroll);
 window.addEventListener('hashchange',observe);
 window.addEventListener('pageshow',observe);
 window.addEventListener('pagehide',flush);
 document.addEventListener('close',observe,true);
 document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible')observe();else flush()});
 document.addEventListener('click',e=>{
  if(!e.isTrusted||e.button!==0)return;
  const a=e.target.closest?.('a[href]');if(!a||a.hasAttribute('download')||!current())return;
  try{
   const u=new URL(a.href,location.href);
   if(u.origin===location.origin){
    const dest=u.pathname.replace(routes,'').replace(/\/index\.html$/,'/').replace(/\/$/,'');
    if(dest==='/booking')set({flags:64,depth:depth()});
    else if(u.pathname!==location.pathname)set({flags:128,depth:depth()});
   }else if(u.protocol==='tel:'||u.protocol==='mailto:'||/^(?:pf\.kakao\.com|talk\.naver\.com|line\.me|wa\.me|api\.whatsapp\.com)$/.test(u.hostname))set({flags:8,depth:depth()});
   else if(/^https?:$/.test(u.protocol))set({flags:256,depth:depth()});
  }catch{}
 },true);
 observe();
})();
