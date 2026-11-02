package app.marmalade.stt

// Iris: compatibility target for Android roles, notifications and incoming shares; no separate UI.
class MainActivity : android.app.Activity() {
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        val target = android.content.Intent().setClassName(this, "org.stypox.dicio.MainActivity")
            .putExtra("iris.route", "stt/settings")
        intent.extras?.let { target.putExtras(it) }
        target.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(target)
        finish()
    }

}
