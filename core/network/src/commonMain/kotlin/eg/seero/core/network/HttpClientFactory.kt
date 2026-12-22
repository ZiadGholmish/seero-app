package eg.seero.core.network

import co.touchlab.kermit.Logger
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.InstallSecretStore
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.BearerSource
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.auth.HttpSessionRemote
import eg.seero.core.network.auth.asBearer
import eg.seero.core.network.auth.seeroAuth
import eg.seero.core.network.version.AppVersionHeaders
import eg.seero.core.network.version.StoreVersion
import eg.seero.core.network.version.UpgradeRequiredSignal
import eg.seero.core.network.version.appPlatform
import eg.seero.core.network.version.upgradeRequiredObserver
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Builds the one [HttpClient] the app uses.
 *
 * No engine is named: Ktor picks the engine from the classpath, which is OkHttp
 * in `androidMain` and Darwin in `iosMain` of the app module. Keeping the engine
 * out of here is what lets `core:network` stay platform-agnostic.
 */
internal object HttpClientFactory {
    /**
     * `ignoreUnknownKeys` is on because the contract serves two clients: the web
     * client can gain a field without this app shipping a release to tolerate it.
     */
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
        }

    /**
     * The app's client, signed in through [session] (bearer token, refresh, `X-Device-Id`). The session
     * reaches the server through its own lazy link to this client (see `networkModule`), so sign-out and
     * refresh never depend on whether this client has been built yet (M3-M0 review #1).
     */
    fun create(
        config: ApiConfig,
        languageTagProvider: LanguageTagProvider,
        session: AuthSession,
        deviceIds: DeviceIdSource,
        installSecrets: InstallSecretStore?,
        upgrades: UpgradeRequiredSignal?,
    ): HttpClient = HttpClient { configure(config, languageTagProvider, session.asBearer(), deviceIds, installSecrets, upgrades) }

    fun create(
        engine: HttpClientEngine,
        config: ApiConfig,
        languageTagProvider: LanguageTagProvider,
        session: AuthSession?,
        deviceIds: DeviceIdSource?,
        installSecrets: InstallSecretStore? = null,
        upgrades: UpgradeRequiredSignal? = null,
    ): HttpClient =
        HttpClient(engine) { configure(config, languageTagProvider, session?.asBearer(), deviceIds, installSecrets, upgrades) }
            // Tests build the client directly; it is the session's way to the server then.
            .also { client -> session?.remote = HttpSessionRemote { client } }

    /**
     * Host mode's client (M5-M1): its bearer is whichever sign-in host mode is on ([HostSession]: the host's own password
     * sign-in, else the traveller's when it carries `HOST`, MGH-M1). No install secret: no host route takes one. On
     * [engine] when given (a test's MockEngine), else the platform's. The host session's way to the server is set by the
     * caller (the Koin module, [hostApiHttpClient]).
     */
    internal fun createHost(
        engine: HttpClientEngine?,
        config: ApiConfig,
        languageTagProvider: LanguageTagProvider,
        session: HostSession,
        deviceIds: DeviceIdSource?,
        upgrades: UpgradeRequiredSignal? = null,
    ): HttpClient {
        val setup: HttpClientConfig<*>.() -> Unit = {
            configure(config, languageTagProvider, session.bearer, deviceIds, installSecrets = null, upgrades)
        }
        return if (engine == null) HttpClient(setup) else HttpClient(engine, setup)
    }

    private fun HttpClientConfig<*>.configure(
        config: ApiConfig,
        languageTagProvider: LanguageTagProvider,
        session: BearerSource?,
        deviceIds: DeviceIdSource?,
        installSecrets: InstallSecretStore?,
        upgrades: UpgradeRequiredSignal?,
    ) {
        expectSuccess = false
        platformHttp()

        // A 426 on any call reaches the app's update gate (MU-B1), whichever client and screen made it.
        if (upgrades != null) install(upgradeRequiredObserver(upgrades, json))
        // Read once: the build's version does not change while the process runs.
        val version = StoreVersion.parse(config.appVersion)

        // Signed-in requests (M3-M0). Without a session (most ApiService tests) requests go anonymous.
        if (session != null) install(seeroAuth(session, deviceIds ?: DeviceIdSource { error("no device id source") }, installSecrets))

        install(ContentNegotiation) {
            json(json)
        }

        install(HttpTimeout) {
            requestTimeoutMillis = NetworkConstants.REQUEST_TIMEOUT_MILLIS
            connectTimeoutMillis = NetworkConstants.CONNECT_TIMEOUT_MILLIS
        }

        if (config.isDebug) {
            install(Logging) {
                level = LogLevel.INFO
                logger =
                    object : io.ktor.client.plugins.logging.Logger {
                        override fun log(message: String) {
                            Logger.withTag("http").d(message)
                        }
                    }
            }
        }

        defaultRequest {
            url(config.baseUrl)
            contentType(ContentType.Application.Json)
            header(
                NetworkConstants.HEADER_ACCEPT_LANGUAGE,
                languageTagProvider.currentLanguageTag(),
            )
            // Both or neither (MU-B1): the server gates a call only on the pair, and a version it cannot read is not sent.
            if (version != null) {
                header(AppVersionHeaders.PLATFORM, appPlatform)
                header(AppVersionHeaders.VERSION, version.toString())
            }
        }
    }
}

/**
 * The app's real client (contract JSON settings, base URL, `Accept-Language`) on a given engine.
 *
 * For feature tests: an ApiService test runs against a Ktor `MockEngine` through this, so it decodes
 * with exactly the production `Json` (unknown keys ignored, absent nulls allowed) and sends the
 * production headers (and, given a [session], the production sign-in plugin), instead of a hand-copied configuration that could drift.
 */
fun apiHttpClient(
    engine: HttpClientEngine,
    config: ApiConfig,
    session: AuthSession? = null,
    deviceIds: DeviceIdSource? = null,
    installSecrets: InstallSecretStore? = null,
    upgrades: UpgradeRequiredSignal? = null,
    // Last, so the tests' trailing `{ "ar" }` still means the language.
    languageTagProvider: LanguageTagProvider,
): HttpClient = HttpClientFactory.create(engine, config, languageTagProvider, session, deviceIds, installSecrets, upgrades)

/**
 * Host mode's client (M5-M1) on a given engine, signed in through [session]: for feature:host-workspace's tests, as
 * [apiHttpClient] is for the traveller's. The client becomes the host session's way to the server (refresh, sign-out).
 */
fun hostApiHttpClient(
    engine: HttpClientEngine,
    config: ApiConfig,
    session: HostSession,
    upgrades: UpgradeRequiredSignal? = null,
    languageTagProvider: LanguageTagProvider,
): HttpClient =
    HttpClientFactory
        .createHost(engine, config, languageTagProvider, session, deviceIds = null, upgrades = upgrades)
        .also { client -> session.session.remote = HttpSessionRemote { client } }
