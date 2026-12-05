package org.schabi.newpipe.local.filter

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.subjects.PublishSubject
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Channels and title words the user never wants suggested, recommended or found again.
 * Kept on the device; applied to Suggestions, Recommended and search (and, for words, the feed).
 */
object ContentBlocklist {
    private const val KEY_CHANNELS = "tubetube_blocked_channels"
    const val KEY_WORDS = "tubetube_blocked_words"
    private const val SEPARATOR = "\t"

    data class Channel(val url: String, val name: String)

    /** Emits whenever the lists change, so open lists can drop what was just blocked. */
    private val changesSubject = PublishSubject.create<Unit>()
    val changes: Observable<Unit> get() = changesSubject

    @Volatile
    private var channels: Map<String, String> = emptyMap()

    @Volatile
    private var words: List<String> = emptyList()

    @Volatile
    private var loaded = false

    fun channels(context: Context): List<Channel> {
        load(context)
        return channels.map { Channel(it.key, it.value) }.sortedBy { it.name.lowercase() }
    }

    fun words(context: Context): List<String> {
        load(context)
        return words
    }

    fun blockChannel(context: Context, url: String, name: String?) {
        load(context)
        channels = channels + (url to (name?.takeIf { it.isNotBlank() } ?: url))
        save(context)
    }

    fun unblockChannels(context: Context, urls: Collection<String>) {
        load(context)
        channels = channels - urls.toSet()
        save(context)
    }

    fun setWords(context: Context, text: String) {
        prefs(context).edit { putString(KEY_WORDS, VideoFilter.parseWords(text).joinToString(", ")) }
        loaded = false
        changesSubject.onNext(Unit)
    }

    fun isBlocked(context: Context, item: InfoItem): Boolean {
        load(context)
        return when (item) {
            is StreamInfoItem -> item.uploaderUrl in channels || hasBlockedWord(item.name)
            is ChannelInfoItem -> item.url in channels
            else -> false
        }
    }

    fun hasBlockedWord(context: Context, title: String?): Boolean {
        load(context)
        return hasBlockedWord(title)
    }

    fun <T : InfoItem> filter(context: Context, items: List<T>): List<T> = items.filterNot { isBlocked(context, it) }

    private fun hasBlockedWord(title: String?): Boolean {
        val lower = title?.lowercase() ?: return false
        return words.any { lower.contains(it) }
    }

    private fun load(context: Context) {
        if (loaded) {
            return
        }
        val prefs = prefs(context)
        channels = prefs.getStringSet(KEY_CHANNELS, emptySet()).orEmpty()
            .mapNotNull {
                val parts = it.split(SEPARATOR, limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else null
            }
            .toMap()
        words = VideoFilter.parseWords(prefs.getString(KEY_WORDS, null)).map { it.lowercase() }
        loaded = true
    }

    private fun save(context: Context) {
        prefs(context).edit {
            putStringSet(KEY_CHANNELS, channels.map { it.key + SEPARATOR + it.value }.toSet())
        }
        changesSubject.onNext(Unit)
    }

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)
}
