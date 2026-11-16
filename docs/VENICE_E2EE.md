# Venice AI (encrypted text)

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
