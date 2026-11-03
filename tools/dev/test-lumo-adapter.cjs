#!/usr/bin/env node
// Offline browser fixtures for the exact production adapter. No Lumo requests, login or phone actions.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const assert = require('node:assert/strict');
const executablePath = process.env.IRIS_CHROMIUM || ['/usr/bin/chromium', '/usr/bin/google-chrome', '/usr/bin/google-chrome-stable'].find(p => fs.existsSync(p));
const nativeAdapter = fs.readFileSync(path.join(__dirname, '../../dicio/app/src/main/assets/iris-lumo-native.js'), 'utf8');
const adapter = fs.readFileSync(path.join(__dirname, '../../dicio/app/src/main/assets/iris-lumo.js'), 'utf8');
const fixture = '<!doctype html><html><body><textarea></textarea><div id="messages"></div><script>' +
'window.testState={lumoMode:"Idle",model:"fixture-model",isWebSearchEnabled:true,attachedFiles:[],editMode:{active:false}};window.sent=[];window.aborted=0;' +
'window.nativeComposerApiInstance={getState:()=>window.testState,setWebSearch:v=>window.testState.isWebSearchEnabled=v,sendPrompt:p=>window.sent.push({prompt:p,search:window.testState.isWebSearchEnabled}),onComposerError:()=>{},changeModelTier:v=>window.requestedModel=v,changeResponseMode:v=>window.requestedMode=v,abortPrompt:()=>{window.aborted++;window.testState.lumoMode="Idle";}};' +
'window.user=(id,text)=>{const n=document.createElement("div");n.dataset.messageRole="user";n.dataset.messageId=id;n.textContent=text;document.querySelector("#messages").append(n);};' +
'window.answer=(id,text)=>{const n=document.createElement("div");n.dataset.messageRole="assistant";n.dataset.messageId=id;n.innerHTML="<span>Worked through your question</span><div class=markdown-rendering></div><span>Conversation encrypted</span>";n.querySelector(".markdown-rendering").textContent=text;document.querySelector("#messages").append(n);};' +
'</script></body></html>';
(async () => {
 const browser = await chromium.launch({executablePath, headless:true,args:['--no-sandbox','--disable-dev-shm-usage']});
 const page=await browser.newPage();
 let passed=0;
 try {
  await page.route('**/*', async route => {
   if (new URL(route.request().url()).hostname==='lumo.proton.me') await route.fulfill({contentType:'text/html',body:fixture});
   else await route.abort();
  });
  const reset=async()=>{await page.goto('https://lumo.proton.me/fixture');await page.evaluate(adapter);};
  const start=(token,prompt='test')=>page.evaluate(({token,prompt})=>window.__irisLumo.start(token,prompt),{token,prompt});
  const read=token=>page.evaluate(t=>window.__irisLumo.read(t),token);
  await reset();
  assert.equal((await page.evaluate(()=>window.__irisLumo.status())).status,'ready');passed++;
  const literal='"}; window.unsafeExecuted=true; //';
  assert.equal((await start('request-one',literal)).status,'sent');
  assert.deepEqual(await page.evaluate(()=>window.sent),[{prompt:literal,search:false}]);
  assert.equal(await page.evaluate(()=>window.unsafeExecuted===undefined),true);passed++;
  assert.equal((await start('request-two')).status,'busy');assert.equal(await page.evaluate(()=>window.sent.length),1);passed++;
  assert.equal((await read('request-two')).status,'cancelled');passed++;
  await page.evaluate(()=>{window.user('u1','request-one');window.answer('a1','{"type":"reply","text":"literal result"}');window.testState.lumoMode='Working';});
  assert.equal((await read('request-one')).status,'waiting');passed++;
  await page.evaluate(()=>window.testState.lumoMode='Idle');
  await read('request-one');
  const result=await read('request-one');
  assert.equal(result.status,'done');assert.equal(result.text,'{"type":"reply","text":"literal result"}');passed++;
  assert.equal((await read('request-one')).status,'cancelled');passed++;
  await start('request-new');assert.equal((await read('request-new')).status,'waiting');
  await page.evaluate(()=>{window.user('other-user','other-request');window.answer('other-answer','old result');});
  assert.equal((await read('request-new')).status,'waiting');passed++;
  await page.evaluate(()=>window.__irisLumo.cancel());assert.equal(await page.evaluate(()=>window.aborted),1);assert.equal((await read('request-new')).status,'cancelled');passed++;
  for(const [key,value] of [['attachedFiles',[{id:'fake'}]],['editMode',{active:true}],['isCreateImageEnabled',true],['selectedCustomLumo',{id:'fake'}]]) {
   await reset();await page.evaluate(({key,value})=>window.testState[key]=value,{key,value});assert.equal((await start('blocked')).status,'text_mode');assert.equal(await page.evaluate(()=>window.sent.length),0);passed++;
  }
  await reset();await page.evaluate(()=>window.testState.lumoMode='Working');assert.equal((await start('busy')).status,'busy');passed++;
  await reset();
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('model','lumo-lite'))).status,'unavailable');passed++;
  await page.evaluate(()=>{window.testState.featureFlags={isModelSelectionEnabled:true};window.testState.maxModelAvailability='unavailable_limit_reached';});
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('model','lumo-max'))).status,'unavailable');passed++;
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('model','apertus-15'))).status,'unavailable');passed++;
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('model','lumo-lite'))).status,'requested');
  assert.equal(await page.evaluate(()=>window.requestedModel),'lumo-lite');assert.equal(await page.evaluate(()=>window.testState.model),'fixture-model');passed++;
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('response','fast'))).status,'requested');assert.equal(await page.evaluate(()=>window.requestedMode),'fast');passed++;
  assert.equal((await page.evaluate(()=>window.__irisLumo.select('response','evil'))).status,'unavailable');passed++;
  await reset();await start('provider-error');await page.evaluate(()=>window.nativeComposerApiInstance.onComposerError('MessageLimitReached'));
  assert.equal((await read('provider-error')).status,'limit');await page.evaluate(()=>window.__irisLumo.cancel());passed++;
  await reset();await start('not-delivered');await page.evaluate(()=>{const realNow=Date.now();Date.now=()=>realNow+11000;});assert.equal((await read('not-delivered')).status,'not_sent');passed++;
  await reset();await page.evaluate(nativeAdapter);
  assert.equal(await page.evaluate(()=>window.LumoConnectors.getTools().length),0);passed++;
  const nativePrompt=token=>'IRIS_REQUEST_ID='+token+'\nCURRENT_INPUT:\n'+JSON.stringify({request:token,enabled_skills:[{id:'weather',example:'Wetter Paris'}]});
  assert.equal((await start('native-one',nativePrompt('native-one'))).status,'sent');
  assert.equal(await page.evaluate(()=>window.LumoConnectors.getTools()[0].function.parameters.properties.request.enum[0]),'native-one');passed++;
  await page.evaluate(()=>{window.nativeResult=null;window.LumoConnectors.executeToolCall({id:'native-call-1',function:{name:'iris_skill',arguments:JSON.stringify({request:'native-one',skill:'weather',command:'Wetter morgen in Paris'})}}).then(r=>window.nativeResult=r);});
  const nativeFrame=await read('native-one');assert.equal(nativeFrame.status,'native_tool');assert.equal(JSON.parse(nativeFrame.text).skill,'weather');assert.equal(JSON.parse(nativeFrame.text).request,'native-one');passed++;
  const second=await page.evaluate(()=>window.LumoConnectors.executeToolCall({id:'extra-call',function:{name:'iris_skill',arguments:JSON.stringify({request:'native-one',skill:'weather',command:'Wetter Berlin'})}}));
  assert.equal(second.is_error,true);passed++;
  await page.evaluate(()=>window.__irisLumo.finishTool('wrong-token',JSON.stringify({status:'handled_locally'})));
  assert.equal(await page.evaluate(()=>window.nativeResult),null);passed++;
  await page.evaluate(()=>window.__irisLumo.finishTool('native-one',JSON.stringify({status:'handled_locally',verified_completion:false,local_answer:'fixture only'})));
  await page.waitForFunction(()=>window.nativeResult!==null);
  assert.equal(await page.evaluate(()=>window.nativeResult.tool_call_id),'native-call-1');assert.equal(await page.evaluate(()=>JSON.parse(window.nativeResult.content).local_answer),'fixture only');passed++;
  await start('native-two',nativePrompt('native-two'));
  const stale=await page.evaluate(()=>window.LumoConnectors.executeToolCall({id:'stale',function:{name:'iris_skill',arguments:JSON.stringify({request:'native-one',skill:'weather',command:'Wetter Paris'})}}));
  assert.equal(stale.is_error,true);assert.equal((await read('native-two')).status,'waiting');passed++;
  await page.evaluate(()=>{window.cancelResult=null;window.LumoConnectors.executeToolCall({id:'cancel-me',function:{name:'iris_skill',arguments:JSON.stringify({request:'native-two',skill:'weather',command:'Wetter Paris'})}}).then(r=>window.cancelResult=r);window.__irisLumo.cancel();});
  await page.waitForFunction(()=>window.cancelResult!==null);assert.equal(await page.evaluate(()=>window.cancelResult.is_error),true);passed++;
  await reset();await page.evaluate(()=>document.querySelector('textarea').remove());assert.equal((await page.evaluate(()=>window.__irisLumo.status())).status,'connect');passed++;
  await reset();await page.evaluate(nativeAdapter);
  await start('boot','CURRENT_INPUT:\n'+JSON.stringify({boot_only:true,enabled_skills:[{id:'weather',example:'Wetter'}]}));assert.equal(await page.evaluate(()=>window.LumoConnectors.getTools().length),0);passed++;
  await page.evaluate(()=>window.__irisLumo.cancel());await start('small','CURRENT_INPUT:\n'+JSON.stringify({skill_ids:['weather','current_time']}));assert.deepEqual(await page.evaluate(()=>window.LumoConnectors.getTools()[0].function.parameters.properties.skill.enum),['weather','current_time']);passed++;
  await page.evaluate(()=>{window.__irisLumo.cancel();window.__irisLumo.markPrepared('owned');});assert.equal((await page.evaluate(()=>window.__irisLumo.status())).context,'owned');passed++;
  await page.evaluate(()=>history.pushState({},'', '/other-chat'));assert.equal((await page.evaluate(()=>window.__irisLumo.status())).context,'');passed++;
  await reset();await page.evaluate(()=>window.testState.lumoMode='Working');await page.evaluate(()=>window.__irisLumo.cancel());assert.equal(await page.evaluate(()=>window.aborted),1);passed++;
  await reset();await page.evaluate(()=>{window.user('old','history');const b=document.createElement('button');b.setAttribute('aria-label','New chat');b.onclick=()=>{const d=document.createElement('div');d.setAttribute('role','dialog');d.innerHTML='<a href="https://account.proton.me/lumo">Sign in</a><button>Continue</button>';d.querySelector('button').onclick=()=>{document.querySelector('#messages').innerHTML='';d.remove();};document.body.append(d);};document.body.append(b);});
  assert.equal((await page.evaluate(()=>window.__irisLumo.newChat())).status,'requested');assert.equal((await page.evaluate(()=>window.__irisLumo.finishNewChat())).status,'waiting');assert.equal((await page.evaluate(()=>window.__irisLumo.finishNewChat())).status,'ready');passed++;
  await reset();await page.evaluate(()=>{window.user('old','history');const b=document.createElement('button');b.setAttribute('aria-label','New chat');b.onclick=()=>{const d=document.createElement('div');d.setAttribute('role','dialog');d.innerHTML='<button>Continue</button>';d.querySelector('button').onclick=()=>window.unsafeContinue=true;document.body.append(d);};document.body.append(b);});await page.evaluate(()=>window.__irisLumo.newChat());await page.evaluate(()=>window.__irisLumo.finishNewChat());assert.equal(await page.evaluate(()=>window.unsafeContinue===undefined),true);passed++;
  await page.unrouteAll();await page.route('**/*',route=>route.fulfill({contentType:'text/html',body:fixture}));await page.goto('https://account.proton.me/fixture');
  assert.equal(await page.evaluate(adapter),'wrong_origin');assert.equal(await page.evaluate(()=>typeof window.__irisLumo),'undefined');await page.evaluate(nativeAdapter);assert.equal(await page.evaluate(()=>typeof window.LumoConnectors),'undefined');passed++;
  console.log(JSON.stringify({fixture_tests:passed,failures:0,real_lumo_requests:0,device_tests:false}));
 }finally{await browser.close();}
})().catch(e=>{console.error(e.stack);process.exitCode=1;});
