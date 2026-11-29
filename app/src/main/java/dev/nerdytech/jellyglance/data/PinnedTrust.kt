package dev.nerdytech.jellyglance.data

import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * "Allow self-signed certificates", done safely: certificates a normal CA vouches for are
 * checked as usual. Otherwise the server's certificate is remembered the first time (its public
 * key's SHA-256), and from then on only that certificate is accepted. A different one is refused,
 * so someone in the middle can't swap theirs in. Turning the setting off and on forgets it.
 */
class PinnedTrust(initialPin: String, private val onFirstSeen: (String) -> Unit) : X509TrustManager, HostnameVerifier {
    @Volatile var pin: String = initialPin
        private set

    private val system: X509TrustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }.trustManagers.filterIsInstance<X509TrustManager>().first()

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = system.checkClientTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("No server certificate")
        try {
            system.checkServerTrusted(chain, authType)
            return
        } catch (_: CertificateException) {
            // Not CA-signed: fall through to the remembered certificate.
        }
        leaf.checkValidity()
        val seen = fingerprint(leaf)
        synchronized(this) {
            when {
                pin.isBlank() -> { pin = seen; onFirstSeen(seen) }
                pin != seen -> throw CertificateException(CHANGED)
            }
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers

    /** Normal hostname rules, or the exact certificate remembered for this server (self-signed ones often name an IP or "localhost"). */
    override fun verify(hostname: String?, session: SSLSession?): Boolean {
        if (HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)) return true
        val leaf = runCatching { session?.peerCertificates?.firstOrNull() as? X509Certificate }.getOrNull() ?: return false
        val p = pin
        return p.isNotBlank() && fingerprint(leaf) == p
    }

    val socketFactory: SSLSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(this@PinnedTrust), SecureRandom()) }.socketFactory
    }

    companion object {
        /** Marker in the error, so the app can explain a changed certificate. */
        const val CHANGED = "JellyGlance: server certificate changed"

        fun fingerprint(cert: X509Certificate): String =
            Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded), Base64.NO_WRAP)

        private var store: SettingsStore? = null
        /** One trust per server and pin. A not-yet-pinned one is shared too, so once any connection
         *  has seen the certificate, every later one (until a reset) must match it. */
        private val cache = HashMap<String, PinnedTrust>()

        fun install(settings: SettingsStore) { store = settings }

        /** The server changed or the option was switched: forget every learned certificate. */
        @Synchronized
        fun forget() = cache.clear()

        /** Saves a learned certificate only while the settings still point at that server with the option on. */
        private fun save(base: String, seen: String) {
            store?.update { now ->
                if (now.baseUrl.trim().trimEnd('/') == base && now.insecure && now.certPin.isBlank()) now.copy(certPin = seen) else now
            }
        }

        /**
         * The trust for these settings. A "Test connection" against an address that isn't saved
         * yet learns its certificate in memory only; it is saved once that address is.
         */
        fun forSettings(s: AppSettings): PinnedTrust {
            val base = s.baseUrl.trim().trimEnd('/')
            val trust = synchronized(this) {
                cache.getOrPut(base + "|" + s.certPin) {
                    if (s.certPin.isNotBlank()) PinnedTrust(s.certPin) {}
                    else PinnedTrust("") { seen -> save(base, seen) }
                }
            }
            // Learned during an unsaved test, now in use for the saved server: remember it.
            // Outside the lock, as saving goes through the settings store.
            if (s.certPin.isBlank() && trust.pin.isNotBlank()) save(base, trust.pin)
            return trust
        }
    }
}
