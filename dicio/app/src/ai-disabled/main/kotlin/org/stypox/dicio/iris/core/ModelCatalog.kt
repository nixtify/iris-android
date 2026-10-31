package org.stypox.dicio.iris.core

import org.stypox.dicio.iris.agent.ChatTemplate

/** Which on-device runtime loads the file. */
enum class Runtime { LITERT_LM, MEDIAPIPE }

/** A downloadable on-device language model (MediaPipe/LiteRT `.task` bundle). */
data class CatalogModel(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String,
    val template: ChatTemplate,
    val maxTokens: Int,
    val runtime: Runtime,
    val tested: String,
)

object ModelCatalog {
    // Sizes and SHA-256 were read from the Hugging Face LFS metadata of the files; the download is
    // verified against them. No account is needed for these repositories.
    val GEMMA4_E2B = CatalogModel(
        id = "gemma4-e2b",
        name = "Gemma 4 E2B (Standard)",
        description = "Googles neues kleines Modell mit eingebautem Tool-Calling und gutem Deutsch. Empfohlen: genauer als Qwen und auf der Test-CPU sogar schneller.",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        fileName = "gemma-4-E2B-it.litertlm",
        sizeBytes = 2_588_147_712L,
        sha256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
        license = "Apache-2.0",
        template = ChatTemplate.GEMMA,
        maxTokens = 4096,
        runtime = Runtime.LITERT_LM,
        tested = "Auf x86-CPU mit der LiteRT-LM-Bibliothek getestet (19/20 Tool-Aufgaben). Auf dem Pixel noch nicht gemessen.",
    )
    val GEMMA4_E4B = CatalogModel(
        id = "gemma4-e4b",
        name = "Gemma 4 E4B (größer)",
        description = "Größere Variante derselben Familie. Klügere Antworten, braucht mehr Speicher und Zeit.",
        url = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        fileName = "gemma-4-E4B-it.litertlm",
        sizeBytes = 3_659_530_240L,
        sha256 = "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0",
        license = "Apache-2.0",
        template = ChatTemplate.GEMMA,
        maxTokens = 4096,
        runtime = Runtime.LITERT_LM,
        tested = "Nicht getestet (gleiche Laufzeit wie E2B).",
    )
    val QWEN_1_5B = CatalogModel(
        id = "qwen2.5-1.5b-q8",
        name = "Qwen2.5 1.5B Instruct (leicht)",
        description = "Kleiner und älter. Antwortet schlechter auf Deutsch und braucht Korrekturen, taugt als Notlösung für wenig Speicher.",
        url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
        fileName = "Qwen2.5-1.5B-Instruct_q8_ekv4096.task",
        sizeBytes = 1_598_556_720L,
        sha256 = "82968d0a6c3872cf016fdbcfc591571605f4c7fd2b0f64d2533df502cc6596b3",
        license = "Apache-2.0",
        template = ChatTemplate.CHATML,
        maxTokens = 4096,
        runtime = Runtime.MEDIAPIPE,
        tested = "Auf x86-CPU mit dem Original-Modell getestet (16/20 direkt, 20/20 mit Korrekturversuch). Auf dem Pixel noch nicht gemessen.",
    )
    val DEFAULT = GEMMA4_E2B
    val ALL = listOf(GEMMA4_E2B, GEMMA4_E4B, QWEN_1_5B)
    fun byId(id: String) = ALL.firstOrNull { it.id == id }
}
