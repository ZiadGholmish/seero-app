package eg.seero

/** The process entry point: hands this flavor's BuildConfig to the shared module's [startApp]. */
class EgApplication : SeeroApplication() {
    override fun onCreate() {
        super.onCreate()
        startApp(
            baseUrl = BuildConfig.BASE_URL,
            isDebug = BuildConfig.DEBUG,
            appVersion = BuildConfig.VERSION_NAME,
            appLinkHost = BuildConfig.APP_LINK_HOST,
            appLinkAllowsHttp = BuildConfig.APP_LINK_ALLOWS_HTTP,
            googleServerClientId = BuildConfig.GOOGLE_SERVER_CLIENT_ID,
            allowFakeSignIn = BuildConfig.ALLOW_FAKE_SIGN_IN,
            pushChannelId = getString(R.string.push_channel_id),
            pushChannelName = getString(R.string.push_channel_name),
            pushSmallIcon = R.drawable.ic_stat_seero,
            holdReminderReceiver = HoldReminderReceiver::class.java,
            paymentReturnUrl = BuildConfig.PAYMENT_RETURN_URL,
        )
    }
}
