// Anonymous same-tab attribution. No cookies, contact information or durable ID.
(()=>{
 'use strict';
 if(window.abInspection||window.navigator?.webdriver||window.navigator?.globalPrivacyControl||window.navigator?.doNotTrack==='1'||window.doNotTrack==='1')return;
 const store='ab-price-cohort-v1',life=1800000,topLevel=window.top===window;
 const locale=location.pathname.match(/^\/(en|ja|zh-Hans|zh-Hant|vi|th)(?=\/|$)/)?.[1]||'ko';
 // Only the Korean home has the cost table. In the other languages #cost-compare
 // is a paragraph about session counts, so it must not be counted as the table.
 const priceHome=!!document.querySelector('#cost-compare table');
 const isBooking=/^\/(?:en\/|ja\/|zh-Hans\/|zh-Hant\/|vi\/|th\/)?booking(?:\/index\.html|\/)?$/.test(location.pathname);
 const valid=v=>v&&/^[a-f0-9]{32}$/.test(v.key)&&Number.isSafeInteger(v.at)&&Date.now()>=v.at&&Date.now()-v.at<life;
 function read(){try{const v=JSON.parse(sessionStorage.getItem(store));return valid(v)?v:null}catch{return null}}
 function save(v){try{sessionStorage.setItem(store,JSON.stringify(v))}catch{}}
 function send(kind,v){
  try{fetch('/api/price-measure',{method:'POST',keepalive:true,credentials:'omit',referrerPolicy:'origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({kind,key:v.key,locale:v.locale,channel:v.channel})}).catch(()=>{})}catch{}
 }
 let state=read();
 function current(){return read()|| (valid(state)?state:null)}
 function ensure(){
  if(!topLevel||!priceHome||document.visibilityState!=='visible')return null;
  if(!valid(state)){
   try{state={key:Array.from(crypto.getRandomValues(new Uint8Array(16)),x=>x.toString(16).padStart(2,'0')).join(''),at:Date.now(),locale,channel:window.abGeoContext?.()?.channel||'direct_unknown',seen:false,clicked:false};save(state)}catch{return null}
  }
  send('home',state);return state;
 }
 // A booking popup uses the same origin/session. FormData is read by the
 // existing booking script, and the server counts only accepted submissions.
 if(isBooking)document.getElementById('f')?.addEventListener('formdata',e=>{
  try{const v=topLevel?current():(window.parent.abPriceContext?.()||current());if(valid(v))e.formData.set('priceMeasurementKey',v.key)}catch{}
 });
 if(!topLevel)return;
 window.abPriceContext=current;
 if(priceHome){
  const card=document.querySelector('#cost-compare table'),rows=[...card.querySelectorAll('tbody tr')];
  let timer=null;
  function aRowVisible(){
   if(document.visibilityState!=='visible')return false;
   return rows.some(row=>{
    const r=row.getBoundingClientRect(),height=Math.min(r.bottom,window.innerHeight)-Math.max(r.top,0),width=Math.min(r.right,window.innerWidth)-Math.max(r.left,0);
    if(height<r.height*.5||width<r.width*.5)return false;
    const e=document.elementFromPoint(Math.max(0,r.left)+width/2,Math.max(0,r.top)+height/2);
    return e&&row.contains(e);
   });
  }
  function observe(){
   if(timer!==null){clearTimeout(timer);timer=null}
   if(!aRowVisible()||current()?.seen)return;
   timer=setTimeout(()=>{timer=null;if(!aRowVisible())return;const v=ensure();if(!v||v.seen)return;v.seen=true;state=v;save(v);send('view',v)},1000);
  }
  function start(){if(document.visibilityState==='visible'){ensure();observe()}}
  document.addEventListener('visibilitychange',start);
  window.addEventListener('pageshow',start);
  if('IntersectionObserver' in window){const observer=new IntersectionObserver(observe,{threshold:[0,.5,1]});rows.forEach(row=>observer.observe(row))}
  // A closed booking dialog or user scrolling restarts visible-row checking.
  window.addEventListener('scroll',observe,{passive:true});
  document.addEventListener('close',observe,true);
  start();
 }
 document.addEventListener('click',e=>{
  if(!e.isTrusted||e.button!==0||document.visibilityState!=='visible')return;
  const a=e.target.closest?.('a[href]');if(!a)return;
  try{const u=new URL(a.href,location.href);if(u.origin!==location.origin||!/^\/(?:en\/|ja\/|zh-Hans\/|zh-Hant\/|vi\/|th\/)?booking(?:\/|\/index\.html)?$/.test(u.pathname))return;
   const v=current();if(!v?.seen||v.clicked)return;v.clicked=true;state=v;save(v);send('click',v);
  }catch{}
 },true);
})();
