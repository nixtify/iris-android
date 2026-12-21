package app.iris.skills

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** This context with its text resources in [locale]: Iris answers in the language the user spoke, which need not be the phone's. */
internal fun Context.localized(locale: Locale): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
