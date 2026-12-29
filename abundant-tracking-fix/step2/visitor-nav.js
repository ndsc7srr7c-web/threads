(() => {
 const menus=[...document.querySelectorAll('header details.menu, header details.language')];
 menus.forEach(menu=>menu.addEventListener('toggle',()=>{
   if(menu.open) menus.forEach(other=>{if(other!==menu)other.open=false});
 }));
 document.addEventListener('click',event=>{
   for(const menu of menus) {
     if(!menu.open)continue;
     const a=event.target.closest?.('a[href]');
     if(a&&menu.contains(a)){
       requestAnimationFrame(()=>{menu.open=false});
       if(a.hash && a.origin===location.origin && a.pathname===location.pathname){
         const item=document.getElementById(a.hash.slice(1));
         if(item){item.tabIndex=-1;item.focus({preventScroll:true});}
       }
     }else if(!menu.contains(event.target)){menu.open=false;}
   }
 });
 document.addEventListener('keydown',e=>{if(e.key==='Escape')for(const m of menus)if(m.open){m.open=false;m.querySelector('summary')?.focus();}});
})();

// Only predefined channel codes enter the tab, never the referrer or query string.
(() => {
 if(window.abInspection===true||window.navigator?.webdriver===true||window.navigator?.globalPrivacyControl===true||
    window.navigator?.doNotTrack==='1'||window.doNotTrack==='1')return;
 const key='abundant-entry-channel', handoff='abundant-booking-click';
 const route=path=>path.replace(/^\/(?:en|ja|vi|zh-Hans|zh-Hant|th)(?=\/)/,'').replace(/index\.html$/,'').replace(/\/$/,'');
 const page=route(location.pathname);
 const tags={instagram:'instagram',ig:'instagram',linktree:'linktree','linktr.ee':'linktree',
   naver:'naver_referral',naver_talk:'naver_talk',naver_blog:'naver_blog',naver_place:'naver_place',naver_clip:'naver_clip',
   naver_cafe:'naver_cafe',naver_search:'naver_search',google:'google_referral',
   tistory:'tistory',ameba:'ameba',facebook:'facebook',fb:'facebook',youtube:'youtube',
   tiktok:'tiktok',x:'x',twitter:'x',xiaohongshu:'xiaohongshu',xhs:'xiaohongshu',rednote:'xiaohongshu'};
 const placements=new Set(['youtube_profile','naver_talk_profile','naver_blog_post','naver_blog_profile','naver_place_home','naver_clip_profile',
   'instagram_profile','instagram_story','instagram_dm','linktree_ko','linktree_ja',
   'tistory_menu','tistory_post','ameba_profile','ameba_post']);
 const allowed=new Set([...Object.values(tags),...placements,'ai_referral','muse_referral','other_referral','direct_unknown',
   'paid_tagged','paid_meta','paid_google','paid_naver','linktree_home_ko','linktree_home_ja',
   'tistory_booking','tistory_home','tistory_case','ameba_booking','ameba_case','ameba_home']);
 const params=new URLSearchParams(location.search);
 let channel='direct_unknown';
 try {
   const prev=sessionStorage.getItem(key);
   if(allowed.has(prev))channel=prev;
 } catch {}
 const param=k=>(params.get(k)||'').trim().toLowerCase();
 const source=param('utm_source'), medium=param('utm_medium'), content=param('utm_content');
 const google=['gclid','gbraid','wbraid'].some(k=>params.has(k));
 const naver=params.has('n_media');
 let ref=null;
 try { if(document.referrer)ref=new URL(document.referrer); }catch{}
 const own=ref?.origin===location.origin;
 function referred(host){
   if (host === 'linktr.ee' || host.endsWith('.linktr.ee')) return 'linktree';
   if (host === 'instagram.com' || host.endsWith('.instagram.com')) return 'instagram';
   if (/^(?:[\w-]+\.)*facebook\.com$/.test(host)) return 'facebook';
   if (/^(?:[\w-]+\.)*youtube\.com$/.test(host)||host==='youtu.be') return 'youtube';
   if (/^(?:[\w-]+\.)*tiktok\.com$/.test(host)) return 'tiktok';
   if (host==='t.co'||/^(?:[\w-]+\.)*(?:x|twitter)\.com$/.test(host)) return 'x';
   if (/^(?:[\w-]+\.)*(?:xiaohongshu|rednote|xhslink)\.com$/.test(host)) return 'xiaohongshu';
   if (host==='talk.naver.com') return 'naver_talk';
   if (/^(?:[\w-]+\.)*blog\.naver\.com$/.test(host)) return 'naver_blog';
   if (/^(?:[\w-]+\.)*(?:map|place)\.naver\.com$/.test(host)) return 'naver_place';
   if (/^(?:[\w-]+\.)*clip\.naver\.com$/.test(host)) return 'naver_clip';
   if (/^(?:[\w-]+\.)*cafe\.naver\.com$/.test(host)) return 'naver_cafe';
   if (/^(?:m\.)?search\.naver\.com$/.test(host)) return 'naver_search';
   if (/^(?:www\.)?google\.(?:com|co\.kr|co\.jp)$/.test(host)) return 'google_referral';
   if (/^(?:[\w-]+\.)*naver\.com$/.test(host)) return 'naver_referral';
   if (/^(?:www\.)?(?:chatgpt\.com|perplexity\.ai|claude\.ai|gemini\.google\.com)$/.test(host)) return 'ai_referral';
   if (host === 'muse.ai' || host.endsWith('.muse.ai')) return 'muse_referral';
   if (host === 'abundant-kr.tistory.com') return 'tistory';
   if (host === 'ameblo.jp' || host === 'profile.ameba.jp') return 'ameba';
   return 'other_referral';
 }
 // Only classify a landing once. A move within the site must not replace a known entry.
 function landing(code){
   if(code==='linktree'){
     const path=location.pathname.replace(/index\.html$/,'');
     if(path==='/')return 'linktree_home_ko';
     if(path==='/ja/'||path==='/ja')return 'linktree_home_ja';
   }
   if(code==='tistory'||code==='ameba'){
     if(page==='')return code+'_home';
     if(page==='/booking')return code+'_booking';
     if(page.startsWith('/cases/'))return code+'_case';
   }
   return code;
 }
 if(google || naver || /^(cpc|ppc|cpm|paid|paid[-_ ]?social|paid[-_ ]?search|display)$/.test(medium)){
   channel=google?'paid_google':naver?'paid_naver':
     /^(meta|instagram|ig|facebook|fb)$/.test(source)?'paid_meta':
     source==='google'?'paid_google':/^naver(?:$|_)/.test(source)?'paid_naver':'paid_tagged';
 }else if(Object.hasOwn(tags,source)){
   let code=tags[source];
   if(source==='naver'&&/^(blog|place|clip|cafe|search)$/.test(medium))code='naver_'+medium;
   const placement=code+'_'+(source==='naver_talk'&&!content&&!medium?'profile':content);
   channel=placements.has(placement)?placement:landing(code);
 }else if(ref&&!own)channel=landing(referred(ref.hostname));
 try {sessionStorage.setItem(key,channel)} catch {}
 try {window.abundantCtaEntry=channel} catch {}
 const pages={'':'home','/cases/parting':'part','/cases/crown':'crown','/cases/hairline':'hairline',
  '/cases/temple':'temple','/director':'director','/guides/front-density':'front_guide',
  '/guides/safety':'safety_guide','/guides/aftercare':'aftercare_guide',
    '/guides/after-hair-transplant':'transplant_guide','/academy':'academy',
  '/academy/curriculum':'academy','/academy/international':'academy'};
 const bookingLink=a=>{
   if(!a||a.hasAttribute('download'))return false;
   const url=new URL(a.href,location.href);
   return url.origin===location.origin&&route(url.pathname)==='/booking'&&!url.hash;
 };
 const popup=window.parent!==window&&params.get('popup')==='1';
 const form=document.getElementById('f');
 // Pass a one-use key only across the navigation it belongs to. No decorated
 // links, cookie, permanent visitor ID, or click event on opening a page.
 if(form&&page==='/booking'){
   let active=null;
   if(!popup&&window.parent===window){
     try{
       const next=JSON.parse(sessionStorage.getItem(handoff)||'null');
       sessionStorage.removeItem(handoff);
       if(own && next && next.path===location.pathname && next.from===ref.pathname &&
          next.until>Date.now() && next.area===(params.get('area')||''))active=next;
     }catch{}
     try{
       if(!active&&history.state?.abBooking?.until>Date.now())active=history.state.abBooking;
       if(active)history.replaceState({...history.state,abBooking:{ticket:active.ticket,until:active.until}},'');
     }catch{}
     document.addEventListener('click',event=>{
       const a=event.target.closest?.('a[hreflang]');
       if(active && active.until>Date.now() && bookingLink(a)&&!event.defaultPrevented){
         const dest=new URL(a.href);
         try{sessionStorage.setItem(handoff,JSON.stringify({ticket:active.ticket,until:active.until,
           from:location.pathname,path:dest.pathname,area:dest.searchParams.get('area')||''}))}catch{}
       }
     });
   }
   form.addEventListener('formdata',event=>{
     event.formData.set('entry',channel);
     if(popup)event.formData.set('bookingPopup','1');
     else if(active&&active.until>Date.now()&&/^[a-f0-9]{32}$/.test(active.ticket))event.formData.set('clickTicket',active.ticket);
   });
   return;
 }
 if(!Object.hasOwn(pages,page))return;
 const originPage=pages[page];
 const randomKey=()=>Array.from(crypto.getRandomValues(new Uint8Array(16)),b=>b.toString(16).padStart(2,'0')).join('');
 // A separate, fixed-lived key deduplicates only photo CTA clicks on this origin.
 // Never include it in a link, the booking form, or the one-use handoff.
 const photoKey='abundant-photo-browser', lifetime=30*86400000;
 let memory;
 function photoBrowser(){
   const now=Date.now();
   const valid=item=>item&&typeof item.key==='string'&&/^[a-f0-9]{32}$/.test(item.key)&&
     Number.isSafeInteger(item.until)&&item.until>now&&item.until<=now+lifetime;
   const create=()=>({key:randomKey(),until:now+lifetime});
   for(const getStore of [()=>localStorage,()=>sessionStorage]){
     try{
       const store=getStore();
       let item;
       try{item=JSON.parse(store.getItem(photoKey))}catch{}
       if(valid(item))return item.key;
       item=create();
       store.setItem(photoKey,JSON.stringify(item));
       return item.key;
     }catch{} // A privacy setting may block access or writes.
   }
   if(!valid(memory))memory=create();
   return memory.key;
 }
 function photoOrigin(a,dest,button){
   if(window.top!==window)return;
   const values=dest.searchParams.getAll('area'), area=values[0];
   if(values.length!==1||!['part','crown','hairline','temple'].includes(area)||dest.searchParams.has('popup'))return;
   if(originPage==='home'){
     if(button==='body'&&a.matches('.area-consult'))return area;
   }else if(originPage===area&&(button==='floating'||(button==='body'&&a.closest('.case-near-cta'))))return area;
 }

 // Codes identify a specific published pair, not a visitor or a photo slot.
 // Part and temple cards crop two frames from a different original than the
 // detail page. Crown and hairline use the same pair in both placements.
 function visibleCase(a,area,button){
   if(button!=='body'||document.visibilityState!=='visible')return;
   const home=originPage==='home',slug=area==='part'?'parting':area;
   const container=home?a.closest('figure.compare'):a.closest('.case-near-cta')?.previousElementSibling;
   if(!container||container.id!==(home?slug:'matched-views'))return;
   const pair=container.querySelector(home?':scope > .gallery-link > .area-pair':':scope > .matched-pair');
   if(!pair||pair.children.length!==2)return;
   const crop=home&&({part:'part-01',temple:'side-01'})[area];
   for(const [i,phase] of ['before','after'].entries()){
     const frame=pair.children[i].querySelector(home?'.area-window':'.matched-photo');
     const image=frame?.querySelector('img');
     const expected=location.origin+'/photos/'+(crop||'compare-'+slug+'-'+phase)+'.webp';
     if(!image?.complete||!image.naturalWidth||image.src!==expected||image.currentSrc!==expected||
        image.classList.contains('owner-photo')||!image.getClientRects().length||
        (image.checkVisibility&&!image.checkVisibility({visibilityProperty:true,opacityProperty:true})))return;
     // Check the clipping window, not the oversized, cropped source image.
     const r=frame.getBoundingClientRect();
     if(!(r.width>0&&r.height>0&&r.bottom>0&&r.right>0&&r.top<window.innerHeight&&r.left<window.innerWidth))return;
   }
   return area+(!home&&(area==='part'||area==='temple')?'-02':'-01');
 }

 function placement(a){
   if(a.closest('.mobile-bar'))return 'floating';
   if(a.closest('details.menu'))return 'menu';
   if(a.closest('header'))return 'header';
   if(a.closest('.case-cost,.hairline-price,.temple-price'))return 'price';
   if(a.closest('.ask-area'))return 'unsure';
   if(a.closest('#director'))return 'director';
   if(a.closest('#contact'))return 'contact';
   if(a.closest('#consultation-guide,#visit-planning'))return 'guide';
   return 'body';
 }
 document.addEventListener('click',event=>{
   const a=event.target.closest?.('a[href]');
   if(!event.isTrusted||event.defaultPrevented||event.button!==0||event.altKey||event.ctrlKey||event.metaKey||event.shiftKey||
      !bookingLink(a)||a.hasAttribute('hreflang')||a.closest('details.language')||a.target==='_blank')return;
   try{
     const ticket=randomKey();
     const dest=new URL(a.href);
     try{sessionStorage.setItem(handoff,JSON.stringify({ticket,until:Date.now()+1800000,
       from:location.pathname,path:dest.pathname,area:dest.searchParams.get('area')||''}))}catch{}
     try{window.abundantCtaMetrics?.click?.(a,ticket,channel)}catch{}
     const payload={ticket,channel,originPage,button:placement(a)};
     try{
       const photoArea=photoOrigin(a,dest,payload.button);
       if(photoArea){
         Object.assign(payload,{photoArea,browserKey:photoBrowser()});
         const caseCode=visibleCase(a,photoArea,payload.button);
         if(caseCode)payload.caseCode=caseCode;
       }
     }catch{} // Optional measurement must not suppress the standard event.
     fetch('/api/consultation-click',{method:'POST',keepalive:true,credentials:'omit',referrerPolicy:'origin',
       headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)}).catch(()=>{});
   }catch{} // Metrics must never interfere with opening the form.
 });
})();
