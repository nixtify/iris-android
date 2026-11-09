package org.stypox.dicio.iris.lumo

/** Desired preferences, not a claim that Proton has applied or granted them. */
data class LumoChoice(val model: String, val response: String) {
    init { require(model in LumoOptions.models && response in LumoOptions.responses) }
}
object LumoOptions {
    val models = listOf("lumo-lite", "lumo-max", "apertus-15", "lumo-preview")
    val selectableModels = models.filterNot { it == "lumo-preview" }
    val responses = listOf("fast", "thinking")
    val presets = listOf(LumoChoice("lumo-lite", "fast"), LumoChoice("apertus-15", "fast"), LumoChoice("lumo-max", "thinking"))
    fun confirmed(model:String,response:String,pageReady:Boolean,state:LumoWebState):Boolean =
        model in models && response in responses && pageReady && state.confirms("model",model) && state.confirms("response",response)
    fun preset(model: String, response: String): Int = presets.indexOfFirst { it.model == model && it.response == response }
}
