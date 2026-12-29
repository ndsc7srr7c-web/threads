// Same-origin aggregate measurement. No cookies, visitor IDs, full paths, queries,
// contact details or referrer strings go to the reporting endpoint.
(() => {
  'use strict';
  if(window.abInspection===true||window.navigator?.webdriver===true||window.navigator?.globalPrivacyControl===true||
     window.navigator?.doNotTrack==='1'||window.doNotTrack==='1')return;
  const pathKey = path => path.replace(/^\/(?:en|ja|vi|zh-Hans|zh-Hant|th)(?=\/|$)/,'')
    .replace(/\/index\.html$/,'').replace(/\/$/,'');
  const pages = {'':'home','/cases/parting':'part','/cases/crown':'crown','/cases/hairline':'hairline',
    '/cases/temple':'temple','/director':'director','/guides/front-density':'front_guide',
    '/guides/safety':'safety_guide','/guides/aftercare':'aftercare_guide',
    '/guides/after-hair-transplant':'transplant_guide','/academy':'academy',
    '/academy/curriculum':'academy','/academy/international':'academy','/booking':'booking'};
  const route = pathKey(location.pathname);
  if (/^\/(?:owner|internal|api)(?:\/|$)/.test(route)) return;
  const page = pages[route] || 'other';
  const store = 'ab-geo-v1', life = 1800000;
  const dates = n => Math.floor((n + 32400000)/86400000);
  // Day only, never a unique visitor ID. Expire on the first visible visit
  // outside the inclusive KST day 0..30 window; intervening visits do not extend it.
  function visitLag(today) {
    const key='ab-first-visit-day-v1';
    try {
      const raw=localStorage.getItem(key);
      const age=/^\d{1,6}$/.test(raw)?today-Number(raw):NaN;
      if(!(age>=0&&age<=30)){
        localStorage.setItem(key,String(today));
        if(localStorage.getItem(key)!==String(today))return 'unknown';
        return 'same';
      }
      return age===0?'same':age===1?'1':age<=7?'2-7':'8-30';
    }catch{return 'unknown'}
  }
  let observedDay;
  const tags = {chatgpt:'chatgpt',openai:'chatgpt',gemini:'gemini',claude:'claude',perplexity:'perplexity',
    copilot:'copilot',instagram:'instagram',ig:'instagram',linktree:'linktree',naver:'naver_referral',naver_talk:'naver_talk',
    naver_blog:'naver_blog',naver_place:'naver_place',naver_clip:'naver_referral',google:'google_referral',tistory:'tistory',ameba:'ameba',
    threads:'threads',kakao:'kakao',kakaotalk:'kakao',kakao_talk:'kakao',kakao_channel:'kakao',
    google_search:'google_referral',naver_search:'naver_referral',naver_cafe:'naver_referral',
    facebook:'facebook',fb:'facebook',youtube:'youtube',tiktok:'tiktok',x:'x',twitter:'x',
    xiaohongshu:'xiaohongshu',xhs:'xiaohongshu',rednote:'xiaohongshu',muse:'muse_referral',ai:'ai_referral',grok:'ai_referral',deepseek:'ai_referral'};
  const allowed = new Set([...Object.values(tags),'direct_unknown','other_referral','paid_google','paid_meta','paid_naver','paid_tagged']);
  const knownPages = new Set([...Object.values(pages),'other']);
  function domain(h) {
    const at = host => h===host || h.endsWith('.'+host);
    if (at('chatgpt.com') || at('chat.openai.com')) return 'chatgpt';
    if (at('gemini.google.com') || at('bard.google.com')) return 'gemini';
    if (at('claude.ai')) return 'claude';
    if (at('perplexity.ai')) return 'perplexity';
    if (at('copilot.microsoft.com')) return 'copilot';
    if (at('grok.com') || at('chat.deepseek.com') || at('chat.mistral.ai')) return 'ai_referral';
    if (at('muse.ai')) return 'muse_referral';
    if (at('linktr.ee')) return 'linktree';
    if (at('threads.com') || at('threads.net')) return 'threads';
    if (at('kakao.com') || at('kakaotalk.com') || at('kakao.link')) return 'kakao';
    if (at('instagram.com')) return 'instagram';
    if (at('facebook.com') || at('fb.com')) return 'facebook';
    if (at('youtube.com') || at('youtu.be')) return 'youtube';
    if (at('tiktok.com')) return 'tiktok';
    if (at('t.co') || at('x.com') || at('twitter.com')) return 'x';
    if (at('xiaohongshu.com') || at('rednote.com') || at('xhslink.com')) return 'xiaohongshu';
    if (at('blog.naver.com')) return 'naver_blog';
    if (at('map.naver.com') || at('place.naver.com')) return 'naver_place';
    if (at('talk.naver.com')) return 'naver_talk';
    if (at('naver.com')) return 'naver_referral';
    if (/^(?:www\.)?google\.(?:com|co\.kr|co\.jp|com\.tw|com\.hk|com\.vn|co\.th|co\.uk|de|fr|ca|com\.au)$/.test(h)) return 'google_referral';
    if (at('tistory.com')) return 'tistory';
    if (at('ameblo.jp') || at('profile.ameba.jp')) return 'ameba';
    return '';
  }
  function incoming() {
    const p = new URLSearchParams(location.search);
    // Accept case and separator variants only for known tags. Ambiguous
    // duplicate sources or arbitrary strings must never resolve by substring.
    const tag = name => {
      const values = [...p].filter(([k]) => k.toLowerCase()===name);
      return values.length===1 ? values[0][1].trim().toLowerCase() : '';
    };
    const src = tag('utm_source'), medium = tag('utm_medium');
    const code = src.replace(/[- ]/g,'_');
    const tagged = src==='naver' && ['blog','place','talk'].includes(medium) ? 'naver_'+medium :
      Object.hasOwn(tags,code) ? tags[code] : /^[a-z0-9-]+(?:[.][a-z0-9-]+)+$/.test(src) ? domain(src) : '';
    if (['gclid','gbraid','wbraid'].some(k => p.has(k))) return 'paid_google';
    if (p.has('n_media')) return 'paid_naver';
    if (/^(?:cpc|ppc|paid|cpm|display|paid[_ -]?(?:social|search))$/i.test(medium)) {
      if (src==='meta' || ['instagram','facebook','threads'].includes(tagged)) return 'paid_meta';
      if (tagged==='google_referral') return 'paid_google';
      if (tagged.startsWith('naver_')) return 'paid_naver';
      return 'paid_tagged';
    }
    if (tagged) return tagged;
    if (document.referrer) {
      try {
        const ref = new URL(document.referrer);
        if (ref.origin !== location.origin && !/^(?:www\.)?abundant-?smp\.com$/.test(ref.hostname))
          return domain(ref.hostname) || 'other_referral';
      } catch {}
    }
    return src ? 'other_referral' : '';
  }
  // Attribute just the incoming visit. Never forward a referrer URL or a query string.
  function tistoryEntry() {
    const p = new URLSearchParams(location.search);
    const single = k => p.getAll(k).length === 1 ? p.get(k) : '';
    const tagged = single('utm_source') === 'tistory' && single('utm_medium') === 'referral';
    const slot = single('utm_content');
    const placement = tagged && (slot === 'post' || slot === 'menu') ? slot : 'other';
    const param = single('tistory_post');
    if (p.has('tistory_post') && (!tagged || !/^[1-9]\d{0,5}$/.test(param))) return {};
    let refId = '';
    if (document.referrer) {
      try {
        const ref = new URL(document.referrer);
        if (ref.origin === 'https://abundant-kr.tistory.com') {
          refId = ref.pathname.match(/^\/(?:m\/)?([1-9]\d{0,5})\/?$/)?.[1] || '';
        }
      } catch {}
    }
    if (param && refId && param !== refId) return {};
    const postId = Number(param || refId);
    return postId ? {postId,placement} : {};
  }
  function saved() {
    try {
      const v = JSON.parse(sessionStorage.getItem(store));
      if (v && allowed.has(v.channel) && knownPages.has(v.landing) && Number.isSafeInteger(v.at))
        return {channel:v.channel,landing:v.landing,at:v.at};
    } catch {}
    return null;
  }
  const valid = (v, now) => v && now>=v.at && now-v.at<life && dates(now)===dates(v.at);
  const topLevel = window.top===window;
  let state = saved();
  // A popup booking shares the tab's acquisition data. Never count an iframe
  // as another landing. The two booking fields are independent of the legacy
  // click attribution and are only appended to an existing form submission.
  if (page==='booking') document.getElementById('f')?.addEventListener('formdata', e => {
    try {
      const record = topLevel ? ensureVisit() : (window.parent.abGeoContext?.() || saved());
      if (!valid(record,Date.now())) return;
      e.formData.set('geoChannel',record.channel);
      e.formData.set('geoLanding',record.landing);
    } catch {}
  });
  if (!topLevel) return;
  const source = incoming();
  let nav = '';
  try { nav = performance.getEntriesByType('navigation')[0]?.type || ''; } catch {}
  // New inbound traffic starts a separate anonymous form attempt even when
  // the origin code matches a prior visit in this tab. Reloads keep continuity.
  window.abFreshAcquisition=!!source && nav!=='reload' && nav!=='back_forward';
  if(window.abFreshAcquisition){
    try{sessionStorage.removeItem('ab-form-progress-v1')}catch{}
  }
  let started = false, since = null, remainder = 0, lastTouch = 0;
  function send(kind,seconds=0) {
    try {
      const key=Array.from(crypto.getRandomValues(new Uint8Array(16)),x=>x.toString(16).padStart(2,'0')).join('');
      const entry=kind==='visit' && state.channel==='tistory' ? tistoryEntry() : {};
      fetch('/api/geo',{method:'POST',keepalive:true,credentials:'omit',referrerPolicy:'origin',
        headers:{'Content-Type':'application/json'},
        body:JSON.stringify({kind,channel:state.channel,page,landing:state.landing,key,seconds,...entry})}).catch(()=>{});
    } catch {}
  }
  function ensureVisit() {
    if (document.visibilityState!=='visible') return state;
    const now=Date.now();
    if(observedDay!==dates(now)){
      observedDay=dates(now);
      window.abVisitLag=visitLag(observedDay);
    }
    const newSource=!started && window.abFreshAcquisition;
    const fresh=!valid(state,now) || newSource;
    if (fresh) {
      if (started) flush();
      state={channel:!started && nav!=='back_forward' ? source || 'direct_unknown' : 'direct_unknown',landing:page,at:now};
      since=now; remainder=0;
      send('visit');
    }
    state.at=now;
    try { sessionStorage.setItem(store,JSON.stringify(state)); } catch {}
    if (!started || fresh) send('view');
    started=true; lastTouch=now;
    if (since===null) since=now;
    return state;
  }
  window.abGeoContext=ensureVisit;
  function flush() {
    if (since===null || !started) return;
    const now=Date.now(), sinceStart=since;
    const duration = Math.max(0, Math.min(now,state.at+life)-since)+remainder;
    const seconds=Math.min(1800,Math.floor(duration/1000));
    since=null;
    remainder=duration%1000;
    // The server stamps KST on arrival. Never move yesterday's dwell into today.
    if (seconds && dates(now)===dates(sinceStart)) send('stay',seconds);
  }
  function visibility() {
    if (document.visibilityState==='visible') ensureVisit();
    else flush();
  }
  document.addEventListener('visibilitychange',visibility);
  window.addEventListener('pagehide',flush);
  window.addEventListener('pageshow',e=>{
    if (e.persisted) state=saved() || state;
    visibility();
  });
  for (const type of ['pointerdown','keydown','scroll','input']) {
    document.addEventListener(type,e=>{
      if (!e.isTrusted || document.visibilityState!=='visible') return;
      if (Date.now()-lastTouch>=15000 || !valid(state,Date.now())) ensureVisit();
    },{passive:true});
  }
  document.addEventListener('click',e=>{
    if (!e.isTrusted || e.button!==0 || document.visibilityState!=='visible') return;
    const a=e.target.closest?.('a[href]');
    if (!a || a.hasAttribute('download')) return;
    // WeChat has no chat URL: its buttons show the ID on this site, either in a
    // dialog (#ab-wechat, which prevents the default) or on the zh-Hans booking page.
    const wechat=a.hash==='#ab-wechat' || (a.hash==='#international-contact' && a.pathname.startsWith('/zh-Hans/'));
    if (e.defaultPrevented && !wechat) return;
    try {
      const u=new URL(a.href,location.href);
      let kind;
      if (wechat) kind='wechat';
      else if (u.protocol==='tel:') kind='phone';
      else if (u.hostname==='pf.kakao.com' && /\/chat\/?$/.test(u.pathname)) kind='kakao';
      else if (u.hostname==='line.me') kind='line';
      else if (u.hostname==='wa.me') kind='whatsapp';
      else if (page!=='booking' && u.origin===location.origin && pathKey(u.pathname)==='/booking' &&
               !a.hasAttribute('hreflang') && !a.closest('details.language')) kind='form';
      if (kind) {ensureVisit();send(kind);}
    } catch {}
  });
  visibility();
})();
