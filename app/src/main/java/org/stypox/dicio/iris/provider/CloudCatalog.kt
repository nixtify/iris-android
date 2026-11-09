package org.stypox.dicio.iris.provider

/** Remote backend metadata adapted from Kai, Apache-2.0, a055ad416a41. See NOTICE.md. No local engines. */
enum class Wire { OPENAI, ANTHROPIC, GEMINI }
data class CloudService(val id: CloudProviderId, val slug: String, val chat: String, val models: String?, val wire: Wire, val keyRequired: Boolean, val defaults: List<String>, val keyUrl: String)
object CloudCatalog {
    val services = listOf(
        CloudService(CloudProviderId.FREE, "free", "https://api.kai9000.com/chat/completions", null, Wire.OPENAI, false, listOf("fast","expert"), ""),
        CloudService(CloudProviderId.ATLAS_CLOUD, "atlascloud", "https://api.atlascloud.ai/v1/chat/completions", "https://api.atlascloud.ai/v1/models", Wire.OPENAI, true, listOf(), "https://www.atlascloud.ai/console/api-keys"),
        CloudService(CloudProviderId.GROQ, "groqcloud", "https://api.groq.com/openai/v1/chat/completions", "https://api.groq.com/openai/v1/models", Wire.OPENAI, true, listOf(), "https://console.groq.com/keys"),
        CloudService(CloudProviderId.XAI, "xai", "https://api.x.ai/v1/chat/completions", "https://api.x.ai/v1/models", Wire.OPENAI, true, listOf(), "https://console.x.ai"),
        CloudService(CloudProviderId.REQUESTY, "requesty", "https://router.requesty.ai/v1/chat/completions", "https://router.requesty.ai/v1/models", Wire.OPENAI, true, listOf(), "https://app.requesty.ai/api-keys"),
        CloudService(CloudProviderId.NVIDIA, "nvidia", "https://integrate.api.nvidia.com/v1/chat/completions", "https://integrate.api.nvidia.com/v1/models", Wire.OPENAI, true, listOf(), "https://build.nvidia.com/settings/api-keys"),
        CloudService(CloudProviderId.GEMINI, "gemini", "https://generativelanguage.googleapis.com/v1beta/models/", "https://generativelanguage.googleapis.com/v1beta/models", Wire.GEMINI, true, listOf(), "https://aistudio.google.com/apikey"),
        CloudService(CloudProviderId.ANTHROPIC, "anthropic", "https://api.anthropic.com/v1/messages", "https://api.anthropic.com/v1/models", Wire.ANTHROPIC, true, listOf(), "https://console.anthropic.com/settings/keys"),
        CloudService(CloudProviderId.OPEN_AI, "openai", "https://api.openai.com/v1/chat/completions", "https://api.openai.com/v1/models", Wire.OPENAI, true, listOf(), "https://platform.openai.com/api-keys"),
        CloudService(CloudProviderId.DEEP_SEEK, "deepseek", "https://api.deepseek.com/chat/completions", "https://api.deepseek.com/models", Wire.OPENAI, true, listOf(), "https://platform.deepseek.com/api_keys"),
        CloudService(CloudProviderId.MISTRAL, "mistral", "https://api.mistral.ai/v1/chat/completions", "https://api.mistral.ai/v1/models", Wire.OPENAI, true, listOf(), "https://console.mistral.ai/api-keys"),
        CloudService(CloudProviderId.CEREBRAS, "cerebras", "https://api.cerebras.ai/v1/chat/completions", "https://api.cerebras.ai/v1/models", Wire.OPENAI, true, listOf(), "https://cloud.cerebras.ai/"),
        CloudService(CloudProviderId.OLLAMA_CLOUD, "ollamacloud", "https://ollama.com/v1/chat/completions", "https://ollama.com/v1/models", Wire.OPENAI, true, listOf(), "https://ollama.com/settings/keys"),
        CloudService(CloudProviderId.LONG_CAT, "longcat", "https://api.longcat.chat/openai/v1/chat/completions", "https://api.longcat.chat/openai/v1/models", Wire.OPENAI, true, listOf("LongCat-Flash-Chat","LongCat-Flash-Thinking","LongCat-Flash-Thinking-2601","LongCat-Flash-Lite","LongCat-Flash-Omni-2603"), "https://longcat.chat/platform"),
        CloudService(CloudProviderId.TOGETHER, "together", "https://api.together.xyz/v1/chat/completions", "https://api.together.xyz/v1/models", Wire.OPENAI, true, listOf(), "https://api.together.ai/settings/api-keys"),
        CloudService(CloudProviderId.HUGGING_FACE, "huggingface", "https://router.huggingface.co/v1/chat/completions", "https://router.huggingface.co/v1/models", Wire.OPENAI, true, listOf(), "https://huggingface.co/settings/tokens"),
        CloudService(CloudProviderId.VENICE, "venice", "https://api.venice.ai/api/v1/chat/completions", "https://api.venice.ai/api/v1/models", Wire.OPENAI, true, listOf(), "https://venice.ai/settings/api"),
        CloudService(CloudProviderId.MOONSHOT, "moonshot", "https://api.moonshot.cn/v1/chat/completions", "https://api.moonshot.cn/v1/models", Wire.OPENAI, true, listOf(), "https://platform.moonshot.cn/console/api-keys"),
        CloudService(CloudProviderId.ZAI, "zai", "https://api.z.ai/api/paas/v4/chat/completions", "https://api.z.ai/api/paas/v4/models", Wire.OPENAI, true, listOf(), "https://z.ai/manage-apikey/apikey-list"),
        CloudService(CloudProviderId.ZAI_CODING_PLAN, "zai-coding-plan", "https://api.z.ai/api/coding/paas/v4/chat/completions", "https://api.z.ai/api/coding/paas/v4/models", Wire.OPENAI, true, listOf(), "https://z.ai/manage-apikey/apikey-list"),
        CloudService(CloudProviderId.MINIMAX, "minimax", "https://api.minimax.io/v1/chat/completions", "https://api.minimax.io/v1/models", Wire.OPENAI, true, listOf(), "https://platform.minimax.io"),
        CloudService(CloudProviderId.AI_HUB_MIX, "aihubmix", "https://aihubmix.com/v1/chat/completions", "https://aihubmix.com/v1/models", Wire.OPENAI, true, listOf(), "https://aihubmix.com/token"),
        CloudService(CloudProviderId.DEEP_INFRA, "deepinfra", "https://api.deepinfra.com/v1/openai/chat/completions", "https://api.deepinfra.com/v1/openai/models", Wire.OPENAI, true, listOf(), "https://deepinfra.com/dash/api_keys"),
        CloudService(CloudProviderId.FIREWORKS_AI, "fireworksai", "https://api.fireworks.ai/inference/v1/chat/completions", "https://api.fireworks.ai/inference/v1/models", Wire.OPENAI, true, listOf(), "https://app.fireworks.ai/settings/users/api-keys"),
        CloudService(CloudProviderId.OPEN_CODE, "opencode", "https://opencode.ai/zen/v1/chat/completions", "https://opencode.ai/zen/v1/models", Wire.OPENAI, true, listOf(), "https://opencode.ai/docs/zen/"),
        CloudService(CloudProviderId.PUBLIC_AI, "publicai", "https://api.publicai.co/v1/chat/completions", "https://api.publicai.co/v1/models", Wire.OPENAI, true, listOf(), "https://platform.publicai.co"),
        CloudService(CloudProviderId.AIHORDE, "aihorde", "https://oai.aihorde.net/v1/chat/completions", "https://oai.aihorde.net/v1/models", Wire.OPENAI, true, listOf(), "https://aihorde.net/register"),
        CloudService(CloudProviderId.ONE_MIN_AI, "1minai", "https://api.1min.ai/openai/v1/chat/completions", "https://api.1min.ai/openai/v1/models", Wire.OPENAI, true, listOf(), "https://app.1min.ai"),
        CloudService(CloudProviderId.PERPLEXITY, "perplexity", "https://api.perplexity.ai/chat/completions", null, Wire.OPENAI, true, listOf("sonar","sonar-pro","sonar-reasoning-pro","sonar-deep-research"), "https://console.perplexity.ai"),
    )
    fun find(id: CloudProviderId) = services.firstOrNull { it.id == id }
}
