// A short-lived document key measures the five Korean consultation buttons.
// No visitor identity, full URL, referrer, photo, or form value is collected.
(() => {
 if(window.abInspection||window.navigator?.webdriver||window.navigator?.globalPrivacyControl||window.navigator?.doNotTrack==="1"||window.doNotTrack==="1")return;
 const targets={
  '/':['home_faq',"#consultation-guide .guide-book a[href='/booking/']"],
  '/cases/parting/':['part_bottom','main .case-near-cta a.btn.primary'],
  '/cases/crown/':['crown_bottom','main .case-near-cta a.btn.primary'],
  '/cases/hairline/':['hairline_bottom','main .case-consult + .actions a.btn.primary'],
  '/cases/temple/':['temple_bottom','main .case-near-cta a.btn.primary']
 };
 if(location.hostname!=='abundantsmp.com'||!Object.hasOwn(targets,location.pathname))return;
 try {if(window.parent!==window||window.abundantCtaMetrics)return;}catch{return;}
 const [button,selector]=targets[location.pathname], target=document.querySelector(selector);
 if(!target)return;
 const channels=new Set([
  'instagram','linktree','naver_referral','naver_talk','naver_blog','naver_place','naver_clip','naver_cafe','naver_search',
  'google_referral','tistory','ameba','facebook','youtube','youtube_profile','naver_talk_profile','naver_blog_post',
  'naver_blog_profile','naver_place_home','naver_clip_profile','instagram_profile','instagram_story','instagram_dm',
  'linktree_ko','linktree_ja','tistory_menu','tistory_post','ameba_profile','ameba_post','ai_referral','muse_referral',
  'other_referral','direct_unknown','paid_tagged','paid_meta','paid_google','paid_naver','linktree_home_ko',
  'linktree_home_ja','tistory_booking','tistory_home','tistory_case','ameba_booking','ameba_case','ameba_home',
  'tiktok','x','xiaohongshu'
 ]);
 const safeChannel=value=>channels.has(value)?value:'direct_unknown';
 let initialChannel='direct_unknown', key;
 try {
  const resolved=window.abundantCtaEntry;
  initialChannel=safeChannel(channels.has(resolved)?resolved:sessionStorage.getItem('abundant-entry-channel'));
 }catch{}
 try {key=Array.from(crypto.getRandomValues(new Uint8Array(16)),b=>b.toString(16).padStart(2,'0')).join('');}catch{return;}
 let impressed=false, observer=null;
 const visible=()=>document.visibilityState==='visible'&&!document.prerendering;
 function send(kind,channel,ticket){
  const body={kind,key,button,channel:safeChannel(channel)};
  if(kind==='click')body.ticket=ticket;
  try{
   fetch('/api/cta-measure',{method:'POST',keepalive:true,credentials:'omit',referrerPolicy:'origin',
    headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}).catch(()=>{});
  }catch{} // A measurement failure must never delay or block a consultation.
 }
 function stopObserving(){try{observer?.disconnect();}catch{}}
 function impression(){
  if(impressed||!visible())return;
  impressed=true;
  stopObserving();
  send('impression',initialChannel);
 }
 function geometry(){
  if(impressed||!visible())return;
  try{
   const rect=target.getBoundingClientRect();
   const width=window.innerWidth||document.documentElement.clientWidth;
   const height=window.innerHeight||document.documentElement.clientHeight;
   if(!(rect.width>0&&rect.height>0&&width>0&&height>0))return;
   const style=window.getComputedStyle(target);
   if(style.display==='none'||style.visibility==='hidden'||style.visibility==='collapse'||style.opacity==='0')return;
   const x=Math.max(0,Math.min(rect.right,width)-Math.max(rect.left,0));
   const y=Math.max(0,Math.min(rect.bottom,height)-Math.max(rect.top,0));
   if(x*y/(rect.width*rect.height)>=0.5)impression();
  }catch{}
 }
 window.abundantCtaMetrics={click(anchor,ticket,channel){
  if(anchor!==target||!visible()||typeof ticket!=='string'||!/^[a-f0-9]{32}$/.test(ticket))return;
  // The server ensures an impression when a genuine click wins the observer race.
  impressed=true;
  stopObserving();
  send('click',channel,ticket);
 }};
 document.addEventListener('visibilitychange',geometry);
 document.addEventListener('prerenderingchange',geometry);
 try{
  if(typeof IntersectionObserver==='function'){
   observer=new IntersectionObserver(entries=>{
    for(const entry of entries)if(entry.target===target&&entry.isIntersecting&&entry.intersectionRatio>=0.5)impression();
   },{threshold:[0.5]});
   observer.observe(target);
  }
 }catch{observer=null;}
 if(!observer){
  window.addEventListener('scroll',geometry,{passive:true});
  window.addEventListener('resize',geometry,{passive:true});
  geometry();
 }
})();
