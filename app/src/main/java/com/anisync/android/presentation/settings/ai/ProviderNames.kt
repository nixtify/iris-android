package com.anisync.android.presentation.settings.ai

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import org.stypox.dicio.iris.provider.CloudProviderId

@Composable fun providerName(p: CloudProviderId): String = stringResource(when(p) {
    CloudProviderId.LUMO -> R.string.ai_provider_lumo
    CloudProviderId.OPENROUTER -> R.string.ai_provider_openrouter
    CloudProviderId.CUSTOM -> R.string.ai_provider_custom
        CloudProviderId.FREE -> R.string.cloud_brand_free
        CloudProviderId.ATLAS_CLOUD -> R.string.cloud_brand_atlascloud
        CloudProviderId.GROQ -> R.string.cloud_brand_groqcloud
        CloudProviderId.XAI -> R.string.cloud_brand_xai
        CloudProviderId.REQUESTY -> R.string.cloud_brand_requesty
        CloudProviderId.NVIDIA -> R.string.cloud_brand_nvidia
        CloudProviderId.GEMINI -> R.string.cloud_brand_gemini
        CloudProviderId.ANTHROPIC -> R.string.cloud_brand_anthropic
        CloudProviderId.OPEN_AI -> R.string.cloud_brand_openai
        CloudProviderId.DEEP_SEEK -> R.string.cloud_brand_deepseek
        CloudProviderId.MISTRAL -> R.string.cloud_brand_mistral
        CloudProviderId.CEREBRAS -> R.string.cloud_brand_cerebras
        CloudProviderId.OLLAMA_CLOUD -> R.string.cloud_brand_ollamacloud
        CloudProviderId.LONG_CAT -> R.string.cloud_brand_longcat
        CloudProviderId.TOGETHER -> R.string.cloud_brand_together
        CloudProviderId.HUGGING_FACE -> R.string.cloud_brand_huggingface
        CloudProviderId.VENICE -> R.string.cloud_brand_venice
        CloudProviderId.MOONSHOT -> R.string.cloud_brand_moonshot
        CloudProviderId.ZAI -> R.string.cloud_brand_zai
        CloudProviderId.ZAI_CODING_PLAN -> R.string.cloud_brand_zai_coding_plan
        CloudProviderId.MINIMAX -> R.string.cloud_brand_minimax
        CloudProviderId.AI_HUB_MIX -> R.string.cloud_brand_aihubmix
        CloudProviderId.DEEP_INFRA -> R.string.cloud_brand_deepinfra
        CloudProviderId.FIREWORKS_AI -> R.string.cloud_brand_fireworksai
        CloudProviderId.OPEN_CODE -> R.string.cloud_brand_opencode
        CloudProviderId.PUBLIC_AI -> R.string.cloud_brand_publicai
        CloudProviderId.AIHORDE -> R.string.cloud_brand_aihorde
        CloudProviderId.ONE_MIN_AI -> R.string.cloud_brand_1minai
        CloudProviderId.PERPLEXITY -> R.string.cloud_brand_perplexity
})
