package eg.seero.core.network.di

import eg.seero.core.common.auth.DeviceIdRenewal
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.HostSessionStore
import eg.seero.core.common.auth.InstallSecretStore
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.push.NoPushChannel
import eg.seero.core.common.push.PushChannel
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.HttpClientFactory
import eg.seero.core.network.LanguageTagProvider
import eg.seero.core.network.auth.AccountLocaleSync
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.HostHttpClient
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.auth.HttpSessionRemote
import eg.seero.core.network.install.InstallRegistrar
import eg.seero.core.network.install.InstallSecrets
import eg.seero.core.network.version.UpgradeRequiredSignal
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import org.koin.dsl.module

/**
 * [ApiConfig] and [LanguageTagProvider] are not declared here — the app module
 * supplies both, because only it can read `BuildConfig` and the stored locale.
 */
val networkModule =
    module {
        // The device's sign-in (M3-M0). SessionStore and DeviceIdSource come from core:datastore's module.
        // Its way to the server resolves the client lazily, on the first refresh or sign-out, so a sign-out
        // before any other request (a relaunch straight onto Settings) still revokes the refresh token
        // (M3-M0 review #1). Lazy also breaks the cycle: the client's plugin needs the session.
        single {
            val scope = this
            AuthSession(store = get<SessionStore>()).also { session ->
                session.remote = HttpSessionRemote { scope.get<HttpClient>() }
            }
        }
        // The install secret over core:datastore's secure store (bound there; a graph without one keeps it in memory),
        // shared by the client and the registration so both tell a failed read from none kept (M3-M5 review #1).
        single { InstallSecrets(getOrNull<InstallSecretStore>()) }
        // A 426 from any client (MU-B1), for the app's update gate.
        single { UpgradeRequiredSignal() }
        single<HttpClient> {
            val config = get<ApiConfig>()
            val language = get<LanguageTagProvider>()
            val session = get<AuthSession>()
            val deviceIds = get<DeviceIdSource>()
            // The install secret for sign-in, holds and the guest inbox (M3-M5): the same reader as the registration's.
            val installSecrets = get<InstallSecrets>()
            // An engine bound in Koin is a test's MockEngine; the app binds none and Ktor picks the platform's.
            when (val engine = getOrNull<HttpClientEngine>()) {
                null -> HttpClientFactory.create(config, language, session, deviceIds, installSecrets, get())
                else -> HttpClientFactory.create(engine, config, language, session, deviceIds, installSecrets, get())
            }
        }
        // Host mode's sign-in and client (M5-M1): a second session over its own secure item, and a second client whose
        // bearer is the host's. Typed holders, so `get<AuthSession>()` and `get<HttpClient>()` stay the traveller's.
        // The host session reaches the server through the host client, resolved lazily as the traveller's is.
        // MGH-M1: host mode also opens on the traveller's own sign-in when it carries HOST (a guide's passwordless host
        // login), so the host session is given the traveller's to fall back on; its refreshes stay the traveller's own.
        single {
            val scope = this
            HostSession(store = get<HostSessionStore>(), account = get<AuthSession>()).also { host ->
                host.session.remote = HttpSessionRemote { scope.get<HostHttpClient>().client }
            }
        }
        single {
            // No install secret: no host route takes one (the plugin adds headers only to requests that ask).
            HostHttpClient(
                HttpClientFactory.createHost(
                    engine = getOrNull<HttpClientEngine>(),
                    config = get<ApiConfig>(),
                    languageTagProvider = get<LanguageTagProvider>(),
                    session = get<HostSession>(),
                    deviceIds = get<DeviceIdSource>(),
                    upgrades = get(),
                ),
            )
        }
        // This install's registration (`registerDevice`, M3-M5), started by the app at launch. The push channel is the
        // platform's (bound by :composeApp); a graph without one registers with no token. The client is resolved on the
        // first registration, as the session's is.
        single {
            val scope = this
            InstallRegistrar(
                clientProvider = { scope.get<HttpClient>() },
                deviceIds = get(),
                renewal = get<DeviceIdRenewal>(),
                secrets = get<InstallSecrets>(),
                push = getOrNull<PushChannel>() ?: NoPushChannel,
                session = get(),
                language = get(),
            )
        }
        // The account's language following the app's (`updateMe {locale}`, M3-M21), started by the app at launch with the
        // stored language. The client is resolved on its first request.
        single {
            val scope = this
            AccountLocaleSync(clientProvider = { scope.get<HttpClient>() }, session = get())
        }
    }
