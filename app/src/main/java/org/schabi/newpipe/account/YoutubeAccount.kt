package org.schabi.newpipe.account

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import org.schabi.newpipe.BuildConfig

/**
 * TubeTube Conta (account edition only): the signed-in YouTube session, kept as the web
 * cookies captured at login, in this app's private storage.
 *
 * Only YouTube web-client API requests ([shouldSign]) are signed with it; the video streams are
 * still requested by the app's other (anonymous) clients.
 */
object YoutubeAccount {
    private const val PREFS = "tubetube_account"
    private const val KEY_COOKIES = "cookies"
    private const val ORIGIN = "https://www.youtube.com"
    private val WEB_CLIENT = Regex("\"clientName\"\\s*:\\s*\"WEB\"")
    private val STATS_URL = Regex("^https://(s|www)\\.youtube\\.com/api/stats/")

    @Volatile
    private var cookies: Map<String, String> = emptyMap()

    @JvmStatic
    val isAvailable: Boolean get() = BuildConfig.ACCOUNT_EDITION

    @JvmStatic
    val isLoggedIn: Boolean get() = isAvailable && sapisid(cookies) != null

    @JvmStatic
    fun init(context: Context) {
        if (!isAvailable) {
            return
        }
        cookies = parseCookies(prefs(context).getString(KEY_COOKIES, null))
    }

    /** @return whether the cookies hold a signed-in session */
    fun save(context: Context, cookieHeader: String): Boolean {
        val parsed = parseCookies(cookieHeader)
        if (sapisid(parsed) == null) {
            return false
        }
        prefs(context).edit { putString(KEY_COOKIES, cookieHeader) }
        cookies = parsed
        return true
    }

    fun logout(context: Context) {
        prefs(context).edit { clear() }
        cookies = emptyMap()
    }

    /**
     * Signed-in requests: YouTube's web-client API (home, channels list, player metadata) and
     * the playback statistics that put a video in the account's history.
     *
     * Not the watch page ("next"): signed in, YouTube nests the related videos in a section the
     * extractor does not read, so every video would seem to have none (and no suggestions).
     */
    @JvmStatic
    fun shouldSign(url: String, body: ByteArray?): Boolean = isLoggedIn && (
        STATS_URL.containsMatchIn(url) ||
            isSignableEndpoint(url) &&
            body != null && WEB_CLIENT.containsMatchIn(String(body, Charsets.UTF_8))
        )

    internal fun isSignableEndpoint(url: String): Boolean = url.startsWith("$ORIGIN/youtubei/v1/") &&
        url.removePrefix("$ORIGIN/youtubei/v1/").substringBefore('?') != "next"

    /** Cookie header value of the session. */
    @JvmStatic
    fun cookieHeader(): String = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    /** Extra headers that make a web-client request count as signed in. */
    @JvmStatic
    fun authHeaders(nowSeconds: Long = System.currentTimeMillis() / 1000): Map<String, String> {
        val current = cookies
        val parts = listOfNotNull(
            sapisid(current)?.let { "SAPISIDHASH ${hash(nowSeconds, it)}" },
            current["__Secure-1PAPISID"]?.let { "SAPISID1PHASH ${hash(nowSeconds, it)}" },
            current["__Secure-3PAPISID"]?.let { "SAPISID3PHASH ${hash(nowSeconds, it)}" }
        )
        return mapOf(
            "Authorization" to parts.joinToString(" "),
            "X-Origin" to ORIGIN,
            "Origin" to ORIGIN,
            "X-Goog-AuthUser" to "0",
            "X-Youtube-Bootstrap-Logged-In" to "true"
        )
    }

    internal fun hash(nowSeconds: Long, sapisid: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$nowSeconds $sapisid $ORIGIN".toByteArray(Charsets.UTF_8))
        return nowSeconds.toString() + "_" + digest.joinToString("") { "%02x".format(it) }
    }

    internal fun parseCookies(header: String?): Map<String, String> = header.orEmpty().split(";")
        .mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim()
        }
        .toMap()

    private fun sapisid(cookies: Map<String, String>): String? = cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"]

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
