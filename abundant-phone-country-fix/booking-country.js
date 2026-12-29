/* ABUNDANT booking phone picker. Country plans: locally hosted libphonenumber-js 1.13.18. */
(function(root) {
'use strict';
const text={
 th:['รหัสประเทศหรือภูมิภาค','เลือกประเทศหรือภูมิภาค','ค้นหาชื่อหรือรหัสประเทศ','ปิด','ไม่พบข้อมูล','ใส่เบอร์มือถือได้เลย ไม่ต้องใส่รหัสประเทศซ้ำ','ใส่เบอร์โทรศัพท์พร้อมรหัสประเทศ','เบอร์โทรศัพท์ระหว่างประเทศ','ไม่พบประเทศหรือภูมิภาคที่ค้นหา','กรุณาตรวจสอบประเทศหรือภูมิภาคที่เลือกและเบอร์มือถือ'],
 ko:['국가·지역 번호','국가·지역 선택','나라 이름 또는 국가번호 검색','닫기','일치하는 국가·지역이 없습니다.','국가번호 없이 평소 쓰는 번호','국가번호를 포함한 전체 번호','국제번호 직접 입력','검색 결과가 없습니다.','선택한 국가·지역과 휴대폰 번호를 확인해 주세요.'],
 en:['Country / region code','Select a country or region','Search by country name or calling code','Close','No matches','Enter your usual number without the country code','Enter your full number with the country code','Full international number','No countries or regions found.','Check the selected country or region and your mobile number.'],
 ja:['国・地域番号','国・地域を選択','国・地域名または国番号で検索','閉じる','該当なし','国番号を除いた普段の電話番号','国番号を含む電話番号','国際番号を直接入力','該当する国・地域がありません。','選択した国・地域と携帯電話番号をご確認ください。'],
 vi:['Mã quốc gia / vùng lãnh thổ','Chọn quốc gia hoặc vùng lãnh thổ','Tìm theo tên hoặc mã quốc gia','Đóng','Không tìm thấy','Nhập số thường dùng, không cần mã quốc gia','Nhập đầy đủ số điện thoại kèm mã quốc gia','Nhập số quốc tế đầy đủ','Không tìm thấy quốc gia hoặc vùng lãnh thổ.','Vui lòng kiểm tra quốc gia hoặc vùng lãnh thổ và số điện thoại.'],
 'zh-Hans':['国家或地区代码','选择国家或地区','搜索国家或地区名称、区号','关闭','无结果','输入平时使用的号码，无需填写国家代码','输入包含国家代码的完整号码','手动输入国际号码','未找到匹配的国家或地区。','请检查所选国家或地区及手机号码。'],
 'zh-Hant':['國家或地區代碼','選擇國家或地區','搜尋國家、地區名稱或國碼','關閉','無結果','輸入平常使用的號碼，不用填國碼','輸入含國碼的完整號碼','手動輸入國際號碼','找不到符合的國家或地區。','請確認所選國家或地區及手機號碼。']
};
const extra=['AQ','BV','GS','HM','PN','TF','UM']; // ISO regions with no separate numbering-plan metadata; do not guess a prefix.
const flag=iso=>String.fromCodePoint(...[...iso].map(c=>127397+c.charCodeAt(0)));
const decimals=/\p{Nd}/u;
function digits(s){return s.replace(/\p{Nd}/gu,c=>{const code=c.codePointAt(0);if(code>=48&&code<=57)return c;let base=code;while(base>0&&decimals.test(String.fromCodePoint(base-1)))base--;return String((code-base)%10)})}
const aliases={KR:'한국 남한 Korea Republic of Korea',GB:'UK Britain United Kingdom 영국',US:'USA America 미국',CN:'PRC 중국 中国',TW:'Taiwan 대만 臺灣 台灣 台湾',VN:'Vietnam Viet Nam Việt Nam',AE:'UAE',HK:'Hong Kong 홍콩 香港'};
const folding=s=>digits(s).normalize('NFKD').replace(/\p{M}/gu,'').toLocaleLowerCase().trim();
function normalize(raw,iso,lib) {
 const input=digits(String(raw).normalize('NFKC')).replace(/[\u200E\u200F\u061C]/g,'').trim().replace(/[\u2010-\u2015\u2212\u30fc]/g,'-').replace(/[\s().-]/g,'');
 if(!/^\+?[0-9]+$/.test(input))return '';
 const manual=extra.includes(iso);
 if(manual&&!input.startsWith('+'))return '';
 try {
  const n=lib.parsePhoneNumberWithError(input, {defaultCountry:manual?undefined:iso,extract:false});
  if(!manual&&n.countryCallingCode!==lib.getCountryCallingCode(iso))return '';
  if(!n.isPossible() || !/^\+[1-9]\d{4,14}$/.test(n.number))return '';
  // Look at what was typed: 088 opens a Korean carrier code but also Indonesian mobile numbers.
  if(n.countryCallingCode==='82'&&!(/^\+8210\d{8}$/.test(n.number)&&/^\+?(?:0?82)?0?10\d{8}$/.test(input)))return '';
  return n.number;
 }catch{return ''}
}
// Where a form starts: the first country is the page language's own, the rest also head its list.
const home={ko:['KR'],ja:['JP'],th:['TH'],vi:['VN'],'zh-Hans':['CN'],'zh-Hant':['TW','HK','MO']};
// The browser's own region (zh-HK, en-GB) is closer when the page language is used in several countries.
function likelyRegion(lang,languages,lib) {
 const near=home[lang];
 for(const tag of languages){
  const iso=/^[a-z]{2,3}(?:-[a-z]{4})?-([a-z]{2})$/i.exec(tag)?.[1].toUpperCase();
  if(iso&&(near?near.includes(iso):lib.isSupportedCountry(iso)))return iso;
 }
 return near?near[0]:'KR';
}
// A language alone proves little: phones all over the world are sold set to English (US), and a 0912 number from
// Taiwan passes for a Vietnamese one. So the clock has to agree. On a page in one country's language it must be that
// country's or Korea's, on the English page that of the browser's region. Otherwise the form starts at Korea, as it
// always did: it takes 010 numbers and asks everybody else for the country.
const local={ja:/Tokyo|Seoul/,th:/Bangkok|Seoul/,vi:/Saigon|Ho_Chi_Minh|Seoul/,'zh-Hans':/Shanghai|Urumqi|Seoul/,'zh-Hant':/Taipei|Hong_Kong|Maca[uo]|Seoul/};
function startRegion(lang,languages,lib,zone) {
 const iso=likelyRegion(lang,languages,lib),code=lib.getCountryCallingCode(iso);
 if(local[lang])return local[lang].test(zone)?iso:'KR';
 const zones=c=>{const l=new Intl.Locale('und-'+c);return l.getTimeZones?.()||l.timeZones||[]};
 return lib.getCountries().some(c=>lib.getCountryCallingCode(c)===code&&zones(c).includes(zone))?iso:'KR'; // +1 and +7 are shared
}
function entries(lib,lang,top=['KR']) {
 const rank=r=>top.includes(r.iso)?top.indexOf(r.iso):top.length;
 const names=new Intl.DisplayNames([lang,'en'],{type:'region'}),en=new Intl.DisplayNames(['en'],{type:'region'});
 const coll=new Intl.Collator(lang,{sensitivity:'base'});
 return [...lib.getCountries(),...extra].map(iso=>{
  const name=names.of(iso)||en.of(iso)||iso,cc=extra.includes(iso)?'':'+'+lib.getCountryCallingCode(iso);
  return {iso,name,flag:flag(iso),cc,key:folding([name,en.of(iso),iso,cc,aliases[iso]||''].join(' '))};
 }).sort((a,b)=>rank(a)-rank(b)||coll.compare(a.name,b.name));
}
const examples={TH:'081-234-5678',KR:'010-1234-5678',JP:'090-1234-5678',US:'(202) 555-0123',CA:'(416) 555-0123',GB:'07700 900123',CN:'138 0013 8000',TW:'0912 345 678',VN:'091 234 5678'};
// The dial code lives in the editable tel value, including before the first keystroke.
const phoneText=s=>digits(String(s).normalize('NFKC')).replace(/[\u200e\u200f\u061c]/g,'').trimStart();
function switchPrefix(value,oldCode,code){
 const raw=phoneText(value), prefix=code?code+' ':'+';
 if(oldCode===code && oldCode!==undefined && raw.startsWith(prefix))return raw;
 let rest=raw;
 if(oldCode && raw.startsWith(oldCode))rest=raw.slice(oldCode.length).trimStart();
 else if(code && raw.startsWith(code))rest=raw.slice(code.length).trimStart();
 else if(raw.startsWith('+'))return code?prefix:raw;
 if(!code && oldCode && rest)return raw;
 return prefix+rest;
}
function readPrefixed(value,region,lib){
 const raw=phoneText(value), cc=region.cc;
 if(cc && raw.startsWith(cc)){
  const rest=raw.slice(cc.length).trim();
  if(!rest || rest.includes('+'))return '';
  return normalize(rest,region.iso,lib)||normalize(raw,region.iso,lib);
 }
 return normalize(raw,region.iso,lib);
}
// Until the visitor picks a country it is only our guess, so it takes only numbers that fit that country, mobile
// ones where we can tell. Otherwise a number from elsewhere would be saved under the wrong code unnoticed.
const mobile={KR:/^\+8210\d{8}$/,JP:/^\+81[5-9]0\d{8}$/,CN:/^\+861[3-9]\d{9}$/,TW:/^\+8869\d{8}$/,HK:/^\+852[4-9]\d{7}$/,MO:/^\+8536\d{7}$/,VN:/^\+84[35789]\d{8}$/,TH:/^\+66[689]\d{8}$/,ID:/^\+628\d{8,11}$/,DE:/^\+491[5-7]\d{8,9}$/,FI:/^\+358(?:4\d|50)\d{4,8}$/,XK:/^\+3834[3-9]\d{6}$/};
function fits(n,iso,lib){
 if(mobile[iso])return mobile[iso].test(n);
 const p=lib.parsePhoneNumberWithError(n),type=p.getType(); // The small metadata knows types for some countries only.
 return p.isValid()&&(!type||type.includes('MOBILE'));
}
function readGuess(typed,iso,lib){
 for(const s of [typed,'+'+typed.trim()]){ // the + of a full number may be missing
  const n=normalize(s,iso,lib);
  if(n&&fits(n,iso,lib))return n;
 }
 return '';
}
// Finds the country a number belongs to. start is the guessed country, or '' once the visitor has picked one.
function recognise(value,region,start,lib){
 const raw=phoneText(value),at=raw.lastIndexOf('+'),full=raw.slice(Math.max(at,0)),own=full.startsWith(region.cc||'+');
 const typed=own?full.slice(region.cc.length):full;
 // Residents of Korea use every language's form, and some pick their nationality. 010 and eight digits is a mobile
 // number only in Korea and Egypt; read as any other country's it would be saved as a number nobody can call. The
 // same goes for 82 10 and eight digits without the +.
 const plain=typed.replace(/\D/g,''),korean=/^(?:82)?0?10\d{8}$/.test(plain)&&(plain[0]==='8'||region.iso!=='EG')&&normalize(typed,'KR',lib);
 if(korean)return {iso:'KR',number:korean};
 if(start)for(const iso of [start,'KR']){const n=readGuess(typed,iso,lib);if(n)return {iso,number:n}}
 else{
  // Take what the picked country allows, but not its calling code twice: 62812… typed after +62 is +62 812….
  const n=readPrefixed(full,region,lib),once=n&&!fits(n,region.iso,lib)&&normalize('+'+plain,region.iso,lib);
  if(n)return {iso:region.iso,number:once&&fits(once,region.iso,lib)?once:n};
 }
 if(at<0||own)return null;
 try{ // A complete number names its own country.
  const p=lib.parsePhoneNumberWithError(full),iso=p.country||p.getPossibleCountries()[0],n=normalize(full,iso,lib);
  return n?{iso,number:n,named:true}:null;
 }catch{return null}
}
function mount(host,tel,reset) {
 const lib=root.libphonenumber;
 if(!lib||!host||!root.Intl?.DisplayNames)return null;
 const lang=document.documentElement.lang||'ko',t=text[lang]||text.en,languages=[].concat(navigator.languages||navigator.language||[]);
 let initial='KR'; // a browser that cannot answer must not stop the whole form
 try{initial=startRegion(lang,languages,lib,new Intl.DateTimeFormat().resolvedOptions().timeZone)}catch{}
 const regions=entries(lib,lang,[initial,...(home[lang]||[]),likelyRegion(lang,languages,lib),'KR']);
 const el=(tag,attrs={},s='')=>{const e=document.createElement(tag);for(const [k,v] of Object.entries(attrs))e.setAttribute(k,v);if(s)e.textContent=s;return e};
 const label=el('label',{for:'booking-country-select'},t[0]);
 const select=el('select',{id:'booking-country-select'}), btn=el('button',{type:'button',class:'country-current','aria-haspopup':'dialog','aria-controls':'booking-country-dialog'});
 for(const r of regions)select.append(new Option(r.flag+' '+r.name+'  '+(r.cc||t[7]),r.iso,r.iso===initial,r.iso===initial));
 host.append(label,select);host.hidden=false;
 const hint=el('small',{id:'booking-phone-hint',class:'phone-hint'});tel.after(hint);tel.setAttribute('aria-describedby','booking-phone-hint');tel.autocomplete='tel';tel.dir='ltr';
 const current=()=>regions.find(r=>r.iso===select.value);
 let lastCode,shown,picked=false;
 // The page's own message is under the button, off screen on a phone, so say it at the number too.
 function warn(bad){
  hint.textContent=bad?t[9]:current().cc?t[5]:t[6];hint.classList.toggle('phone-error',bad);
  if(bad)tel.setAttribute('aria-invalid','true');else tel.removeAttribute('aria-invalid');
 }
 function sync(){const r=current();tel.value=switchPrefix(tel.value,lastCode,r.cc);lastCode=r.cc;shown=r.iso;btn.textContent=r.flag+'  '+r.name;btn.setAttribute('aria-label',t[0]+': '+btn.textContent+(r.cc?' '+r.cc:''));warn(false);tel.placeholder=examples[r.iso]||(r.cc?'':'+…');}
 function change(){picked=true;sync();reset()}
 select.addEventListener('change',change);sync();
 function focusNumber(){tel.focus();tel.setSelectionRange(tel.value.length,tel.value.length)}
 // Show the country the number belongs to and write the number out in full.
 function settle(){
  if(select.value!==shown){picked=true;sync()} // the Back button restores the country picked last time without a change event
  const hit=recognise(tel.value,current(),picked?'':initial,lib);
  if(!hit)return '';
  if(hit.iso!==select.value){picked=!!hit.named;select.value=hit.iso;sync()}
  tel.value=lib.parsePhoneNumberWithError(hit.number).formatInternational();
  return hit.number;
 }
 // Keep an empty control seeded on touch keyboards, and do not duplicate a pasted calling code.
 tel.addEventListener('input',e=>{
  warn(false);
  const cc=current().cc,raw=phoneText(tel.value),prefix=cc?cc+' ':'+';
  // A + typed over the old number starts a full one: putting +81 in its place would turn +82 10… into +81 82 10….
  const typing=/^insert/.test(e.inputType||'');
  if(!raw || (cc && (raw===cc||(!typing&&cc.startsWith(raw)))))tel.value=prefix;
  else if(!raw.startsWith('+'))tel.value=prefix+raw;
 });
 tel.addEventListener('paste',e=>{
  const pasted=phoneText(e.clipboardData?.getData('text')||'').trim();
  if(!pasted.startsWith('+'))return;
  e.preventDefault();tel.value=pasted;warn(false);reset();focusNumber();
 });
 tel.addEventListener('blur',settle);root.addEventListener?.('pageshow',settle);
 const dlg=el('dialog',{id:'booking-country-dialog',class:'country-dialog','aria-labelledby':'booking-country-title'});
 if(typeof dlg.showModal==='function'){
  host.append(btn);select.hidden=true;label.htmlFor='booking-country-open';btn.id='booking-country-open';
  const title=el('h2',{id:'booking-country-title'},t[1]),close=el('button',{type:'button',class:'country-close','aria-label':t[3]},'×');
  const head=el('div',{class:'country-head'});head.append(title,close);
  const search=el('input',{type:'search','aria-label':t[2],placeholder:t[2],autocomplete:'off',id:'booking-country-search'});
  const list=el('div',{class:'country-options'}),empty=el('p',{class:'country-empty',role:'status'},t[8]);dlg.append(head,search,list,empty);document.body.append(dlg);
  function draw(){const q=folding(search.value),items=regions.filter(r=>q[0]==='+'?/^\+\d*$/.test(q)&&r.cc.startsWith(q):r.key.includes(q));
   list.replaceChildren();for(const r of items){const op=el('button',{type:'button',class:'country-row','aria-pressed':String(r.iso===select.value),'data-region':r.iso});
    op.append(el('span',{'aria-hidden':'true'},r.flag),el('span',{},r.name),el('span',{class:'country-dial'},r.cc||t[7]));list.append(op);}
   empty.hidden=items.length!==0;list.scrollTop=0;
  }
  btn.addEventListener('click',()=>{search.value='';draw();dlg.showModal();search.focus()});
  let picked=false;
  close.addEventListener('click',()=>dlg.close());dlg.addEventListener('close',()=>{if(!picked)btn.focus();picked=false});
  dlg.addEventListener('click',e=>{if(e.target===dlg){const b=dlg.getBoundingClientRect();if(e.clientX<b.left||e.clientX>b.right||e.clientY<b.top||e.clientY>b.bottom)dlg.close()}});
  search.addEventListener('input',draw);
  search.addEventListener('keydown',e=>{if(e.key==='ArrowDown'){e.preventDefault();list.querySelector('button')?.focus()}else if(e.key==='Enter'){e.preventDefault();if(list.childElementCount===1)list.firstElementChild.click()}});
  list.addEventListener('click',e=>{const op=e.target.closest('[data-region]');if(!op)return;select.value=op.dataset.region;change();picked=true;dlg.close();focusNumber()});
 }
 tel.form.addEventListener('reset',()=>queueMicrotask(()=>{picked=false;sync()}));
 return {read:()=>{const n=settle();warn(!n);return n}};
}
root.AbundantBookingPhone={mount,normalize,entries,switchPrefix,readPrefixed,likelyRegion,startRegion,recognise};
})(globalThis);
