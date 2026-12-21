const html = `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Report a bug · nekoCapture</title><style>
*{box-sizing:border-box}body{margin:0;color:#edf4f4;background:#090e11;font:16px/1.5 system-ui,sans-serif;color-scheme:dark}
main{max-width:580px;margin:0 auto;padding:clamp(22px,6vw,48px) 21px}
header,footer{display:flex;align-items:center;justify-content:space-between;gap:12px}
header{color:#94f4d0;font-weight:750;letter-spacing:-.5px;padding-bottom:19px;border-bottom:1px solid #283338}
small,p,#count{font-size:14px;color:#a6b7bd;font-weight:400;letter-spacing:normal}
h1{font-size:32px;letter-spacing:-1px;margin:24px 0 6px}p{margin:0 0 22px}
label{font-weight:650;display:block;margin:17px 0 7px}
textarea,select{font:inherit;color:#f6fbfc;background:#131c21;border:1px solid #354249;display:block;border-radius:14px;padding:13px;width:100%;resize:vertical}
:focus-visible{outline:2px solid #94f4d0;outline-offset:2px}
#count{display:block;text-align:right;margin-top:3px}
button{font:inherit;font-weight:700;background:#94f4d0;color:#0b231b;border:0;padding:14px 20px;border-radius:30px;cursor:pointer;width:100%}
button:disabled{opacity:.6}#message{color:#94f4d0;margin-top:14px}#summary{white-space:pre-line;overflow-wrap:anywhere;color:#b9cace;font-size:14px}
#remove{font-size:14px;background:none;color:#94f4d0;padding:7px 0;text-align:left}
aside{border-left:2px solid #94f4d0;padding:2px 12px;margin:8px 0 22px}footer{margin-top:24px;color:#95a4ad;font-size:13px}
</style></head><body><main><header>nekoCapture <small id="version">Support</small></header>
<h1>Report a bug</h1><p>Your report goes to the nekoCapture Discord channel. Anyone with access to that channel can read it.</p>
<form id="report" method="post" action="/submit" autocomplete="off">
<label for="area">Where did it happen?</label><select id="area"><option>Photo</option><option>Video</option><option>Light</option><option>Looks</option><option>Saving files</option><option>Other</option></select>
<label for="body">What went wrong?</label><textarea id="body" rows="6" required minlength="8" maxlength="1200" placeholder="What did you try? What happened instead?"></textarea>
<span id="count">0 / 1200</span>
<aside hidden id="details"><strong>Included settings</strong><div id="summary"></div><button type="button" id="remove">Remove settings</button></aside>
<p>Only the message, category, app version and settings shown here go to Discord. Leave out names, passwords and other private details.</p>
<button id="send" type="submit">Send to Discord</button></form><div id="message" role="status"></div>
<footer>Return to the camera with Back.</footer></main>
<script nonce="NONCE">
const el=id=>document.getElementById(id), params=new URLSearchParams(location.hash.slice(1));
history.replaceState(null,'','/');
const v=/^[0-9][0-9a-z.-]{0,22}$/i.test(params.get('v')||'')?params.get('v'):'';
let setup=(params.get('setup')||'').slice(0,280);
el('version').textContent=v?'v'+v:'Support';
el('area').value=setup.includes('Video')?'Video':setup.includes('Photo')?'Photo':'Other';
el('details').hidden=!setup;el('summary').textContent=setup;
el('remove').onclick=()=>{setup='';el('summary').textContent='';el('details').hidden=true};
el('body').oninput=()=>el('count').textContent=el('body').value.length+' / 1200';
el('report').onsubmit=async e=>{
 e.preventDefault();
 if(el('send').disabled)return;
 if(el('body').value.trim().length<8){el('message').textContent='Please describe what happened in a little more detail.';return}
 el('send').disabled=true;el('message').textContent='Sending…';
 try{
  const response=await fetch('/submit',{method:'POST',headers:{'Content-Type':'application/json','X-Report':'NONCE'},body:JSON.stringify({v,setup,area:el('area').value,body:el('body').value.trim()})});
  if(response.status===204){el('report').hidden=true;el('message').textContent='Sent to Discord. Thank you for helping improve nekoCapture.';return}
  el('message').textContent=response.status===429?(response.headers.has('X-Report-Error')?'Discord is busy. Please try later. '+response.headers.get('X-Report-Error'):'Report limit reached. Try again in ten minutes.'):response.status===403?'This form expired. Copy your message and reopen the form.':'Delivery failed ('+(response.headers.get('X-Report-Error')||response.status)+'). Your draft is still here.';
 }catch{el('message').textContent='Delivery unconfirmed. Check your connection.'}
 el('send').disabled=false;
};
</script></body></html>`;

