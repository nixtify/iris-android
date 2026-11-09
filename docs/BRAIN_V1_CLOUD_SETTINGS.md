# Cloud settings on brain/v1

Base: brain/v1 at 417508dc4a4cccb7d1f7a5ebc6524a45f47cb484.
Work branch: codex/brain-v1-lumo-cloud-providers. Do not merge older Iris branches or modify main.

- Restore native Lumo model/mode presets, explicit WebView access, session controls and privacy settings.
- Adapt only Kai's remote provider metadata and wire formats (Apache-2.0), snapshot a055ad416a41911d64cc17de6cd53a494c07765d. No Kai UI, tools, agent, MCP, heartbeat, local inference or LocalAI.
- One provider selector; only that provider's settings. Separate encrypted credentials, model and consent per provider. Explicit on-demand model discovery, no cross-provider fallback.
- Preserve BrainRuntime, model assets, labels, training and local routing. Cloud remains the fallback after local interpretation. Provider proposals must not bypass the existing local validation/confirmation.
- All interface text in Android resources, translated for every existing locale. Protocol/model identifiers and provider brands are data, not translated UI prose.
- Test payloads, response handling, limits, cancellation, provider isolation, Lumo choices, locale coverage and unchanged brain inputs. Build/test the exact branch in CI. No device or live paid-provider success claims without execution.

## Implemented behavior

The selector has Lumo, OpenRouter, the existing custom compatible endpoint and29 additional
remote services from Kai (including its optional free gateway). Fixed remote endpoints use
HTTPS; Anthropic and Gemini use their own headers and payloads. Native OpenAI GPT5.6+ uses
Responses; older reasoning families use the appropriate token-limit field. Gateways retain
chat completions. Model-ID entry remains available where a provider has no listing API.
There is no automatic provider/model fallback, Kai agent or local inference.

Each provider has its own encrypted key/model and explicit consent. Historical shared consent
is migrated only to the previously selected provider. The existing cloud enable switch remains
global. Revocation removes the Lumo host and stops pending preparation; changing settings clears
stateless history and cancels HTTP requests. API keys in unsaved forms are not placed in saved
instance state. HTTP tests use synthetic interceptors, never real account keys.

Lumo supports Fast (Lite/fast), Balanced (Apertus1.5/fast), Thinking (Max/thinking), individual model
and response-mode selection, current WebView, sign-in, connection test, new chat, reload, clear
local web data and automatic guest cleanup. Choices are desired settings until the actual page
confirms them. Unsupported/account-limited choices block preparation rather than silently using
another model. Preview is recognised if chosen on Proton's page but is not offered as a native
switch because the existing bridge cannot select it. Merely opening/closing the webpage must not
overwrite an unapplied preset. Clear-web-data stays available while cloud is off and does not
enable the provider. Provider limits still apply. Local-first/cloud-first routing switches from
older architectures are deliberately not restored: brain/v1 remains authoritative.

The local Brain still decides confident commands. On fallback, a cloud action proposal must use
an allowlisted existing label, be independently recognised by that same local Brain (confidence
>=0.7), and be explicitly confirmed within5minutes before the existing skill path is entered.
Changing provider/revoking access invalidates confirmation. Existing slot readers, Android
permissions and calendar/contact confirmations continue to apply. Cloud conversation is not
proof of an Android action. Stateless APIs still receive their system rules on each request;
Lumo keeps its once-per-conversation preparation and compact subsequent inputs.

UI uses the existing AniSync SettingsGroup/SettingsItem, dialogs, surfaces and scrollable sheets;
no Kai screen is copied. The WebView uses the measured native toolbar height and system/IME
insets. Only the selected provider's settings accept input during transitions. The70 affected
UI/dialog texts live in strings_cloud.xml for all16 existing locales; source and translations
are separate Android resources suitable for Weblate. Provider brands/model IDs are not prose.

## Verification and device acceptance

Locally:90 production protocol checks passed using Kotlin CLI and the exact provider enum
extracted unchanged from the Android preferences file; no HTTP or Android execution.
`tools/check-cloud-locales.py`:70texts x16locales, placeholders, XML and uniqueness passed.
`tools/check-brain-scope.py`:88files and3local routing sections match the pinned brain/v1 base.
Full Gradle/optimized APK verification is pending CI and must not be inferred from these probes.

On the phone: choose each desired provider, grant its consent and configure your own key/model.
Load models explicitly and test conversation, then a local command and an ambiguous cloud proposal.
Verify provider switching does not reuse keys/history; revocation stops further requests. For Lumo,
try all available presets, unavailable Max, manual page selection, return without changes, sign-in
popups, keyboard/header clipping, reconnect and clear data while enabled and disabled. Compare
saved versus confirmed model/mode. Check non-English and RTL screens with large text. Live paid
provider/account behavior, Android Keystore, WebView and device speech are not verified by JVM tests.
