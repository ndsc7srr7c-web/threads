// Only a short-lived attempt key and allowlisted categories leave this module.
// No input values, validation messages, referrer, visitor ID or URL are collected.
(()=>{
 'use strict';
 if(window.abInspection===true||window.navigator?.webdriver===true||window.navigator?.globalPrivacyControl===true||
    window.navigator?.doNotTrack==='1'||window.doNotTrack==='1')return;
 const lags=new Set(['same','1','2-7','8-30','unknown']);
 const storage='ab-form-progress-v1', life=30*60*1000;
 const topLevel=window.top===window;
 const booking=/^\/(?:en\/|ja\/|vi\/|zh-Hans\/|zh-Hant\/|th\/)?booking(?:\/index\.html|\/)?$/.test(location.pathname);
 const bits={open:0,name:1,phone:2,area:4,source:8,consent:16,review:32,send:64};
 const fields={name:'name',phone:'phone',area:'area',profileAnswer:'source',consent:'consent'};
 const channels=new Set('chatgpt gemini claude perplexity copilot ai_referral muse_referral instagram facebook youtube linktree naver_referral naver_blog naver_place naver_talk google_referral tistory ameba paid_google paid_naver paid_meta paid_tagged other_referral direct_unknown threads kakao tiktok x xiaohongshu'.split(' '));
 const pages=new Set('home booking part crown hairline temple director front_guide transplant_guide safety_guide aftercare_guide academy other'.split(' '));
 let memory=null;
 function save(v){
  memory=v;
  try{if(v)sessionStorage.setItem(storage,JSON.stringify(v));else sessionStorage.removeItem(storage)}catch{}
 }
 function current(){
  let v;
  try{v=JSON.parse(sessionStorage.getItem(storage))}catch{v=memory}
  if(!v)return null;
  if(typeof v!=='object'){save(null);return null}
  // Older open attempts retain their original key. Their first day is unknown.
  if(!lags.has(v.lag))v.lag='unknown';
  if(!Number.isInteger(v.errors)||v.errors<0||v.errors>63)v.errors=0;
  const age=Date.now()-v.at;
  if(!Number.isSafeInteger(v.at)||!Number.isSafeInteger(v.synced)||age<0||age>=life||typeof v.key!=='string'||!/^[a-f0-9]{32}$/.test(v.key)||
     !Number.isSafeInteger(v.seq)||v.seq<1||!channels.has(v.channel)||!pages.has(v.landing)||
     !['direct','popup','internal'].includes(v.mode)||!Number.isInteger(v.mask)||v.mask<0||v.mask>127||
     typeof v.last!=='string'||!Object.hasOwn(bits,v.last)){save(null);return null}
  return v;
 }
 // A new acquisition can start on a page without a booking form.
 if(topLevel){

  let touched=0;
  const touch=e=>{
   if(document.visibilityState!=='visible'||(e&&!e.isTrusted)||Date.now()-touched<15000)return;
   touched=Date.now();
   const v=current();if(v)refresh(v);
  };
  for(const type of ['pointerdown','keydown','scroll','visibilitychange'])
   document.addEventListener(type,touch,{passive:true});
  touch();
 }
 if(!booking)return;
 const form=document.getElementById('f'),review=document.getElementById('phone-check'),send=document.getElementById('send');
 if(!form||!review||!send)return;
 const shown=el=>!!el&&!el.hidden&&el.getClientRects().length>0&&
   (!el.checkVisibility||el.checkVisibility({visibilityProperty:true}));
 function visible(){
  return document.visibilityState==='visible'&&shown(form)&&(topLevel||shown(window.frameElement));
 }
 function start(){
  const owner=topLevel?window:window.parent;
  const context=owner.abGeoContext?.();
  const channel=channels.has(context?.channel)?context.channel:'direct_unknown';
  const landing=pages.has(context?.landing)?context.landing:topLevel?'booking':'other';
  const mode=!topLevel?'popup':landing==='booking'?'direct':'internal';
  const key=Array.from(crypto.getRandomValues(new Uint8Array(16)),n=>n.toString(16).padStart(2,'0')).join('');
  const lag=lags.has(owner.abVisitLag)?owner.abVisitLag:'unknown';
  return {key,channel,landing,mode,lag,errors:0,mask:0,seq:0,last:'open'};
 }
 function publish(v,last){
  v.last=last;v.seq++;v.mask|=bits[last];v.at=v.synced=Date.now();save(v);
  const {key,seq,channel,landing,mode,mask,lag,errors}=v;
  try{fetch('/api/form-progress',{method:'POST',credentials:'omit',keepalive:true,referrerPolicy:'origin',
   headers:{'Content-Type':'application/json'},body:JSON.stringify({key,seq,channel,landing,mode,mask,last,lag,errors})}).catch(()=>{})}catch{}
 }
 // Keep the server's inactivity window moving without per-key requests.
 function refresh(v){
  if(Date.now()-v.synced>=60000)publish(v,v.last);
  else if(v.at!==Date.now()){v.at=Date.now();save(v)}
 }
 function record(last){
  try{
   if(!visible())return;
   let v=current();
   if(!v){
    if(!topLevel&&last==='open')return;
    v=start();if(topLevel)publish(v,'open');
   }
   if(last==='send'&&!(v.mask&bits.review))publish(v,'review');
   // Retain the last edited field, even when the user goes back. Consecutive
   // keystrokes and the trailing change event must not generate more posts.
   if(last!=='open'&&v.last!==last)publish(v,last);
   else refresh(v);
   return v;
  }catch{}
 }
 let intentional=false,reviewShown=false,submitted=false,postedKey='';
 // Error bits describe blocks encountered, never field contents or edits.
 // A failed attempt can be corrected, so do not replace the last edited field.
 function blocked(bit,key){
  try{
   if(!key&&!visible())return;
   let v=current();
   if(key&&v?.key!==key)return; // ignore stale responses after rotation
   if(!v)v=start();
   if((v.errors&bit)===bit)return;
   v.errors|=bit;
   publish(v,v.last);
  }catch{}
 }
 // Native invalid events do not bubble. Require submit intent so unrelated
 // script calls to checkValidity() do not register as a customer attempt.
 let checking=false;
 function intent(e){
  if(!e.isTrusted||!visible()||send.disabled)return;
  if(e.type==='click'?e.target!==send:e.key!=='Enter'||e.isComposing)return;
  checking=true;
  setTimeout(()=>{checking=false},0);
 }
 form.addEventListener('click',intent,true);
 form.addEventListener('keydown',intent,true);
 form.addEventListener('invalid',e=>{
  if(!checking||!e.isTrusted||!Object.hasOwn(fields,e.target.name))return;
  intentional=true;
  blocked(bits[fields[e.target.name]]);
 },true);

 function observe(){
  if(!visible()||(!topLevel&&!intentional))return;
  record('open');
  const on=shown(review);
  if(on&&!reviewShown&&intentional)record('review');
  reviewShown=on;
 }
 // Auto-opened popups never count until an actual form interaction.
 function interact(e){
  if(!e.isTrusted||!visible())return;
  if(e.type==='submit'){
   if(send.disabled)return;
   checking=false;intentional=true;submitted=true;
   setTimeout(()=>{submitted=false},0);
   record('open');return;
  }
  const name=e.target.name;
  if(!Object.hasOwn(fields,name)&&!['send','booking-country-open','booking-country-select','edit-phone'].includes(e.target.id))return;
  intentional=true;
  const edit=['input','change','paste'].includes(e.type)&&Object.hasOwn(fields,name);
  record(edit?fields[name]:'open');
 }
 for(const type of ['pointerdown','keydown','input','change','paste','submit'])form.addEventListener(type,interact,true);
 // The common submit handler disables #send and constructs new FormData(f)
 // synchronously only on a valid, confirmed phone number, just before POST.
 form.addEventListener('formdata',e=>{
  if(!submitted||!send.disabled||!shown(review))return;
  const v=record('send');if(!v)return;
  e.formData.set('formProgressKey',v.key);
  e.formData.set('formProgressMode',v.mode);
  e.formData.set('formProgressLag',v.lag);
  e.formData.set('formProgressErrors',String(v.errors));
  submitted=false;
  postedKey=v.key;
 });
 // Successful receipt handling resets and then hides the form. This only ends
 // local deduplication; the server alone determines a successful application.
 form.addEventListener('reset',()=>queueMicrotask(()=>{
  if(!form.hidden||!postedKey)return;
  if(current()?.key===postedKey)save(null);
  postedKey='';intentional=reviewShown=false;
 }));
 // All locales use the same two-step handler. A custom phone rejection
 // updates #status without revealing review or posting. A failed POST shows
 // the fallback and reenables #send, while a saved receipt hides the form.
 // Read only presentation state, never message text, values or response data.
 const status=document.getElementById('status'),fallback=document.getElementById('booking-fallback');
 if(status)new MutationObserver(()=>{
  if(submitted&&!send.disabled&&review.hidden)blocked(bits.phone);
 }).observe(status,{childList:true});
 if(fallback)new MutationObserver(()=>{
  if(!postedKey||send.disabled||form.hidden||fallback.hidden)return;
  blocked(32,postedKey);postedKey='';
 }).observe(send,{attributes:true,attributeFilter:['disabled']});
 const mutations=new MutationObserver(observe);
 for(const el of [form,review])mutations.observe(el,{attributes:true,attributeFilter:['hidden']});
 document.addEventListener('visibilitychange',observe);
 window.addEventListener('pageshow',observe);
 observe();
})();