function reply(status) { return new Response(null,{status,headers:{'Cache-Control':'no-store'}}); }

async function limit(db, key, max) {
 const now=Math.floor(Date.now()/600000);
 const result=await db.prepare('INSERT INTO report_limits VALUES (?,1,?) ON CONFLICT(bucket) DO UPDATE SET hits=hits+1 WHERE hits < ? RETURNING hits')
   .bind(now+':'+key,now+1,max).first();
 return !!result;
}

async function handle(request,env) {
 const url=new URL(request.url);
 const client=(request.headers.get('Cookie')||'').match(/(?:^|; *)__Host-reporter=([0-9a-f]{32})(?:;|$)/)?.[1];
 if(request.method==='GET'&&url.pathname==='/'){
   const nonce=crypto.randomUUID().replaceAll('-','');
   const page=new Response(html.replaceAll('NONCE',nonce),{headers:{
     'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store','Referrer-Policy':'no-referrer',
     'X-Content-Type-Options':'nosniff','Permissions-Policy':'camera=(), microphone=(), geolocation=()',
     'Content-Security-Policy':"default-src 'none'; frame-ancestors 'none'; connect-src 'self'; form-action 'none'; base-uri 'none'; style-src 'unsafe-inline'; script-src 'nonce-"+nonce+"'",
     'Set-Cookie':'__Host-neko='+nonce+'; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age=1800'
   }});
   if(!client)page.headers.append('Set-Cookie','__Host-reporter='+crypto.randomUUID().replaceAll('-','')+'; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age=1800');
   return page;
 }
 if(request.method!=='POST'||url.pathname!=='/submit')return reply(404);
 const nonce=request.headers.get('X-Report');
 if(request.headers.get('Origin')!==url.origin || !/^[0-9a-f]{32}$/.test(nonce||'') ||
   !(request.headers.get('cookie')||'').split(/; */).includes('__Host-neko='+nonce))return reply(403);
 if(request.headers.get('content-type')!=='application/json')return reply(415);
 const length=Number(request.headers.get('content-length'));
 if(length>10000||length<=0||!Number.isInteger(length))return reply(413);
 let data;
 try{data=await request.json()}catch{return reply(400)}
 const {v,setup,area,body}=data||{};
 if(!['Photo','Video','Light','Looks','Saving files','Other'].includes(area)||
   typeof v!=='string'||!/^([0-9][0-9a-z.-]{0,22})?$/i.test(v)||
   typeof setup!=='string'||setup.length>280||typeof body!=='string'||body.trim().length<8||body.length>1200)return reply(400);
 const hook=env.DISCORD_WEBHOOK;
 if(!/^https:\/\/discord\.com\/api\/webhooks\/\d+\/[\w-]+$/.test(hook||''))return reply(503);
 const ip=request.headers.get('cf-connecting-ip')||(client?'session-'+client:'unknown');
 const hash=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(hook+'|'+Math.floor(Date.now()/600000)+'|'+ip));
 const key=Array.from(new Uint8Array(hash).slice(0,12)).join('.');
 await env.DB.prepare('DELETE FROM report_limits WHERE expires<=?').bind(Math.floor(Date.now()/600000)).run();
 if(!await limit(env.DB,key,3)||!await limit(env.DB,'global',30))return reply(429);
 const clean=s=>s.replace(/[\u0000-\u0009\u000b-\u001f\u202a-\u202e\u2066-\u2069]/g,' ').replaceAll('@','＠').replaceAll(String.fromCharCode(96),'ʼ');
 const fence=String.fromCharCode(96).repeat(3);
 const content='**nekoCapture · '+area+' report**'+(v?' · v'+v:'')+'\n'+fence+'\n'+clean(body.trim())+(setup?'\n\nSettings\n'+clean(setup):'')+'\n'+fence;
 const res=await fetch(hook+'?wait=true',{method:'POST',redirect:'manual',headers:{'Content-Type':'application/json','User-Agent':'DiscordBot (https://github.com/NekoEncodes/nekocapture, 0.14)'},body:JSON.stringify({content,allowed_mentions:{parse:[]},flags:4})});
 if(res.ok)return reply(204);
 let code=0;
 try {const result=await res.json();if(Number.isInteger(result.code))code=result.code}catch{}
 const reason='D'+res.status+'-'+code;
 console.error('Discord rejected report',reason);
 return new Response(null,{status:res.status===429?429:502,headers:{'X-Report-Error':reason,'Cache-Control':'no-store'}});
}
export default {async fetch(request,env){try{return await handle(request,env)}catch{console.error('Report relay failed');return reply(503)}}};
