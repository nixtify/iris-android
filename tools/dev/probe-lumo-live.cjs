#!/usr/bin/env node
// Explicit opt-in live test against the NORMAL Lumo web client. No API key, Early Access endpoint or Android action.
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
if(!process.argv.includes('--live')) {console.log('Usage: node tools/dev/probe-lumo-live.cjs --live [report.json]. Sends three synthetic questions to the normal Lumo website.');process.exit(0);}
const root=path.join(__dirname,'../..');
const fixtures=JSON.parse(fs.readFileSync(path.join(root,'dicio/app/build/reports/lumo/production-prompts.json'),'utf8'));
const executablePath=process.env.IRIS_CHROMIUM||['/usr/bin/chromium','/usr/bin/google-chrome','/usr/bin/google-chrome-stable'].find(p=>fs.existsSync(p));
(async()=>{
 const browser=await chromium.launch({executablePath,headless:true,args:['--no-sandbox','--disable-dev-shm-usage'],proxy:process.env.HTTPS_PROXY?{server:process.env.HTTPS_PROXY}:undefined});
 const page=await browser.newPage();
 const report={normal_lumo_webclient:true,early_access_api_used:false,external_proxy_api_used:false,device_execution:false,synthetic_questions:true,cases:[]};
 try {
  await page.addInitScript(fs.readFileSync(path.join(root,'dicio/app/src/main/assets/iris-lumo-native.js'),'utf8'));
  await page.goto('https://lumo.proton.me',{waitUntil:'domcontentloaded',timeout:45000});
  await page.waitForFunction(()=>window.nativeComposerApiInstance&&document.querySelector('textarea'),{timeout:45000});
  await page.waitForTimeout(7000);
  await page.evaluate(fs.readFileSync(path.join(root,'dicio/app/src/main/assets/iris-lumo.js'),'utf8'));
  for(let index=0;index<fixtures.length;index++) {
   const entry=fixtures[index];const token=require('crypto').randomUUID();const startTime=Date.now();
   await page.evaluate(()=>window.__irisLumo.cancel());
   await page.waitForFunction(()=>window.nativeComposerApiInstance.getState().lumoMode==='Idle',{timeout:25000});
   const prompt=entry.native_prompt.replaceAll('synthetic-request-123456789',token);
   const one={question:entry.question};
   const start=await page.evaluate(({token,prompt})=>window.__irisLumo.start(token,prompt),{token,prompt});
   one.start_status=start.status;
   if(start.status!=='sent'){report.cases.push(one);break;}
   for(let i=0;i<180;i++) {
    await page.waitForTimeout(500);
    const response=await page.evaluate(t=>window.__irisLumo.read(t),token);
    if(response.status==='waiting')continue;
    one.status=response.status;
    one.native_function_call=response.status==='native_tool';
    if(response.text) {
     try {
      const frame=JSON.parse(response.text.trim().replace(/^```(?:json)?\s*/i,'').replace(/\s*```$/,''));
      one.request_matched=frame.request===token;
      one.valid=one.request_matched&&(index===0?frame.type==='tool'&&frame.skill==='current_time':index===1?frame.type==='tool'&&frame.skill==='weather':frame.type==='ask'&&frame.slot==='time'||frame.type==='tool'&&frame.skill==='alarm');
      frame.request='synthetic-live-case-'+(index+1);one.frame=frame;
     }catch(e){one.valid=false;one.response_format='non_protocol_text';}
    }
    if(one.native_function_call)await page.evaluate(t=>window.__irisLumo.finishTool(t,JSON.stringify({status:'not_executed',reason:'browser_test_no_android_device'})),token);
    break;
   }
   if(!one.status)one.status='timeout';
   one.elapsed_ms=Date.now()-startTime;
   report.cases.push(one);
   if(!one.valid)break;
  }
  await page.evaluate(()=>window.__irisLumo.cancel());
 }catch(e){report.error=e.message.replace(/https?:\/\/[^\s]+/g,'[URL]').slice(0,500);}
 finally{await browser.close();}
 report.valid_cases=report.cases.filter(c=>c.valid).length;
 report.native_function_calls=report.cases.filter(c=>c.native_function_call).length;
 const output=process.argv.find(a=>a.endsWith('.json'))||'/tmp/iris-lumo-live-report.json';
 fs.writeFileSync(output,JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report));
 if(report.valid_cases!==3)process.exitCode=1;
})().catch(e=>{console.error(e.name);process.exitCode=1;});
