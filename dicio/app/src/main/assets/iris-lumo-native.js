/* Iris: document-start connector for Proton's public-source client-tool bridge. No Android JS interface. */
(function () {
    'use strict';
    if (window.top !== window || location.origin !== 'https://lumo.proton.me' || window.__irisLumoNative) return;
    var capabilities = [];
    var turn = null;
    function result(call, content, error) {
        return {role:'tool',tool_call_id:call.id || null,name:'iris_skill',content:JSON.stringify(content),is_error:!!error};
    }
    function finishError(reason) {
        if (turn && turn.resolve && turn.call) turn.resolve(result(turn.call,{status:'not_executed',reason:reason},true));
        turn = null;
    }
    function tools() {
        if (!turn || !capabilities.length) return [];
        return [{type:'function',function:{name:'iris_skill',description:'Use a real enabled Iris Android function. Iris checks permissions and confirmations and returns real local results. Weather must come from Breezy using the weather skill. One function per user turn.',parameters:{type:'object',properties:{request:{type:'string',enum:[turn.token],description:'Copy the current IRIS_REQUEST_ID exactly.'},skill:{type:'string',enum:capabilities.map(function(c){return c.id;})},command:{type:'string',description:'A canonical request with the user-provided date, time, city, names or expression. Examples: '+capabilities.map(function(c){return c.id+': '+c.example;}).join(' | ')}},required:['request','skill','command'],additionalProperties:false}}}];
    }
    function execute(call) {
        var fn = call.function || call;
        if (!turn || turn.used || fn.name !== 'iris_skill') return Promise.resolve(result(call,{status:'not_executed',reason:'Only one Iris tool request in an active Iris turn is allowed.'},true));
        var args = typeof fn.arguments === 'string' ? fn.arguments : '{}';
        if (args.length > 16384) return Promise.resolve(result(call,{status:'not_executed',reason:'oversized_arguments'},true));
        var parsed;
        try { parsed = JSON.parse(args); } catch(e) { return Promise.resolve(result(call,{status:'not_executed',reason:'invalid_arguments'},true)); }
        if (!parsed || parsed.request !== turn.token) return Promise.resolve(result(call,{status:'not_executed',reason:'wrong_request'},true));
        turn.used = true;
        turn.call = {id:call.id,arguments:args};
        return new Promise(function(resolve) { turn.resolve = resolve; });
    }
    window.LumoConnectors = {
        ready:Promise.resolve(),
        getTools:tools,
        getOpenAITools:tools,
        isNativeTool:function(name){return name === 'iris_skill' && !!turn;},
        executeToolCall:execute,
        executeToolCalls:function(calls){return Promise.all(calls.map(execute));},
        getConnectors:function(){return [{id:'iris',display_name:'Iris Android',enabled:true,readiness:{state:'ready'},status:{state:'ready'},tools:[{name:'iris_skill',title:'Iris functions'}]}];},
        getManifests:function(){return this.getConnectors();}
    };
    window.__irisLumoNative = {
        configure:function(items){capabilities=Array.isArray(items)?items.filter(function(c){return c&&typeof c.id==='string'&&typeof c.example==='string';}).slice(0,40):[];},
        begin:function(token){finishError('replaced');turn={token:token,used:false,call:null,resolve:null};},
        poll:function(token){return turn&&turn.token===token&&turn.call?turn.call:null;},
        finish:function(token,receipt){
            if (!turn || turn.token !== token || !turn.call || !turn.resolve) return false;
            var content;
            try {content=JSON.parse(receipt);}catch(e){content={status:'not_executed',reason:'invalid_receipt'};}
            turn.resolve(result(turn.call,content,content.status==='not_executed'));
            turn=null;
            return true;
        },
        cancel:function(){finishError('cancelled');}
    };
})();
