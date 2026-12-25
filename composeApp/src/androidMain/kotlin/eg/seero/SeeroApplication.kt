package eg.seero

import android.app.Application
import android.content.res.Resources
import eg.seero.core.localization.AppLanguageResources

/**
 * What `:androidApp`'s Application extends: its resources are in the app language, not the phone's, which is what keeps
 * the app language through a light/dark switch or any other configuration change ([AppLanguageResources], PX-M1).
 */
abstract class SeeroApplication : Application() {
    private val languageResources = AppLanguageResources(this)

    override fun getResources(): Resources = languageResources.localized(super.getResources())
}
