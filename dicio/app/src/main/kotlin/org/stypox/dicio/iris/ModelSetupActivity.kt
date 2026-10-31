package org.stypox.dicio.iris

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/** SAF imports require no storage permission. No provider or model is downloaded implicitly. */
class ModelSetupActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        status = TextView(this)
        layout.addView(TextView(this).apply {
            text = "Iris – lokale KI\n\nImportiere ein MediaPipe-kompatibles LLM (.task oder .bin), beispielsweise Gemma 3 1B in passender MediaPipe-Konvertierung. GGUF funktioniert mit dieser Laufzeit nicht. Modelllizenz und Download beim jeweiligen Anbieter prüfen.\n\nGPU ist voreingestellt. Auf dem Pixel 9 wird keine NPU-Nutzung behauptet. Ändere auf CPU nur, wenn das gewählte Modell mit GPU nicht startet.\n\nDas Mikrofon wird in Dicio angefragt. Mediensteuerung benötigt den dort erklärten Benachrichtigungszugriff. Wecker werden der installierten Uhr-App übergeben."
        })
        layout.addView(CheckBox(this).apply {
            text = "GPU verwenden"
            isChecked = LocalRouter.preferences(this@ModelSetupActivity).getBoolean("gpu", true)
            setOnCheckedChangeListener { _, checked -> LocalRouter.preferences(this@ModelSetupActivity).edit().putBoolean("gpu", checked).apply() }
        })
        layout.addView(Button(this).apply {
            text = "Lokales Sprachmodell importieren"
            setOnClickListener { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 1) }
        })
        layout.addView(Button(this).apply { text = "Marmalade STT: Modelle und Einrichtung"; setOnClickListener { startActivity(Intent(this@ModelSetupActivity, app.marmalade.stt.MainActivity::class.java)) } })
        layout.addView(Button(this).apply { text = "Marmalade TTS: Stimmen und Einrichtung"; setOnClickListener { startActivity(Intent(this@ModelSetupActivity, app.marmalade.tts.MainActivity::class.java)) } })
        layout.addView(status)
        layout.addView(Button(this).apply { text = "Assistent starten"; setOnClickListener { startActivity(Intent(this@ModelSetupActivity, org.stypox.dicio.MainActivity::class.java)) } })
        setContentView(layout)
        showStatus()
    }
    private fun showStatus() { status.text = if (LocalRouter.model(this).isFile) "Modell vorhanden: ${LocalRouter.model(this).length() / 1048576} MiB" else "Noch kein Sprachmodell importiert." }
    @Deprecated("Legacy Activity result supported on all target devices")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request != 1 || result != RESULT_OK) return
        val uri = data?.data ?: return
        status.text = "Modell wird importiert …"
        Thread {
            val temporary = File(filesDir, "iris-model-import.tmp")
            val message = try {
                contentResolver.openInputStream(uri).use { source ->
                    requireNotNull(source)
                    temporary.outputStream().use { sink -> source.copyTo(sink) }
                }
                require(temporary.length() > 1024) { "Datei ist zu klein" }
                check(temporary.renameTo(LocalRouter.model(this))) { "Modell konnte nicht gespeichert werden" }
                "Modell importiert. Beim ersten KI-Befehl wird es geladen."
            } catch (e: Exception) { temporary.delete(); "Import fehlgeschlagen: ${e.message}" }
            runOnUiThread { status.text = message }
        }.start()
    }
}
