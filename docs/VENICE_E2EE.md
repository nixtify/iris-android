# Venice AI (encrypted, private and anonymized text)

The AI assistant settings include a Venice provider. Its default model is
`e2ee-gemma-4-26b-a4b-uncensored-p` (Gemma 4 26B A4B Uncensored). The live catalog,
not the model's name, determines whether a model can be selected for E2EE.

## Account and activation

1. Open **Settings → AI assistant → Provider → Venice AI · E2EE**.
2. Open the Venice account/API settings in the external browser, sign in there
   and create an Inference Only API key. Iris does not collect the account password. Add the key
   in Iris; it is encrypted with Android Keystore and is not saved in Activity
   instance state, logs, prompts or exports.
3. Confirm Venice usage/billing consent. The existing global online-AI switch
   and consent must also be enabled before conversation requests are allowed.
4. Select an E2EE model, then **Verify connection and enclave**. This sends no
   question. Rust verifies fresh Intel TDX evidence locally, including Intel's
   production certificate chain, quote signature, revocation data, TCB status,
   non-debug mode, the encryption key binding and the client nonce binding.
5. Compare the displayed measurements/fingerprint with an independently trusted
   runtime publication or administrator before approving it. Iris pins the
   approved identity for this model; changes stop chat before a prompt is sent.

Approval establishes trust in the measured software. Hardware verification does
not prove that this software is audited or that it runs particular model weights.
There is no invented built-in measurement allowlist or automatic first-use
approval. NVIDIA GPU attestation is additionally checked by Venice, rather than
independently verified on the phone. These limits are disclosed in the settings.

The fingerprint is SHA-256 of these UTF-8 strings joined with newlines, without a
trailing newline: `iris-venice-runtime-v1`, model ID, lowercase hex MRTD, lowercase
hex RTMR0, RTMR1, RTMR2, RTMR3. The raw verified measurements are also displayed.

## Implementation and failures

The core submodule provides `iris-cloud`, exported through UniFFI's
`VeniceConnection`. All cryptography, attestation policy, encrypted request
construction, stream framing and reply signature authentication run in Rust.
Android retains its existing OkHttp TLS stack, cancellable IO and Keystore.
Only requests to `https://api.venice.ai/api/v1` receive the API key. Public Intel
collateral comes from `https://pccs.phala.network` without credentials. Redirects
are disabled and response reads are capped at 8 MiB.

System text, user text and assistant history are all encrypted. There is no
plaintext/provider fallback, web search, attachment upload or plaintext function
definition. The existing text planner protocol is interpreted only after the
reply has been authenticated; the usual local tool checks and confirmations
still apply. No unauthenticated partial answer is shown.

The Rust client deliberately rejects unsupported quote layouts, stale collateral,
non-`UpToDate` TCB status, unbound nonces, changed runtimes, mixed/truncated SSE,
plaintext deltas, unsupported signatures and signatures not bound to this
request/ciphertext. Unknown provider signature serialization requires a reviewed
protocol update. It is never silently accepted to make a chat succeed.

Disabling consent, changing provider/model/key, or revoking runtime trust cancels
active Venice calls. A final authorization check also discards a reply if the
settings changed while it was in flight. API keys are short-lived JVM strings
while used; neither Android nor Rust can promise erasure of all managed-runtime
copies. Rust uses zeroizing secret/key buffers and AES key schedules.

## Models without E2EE (private and anonymized)

The model list shows Venice's whole live text catalog in three groups, read by the Rust core
(`VeniceConnection.catalog`, `GET /api/v1/models?type=text`):

- **E2EE**: encrypted on the phone, attested runtime, as described above. Slower, because every
  request attests the runtime and fetches a reply signature.
- **Private**: plaintext over TLS to Venice's own inference, which by Venice's account keeps no
  prompts. One request, no attestation, so much faster. Example: `qwen-4-35b-a3b`.
- **Anonymized**: plaintext over TLS; Venice forwards it without the account identity to the
  model's maker (Anthropic, Google, OpenAI, ...), who can read and may keep it. Offered only after
  **Offer anonymized models** is switched on; with it off, a chosen anonymized model sends nothing.

The catalog's capability flags, never the model's name, decide the group. A model id starting with
`e2ee-` is never sent as plaintext: `complete_plain` refuses it in Rust, so choosing an E2EE model
can never silently fall back to plaintext. Requests to models without E2EE are built and read in
Rust as well (`VeniceConnection.completePlain`); Android only carries the bytes with the same key
handling, origin pinning, redirect ban, size limits and cancellation as the E2EE path. Venice's own
system prompt and web search stay off.

**Thinking.** One setting for the assistant, whichever model is chosen: *Automatic*, *Off* (the default and the
fastest, sent as `reasoning: {"enabled": false}` plus `venice_parameters.disable_thinking`), and the levels the
catalog lists for the model (`reasoningEffortOptions`, sent as `reasoning: {"effort": "<level>"}`) or, for a model
without levels, *On* (the request says nothing and the model does as it does by itself). Automatic thinks only about
hard requests: at the lowest level the model lists, or as with *On*. `qwen-4-35b-a3b` lists no levels
(`supportsReasoningEffort: false`). A model that cannot think has no such setting and is sent nothing about it. A
level that a newly chosen model does not have, or that leaves the catalog, turns to *Off* at once, and the page says
so. The core decides the level (core `docs/AI_INTEGRATION.md`, "Thinking"); the app passes on what the catalog says.
Thinking text is never shown or spoken. Opening the AI settings reads the catalog once more (no prompt, nothing billed) and updates the saved levels and privacy of the chosen models, so levels Venice adds later appear without choosing the model again.

**Research.** With Venice as the research AI, a model of its own without E2EE can be chosen (for
example a larger one with a high thinking level), with its own thinking setting (*Model default*, *Off* or a level). Without a model of its own, research uses the
assistant's model and its setting; a question for research counts as hard. An E2EE research
model is the assistant's model with its approved runtime.

## Development checks

The Android PR pins the core submodule to its companion core feature commit;
merge/review the companion `iris-core` PR as well. Never replace that gitlink with
an unrelated core branch just because it has a newer name.

```
source /workspace/tooling/activate.sh   # in the prepared Codex environment
./gradlew :app:testStableDebugUnitTest -Piris.abis=arm64-v8a
./gradlew :app:assembleStablePerf -Piris.abis=arm64-v8a
```

`VeniceProviderTest` exercises the generated Rust boundary and credential origin
restrictions without a live API key. `cd core && cargo test -p iris-cloud --locked`
also runs independent crypto vectors, Intel quote verification and negative
protocol tests. A live end-to-end check still requires a Venice account with
model access, approved runtime measurements, compatible provider wire formats
and network access. Offline tests do not establish live compatibility or an
independent security audit.

See [the core protocol and trust model](../core/docs/VENICE_E2EE.md) and
[Venice's official E2EE documentation](https://docs.venice.ai/guides/features/tee-e2ee-models).
