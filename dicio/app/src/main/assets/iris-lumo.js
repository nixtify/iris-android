/* Iris: use Proton's native composer API; no credential access or JavaScript-to-Android interface. */
(function () {
    'use strict';
    if (window.top !== window || location.origin !== 'https://lumo.proton.me') return 'wrong_origin';
    if (window.__irisLumo && window.__irisLumo.version === 2) return 'ready';
    var pending = null;
    function api() { return window.nativeComposerApiInstance; }
    function state() { var a = api(); return a && typeof a.getState === 'function' ? a.getState() : null; }
    function messages() { return Array.from(document.querySelectorAll('[data-message-role][data-message-id]')); }
    function status() {
        var s = state();
        if (s && typeof api().onComposerError === 'function' && !api().__irisErrorHook) {
            var original = api().onComposerError;
            api().onComposerError = function (error) {
                if (pending) pending.error = /limit/i.test(String(error)) ? 'limit' : 'provider_error';
                return original.apply(this, arguments);
            };
            api().__irisErrorHook = true;
        }
        var flags = s && s.featureFlags || {};
        return {status: s && typeof api().sendPrompt === 'function' ? 'ready' : 'connect',
            model: s ? String(s.model || '') : '', busy: !!s && s.lumoMode !== 'Idle',
            responseMode: s ? String(s.responseMode || '') : '', guest: !!(s && s.userFlags && s.userFlags.isGuestUser),
            modelSelection: flags.isModelSelectionEnabled === true && typeof api().changeModelTier === 'function',
            responseSelection: flags.isModelSelectionEnabled === true && typeof api().changeResponseMode === 'function',
            aperture: flags.isApertusModelEnabled === true,
            maxAvailability: s ? String(s.maxModelAvailability || (s.isMaxModelAvailable === true ? 'available' : 'unknown')) : 'unknown'};
    }
    window.__irisLumo = {
        version: 2,
        status: status,
        select: function (kind, value) {
            var current = status();
            if (current.status !== 'ready' || current.busy || pending) return {status:'busy'};
            if (kind === 'model') {
                if (!current.modelSelection || ['lumo-lite','lumo-max','apertus-15'].indexOf(value) < 0 ||
                    (value === 'apertus-15' && !current.aperture) || (value === 'lumo-max' && current.maxAvailability !== 'available')) return {status:'unavailable'};
                Promise.resolve(api().changeModelTier(value)).catch(function(){});
            } else if (kind === 'response') {
                if (!current.responseSelection || ['fast','thinking'].indexOf(value) < 0) return {status:'unavailable'};
                Promise.resolve(api().changeResponseMode(value)).catch(function(){});
            } else return {status:'unavailable'};
            // This acknowledges only a request. Android must read back the real provider state.
            return {status:'requested'};
        },
        start: function (token, prompt) {
            status();
            var s = state();
            if (!s || typeof api().sendPrompt !== 'function') return {status: 'connect'};
            if (pending || s.lumoMode !== 'Idle') return {status: 'busy'};
            if ((s.attachedFiles && s.attachedFiles.length) || (s.editMode && s.editMode.active) || s.isCreateImageEnabled || s.selectedCustomLumo) return {status: 'text_mode'};
            var baseline = new Set(messages().map(function (n) { return n.getAttribute('data-message-id'); }));
            pending = {token: token, baseline: baseline, text: '', stable: 0, started: Date.now(), accepted:false};
            // sendPrompt consumes this explicit value, independently of the web's automatic-search preference.
            if (window.__irisLumoNative) {
                var marker = 'CURRENT_INPUT:\n';
                var at = prompt.lastIndexOf(marker);
                window.__irisLumoNative.configure([]);
                if (at >= 0) {
                    try { window.__irisLumoNative.configure(JSON.parse(prompt.slice(at + marker.length)).enabled_skills); } catch(e) { pending=null; return {status:'failed'}; }
                }
                window.__irisLumoNative.begin(token);
            }
            api().setWebSearch(false);
            Promise.resolve(api().sendPrompt(prompt)).catch(function () { if (pending && pending.token === token) pending.error = 'provider_error'; });
            return {status: 'sent'};
        },
        read: function (token) {
            if (!pending || pending.token !== token) return {status: 'cancelled'};
            if (pending.error) { var error = pending.error; return {status: error}; }
            var s = state();
            if (!s) return {status: 'connect'};
            var call = window.__irisLumoNative && window.__irisLumoNative.poll(token);
            if (call && !pending.handedOff) {
                var args = call.arguments.trim();
                if (args[0] !== '{' || args[args.length-1] !== '}') { return {status:'failed'}; }
                pending.handedOff = true;
                return {status:'native_tool',text:'{"type":"tool",'+args.slice(1,-1)+'}'};
            }
            var ordered = messages();
            var ownUser = ordered.findIndex(function (n) { return n.getAttribute('data-message-role') === 'user' && !pending.baseline.has(n.getAttribute('data-message-id')) && n.textContent.indexOf(token) >= 0; });
            if (s.lumoMode !== 'Idle' || ownUser >= 0) pending.accepted = true;
            if (ownUser < 0) return {status: !pending.accepted && Date.now()-pending.started > 10000 ? 'not_sent' : 'waiting'};
            var fresh = [];
            for (var i = ownUser + 1; i < ordered.length; i++) {
                var node = ordered[i];
                if (node.getAttribute('data-message-role') === 'user') break;
                if (node.getAttribute('data-message-role') === 'assistant' && !pending.baseline.has(node.getAttribute('data-message-id'))) fresh.push(node);
            }
            if (!fresh.length) return {status: 'waiting'};
            var last = fresh[fresh.length - 1];
            var code = Array.from(last.querySelectorAll('.lumo-code-block-copy-source, pre code')).find(function (n) { return n.textContent.trim().startsWith('{'); });
            var blocks = Array.from(last.querySelectorAll('.markdown-rendering'));
            if (!code && !blocks.length) return {status: 'waiting'};
            var text = code ? code.textContent.trim() : blocks.map(function (n) { return n.textContent.trim(); }).join('\n').trim();
            if (text.length > 20000) { pending = null; return {status: 'oversized'}; }
            pending.stable = text && text === pending.text ? pending.stable + 1 : 0;
            pending.text = text;
            if (s.lumoMode !== 'Idle' || pending.stable < 2 || !text) return {status: 'waiting'};
            pending = null;
            return {status: 'done', text: text};
        },
        finishTool: function(token, receipt) {
            var finished = window.__irisLumoNative && window.__irisLumoNative.finish(token, receipt);
            if (finished && pending && pending.token === token) pending = null;
            return {status:finished?'finished':'idle'};
        },
        cancel: function () {
            if (window.__irisLumoNative) window.__irisLumoNative.cancel();
            if (pending && api() && typeof api().abortPrompt === 'function') api().abortPrompt();
            pending = null;
            return {status: 'cancelled'};
        }
    };
    return 'ready';
})();
