#!/usr/bin/env node
// Opt-in mobile browser EMULATION, never a Pixel/WebView/device test. Synthetic questions only.
const {chromium,devices}=require('playwright');const fs=require('fs');const path=require('path');
if(!process.argv.includes('--live')){console.log('Usage: node tools/dev/probe-lumo-mobile.cjs --live [report.json]. Uses the normal Lumo guest website, no API server or Android actions.');process.exit(0);}
const root=path.join(__dirname,'../..');
(async()=>{const browser=await chromium.launch({executablePath:process.env.IRIS_CHROMIUM||['/usr/bin/chromium','/usr/bin/google-chrome','/usr/bin/google-chrome-stable'].find(p=>fs.existsSync(p)),headless:true,args:['--no-sandbox','--disable-dev-shm-usage'],proxy:process.env.HTTPS_PROXY?{server:process.env.HTTPS_PROXY}:undefined});
const context=await browser.newContext({...devices['Pixel 7']});const page=await context.newPage();
const report={normal_lumo_webclient:true,mobile_browser_emulation:true,device_execution:false,early_access_api_used:false,external_proxy_api_used:false,synthetic_questions:true,cases:[]};
try{await page.addInitScript(fs.readFileSync(path.join(root,'dicio/app/src/main/assets/iris-lumo-native.js'),'utf8'));await page.goto('https://lumo.proton.me',{waitUntil:'domcontentloaded',timeout:45000});await page.waitForFunction(()=>window.nativeComposerApiInstance,{timeout:45000});await page.waitForTimeout(3000);await page.evaluate(fs.readFileSync(path.join(root,'dicio/app/src/main/assets/iris-lumo.js'),'utf8'));
report.initial_state=await page.evaluate(()=>window.__irisLumo.status());
const requested=await page.evaluate(()=>window.__irisLumo.select('response','fast'));let confirmed=false;
for(let i=0;i<30;i++){await page.waitForTimeout(100);if((await page.evaluate(()=>window.__irisLumo.status())).responseMode==='fast'){confirmed=true;break;}}
report.cases.push({kind:'response_mode',requested:requested.status,provider_readback_fast:confirmed,provider_selection_enabled:report.initial_state.responseSelection,valid:report.initial_state.responseSelection?requested.status==='requested'&&confirmed:requested.status==='unavailable'&&!confirmed});
const prompts=JSON.parse(fs.readFileSync(path.join(root,'dicio/app/build/reports/lumo/production-prompts.json'),'utf8'));
const inputs=[{kind:'connection_reply'},...prompts.slice(0,2).map((p,i)=>({kind:i?'weather_tool':'time_tool',prompt:p.native_prompt}))];
for(let index=0;index<inputs.length;index++){
await page.evaluate(()=>window.__irisLumo.cancel());await page.waitForFunction(()=>window.nativeComposerApiInstance.getState().lumoMode==='Idle',{timeout:20000});
const token=require('crypto').randomUUID();const entry=inputs[index];const prompt=entry.prompt?entry.prompt.replaceAll('synthetic-request-123456789',token):'Return exactly this JSON and nothing else: '+JSON.stringify({request:token,type:'reply',text:'Iris connection test'});
const started=Date.now();let item={kind:entry.kind};item.start_status=(await page.evaluate(({token,prompt})=>window.__irisLumo.start(token,prompt),{token,prompt})).status;
for(let poll=0;poll<130;poll++){await page.waitForTimeout(500);const response=await page.evaluate(t=>window.__irisLumo.read(t),token);if(response.status==='waiting')continue;item.status=response.status;
if(response.text){try{const frame=JSON.parse(response.text.trim().replace(/^```(?:json)?\s*/i,'').replace(/\s*```$/,''));item.request_matched=frame.request===token;item.frame_type=frame.type;item.frame_skill=frame.skill;item.valid=item.request_matched&&(index===0?frame.type==='reply'&&frame.text==='Iris connection test':frame.type==='tool'&&frame.skill===(index===1?'current_time':'weather'));}catch(e){item.valid=false;}}
if(response.status==='native_tool')await page.evaluate(t=>window.__irisLumo.finishTool(t,JSON.stringify({status:'not_executed',reason:'mobile_browser_emulation_no_android_device'})),token);break;}
item.elapsed_ms=Date.now()-started;report.cases.push(item);if(!item.valid)break;
}
await page.evaluate(()=>window.__irisLumo.cancel());
}catch(e){report.error=e.name+': '+e.message.replace(/https?:\/\/[^\s]+/g,'[URL]').slice(0,200);}
finally{await browser.close();}
report.valid_cases=report.cases.filter(c=>c.valid).length;report.native_function_calls=report.cases.filter(c=>c.status==='native_tool').length;
const output=process.argv.find(a=>a.endsWith('.json'))||'/tmp/iris-lumo-mobile-report.json';fs.writeFileSync(output,JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report));if(report.valid_cases!==4)process.exitCode=1;
})().catch(e=>{console.error(e.name);process.exitCode=1;});
