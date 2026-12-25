package eg.seero.core.localization

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/**
 * The application's resources in the app language, so that Android itself keeps the JVM default locale there (PX-M1).
 *
 * compose-resources, and every platform formatter, read the JVM default. Android puts that default back on every
 * configuration update of the process (`ConfigurationController.updateLocaleListFromAppContext`), to the locale of the
 * *application's* resources: the phone's language, unless those say otherwise. Setting the default from a composition
 * alone therefore lasts only until the next light/dark switch, and nothing in the composition is sure to run after it: an
 * activity that handles the change itself, with its night mode pinned by AppCompat, sees no change at all, the update may
 * come after the recomposition, and some updates reach no `onConfigurationChanged`. With the application's resources in
 * the app language, the value Android puts back is the right one, whatever the order.
 *
 * The [Application][android.app.Application] returns [localized] from its `getResources`. Until a language has been
 * composed ([LocalAppLocale]) that is the phone's, as before.
 */
class AppLanguageResources(
    private val application: ContextWrapper,
) {
    private var context: Context? = null
    private var contextLocale: Locale? = null

    /** [base] (the application's own resources) in the app language; [base] itself while no language is applied. */
    @Synchronized
    fun localized(base: Resources): Resources {
        val locale = applied ?: return base
        if (locale != contextLocale) {
            // Overrides the locale (and its layout direction) only: Android merges every other change (night mode, density,
            // size) into these resources as it does into the application's own. fontScale: 0 is "not overridden", and
            // the constructor sets 1 on Android 7.
            val override = Configuration().apply { fontScale = 0f }.apply { setLocale(locale) }
            context = application.baseContext.createConfigurationContext(override)
            contextLocale = locale
        }
        return context?.resources ?: base
    }

    internal companion object {
        /** The app language as a locale, once composed. Read off the main thread too (any `getResources` call). */
        @Volatile
        private var applied: Locale? = null

        /** Makes [locale] the JVM default, now and after every configuration update. */
        fun apply(locale: Locale) {
            applied = locale
            Locale.setDefault(locale)
        }
    }
}
