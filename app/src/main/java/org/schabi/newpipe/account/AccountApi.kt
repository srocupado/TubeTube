package org.schabi.newpipe.account

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import java.security.SecureRandom
import org.schabi.newpipe.DownloaderImpl
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemExtractor
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemLockupExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector

/**
 * TubeTube Conta: what the account gives, read from YouTube's web-client API. The requests go
 * through [DownloaderImpl], which signs them ([YoutubeAccount.shouldSign]) and routes them
 * through the privacy tunnel. Blocking calls: run them off the main thread.
 */
object AccountApi {
    class Page(val items: List<StreamInfoItem>, val continuation: String?)

    class Channel(val url: String, val name: String, val avatarUrl: String?)

    private const val MAX_CHANNEL_PAGES = 50
    private const val CPN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val CPN_LENGTH = 16

    /** The account's home page ("recommended for you"); pass the previous page's token for more. */
    fun home(continuation: String?): Page {
        val response = browse("FEwhat_to_watch", continuation)
        val videos = ArrayList<JsonObject>()
        collect(response, videos)
        val collector = StreamInfoItemsCollector(ServiceList.YouTube.serviceId)
        val timeAgo = ServiceList.YouTube.getTimeAgoParser(NewPipe.getPreferredLocalization())
        for (video in videos) {
            runCatching {
                if (video.has("videoId")) {
                    collector.commit(YoutubeStreamInfoItemExtractor(video, timeAgo))
                } else {
                    collector.commit(YoutubeStreamInfoItemLockupExtractor(video, timeAgo))
                }
            }
        }
        return Page(collector.items.distinctBy { it.url }, continuationToken(response))
    }

    /** Channels the account is subscribed to. */
    fun subscriptions(): List<Channel> {
        val channels = LinkedHashMap<String, Channel>()
        var continuation: String? = null
        var pages = 0
        do {
            val response = browse("FEchannels", continuation)
            val found = ArrayList<JsonObject>()
            findAll(response, setOf("channelRenderer", "gridChannelRenderer"), found)
            for (renderer in found) {
                val id = renderer.getString("channelId") ?: continue
                val url = "https://www.youtube.com/channel/$id"
                val name = YoutubeParsingHelper.getTextFromObject(renderer.getObject("title")) ?: id
                val avatar = renderer.getObject("thumbnail").getArray("thumbnails")
                    .mapNotNull { (it as? JsonObject)?.getString("url") }
                    .lastOrNull()
                    ?.let { if (it.startsWith("//")) "https:$it" else it }
                channels.putIfAbsent(url, Channel(url, name, avatar))
            }
            continuation = continuationToken(response)
        } while (continuation != null && ++pages < MAX_CHANNEL_PAGES)
        return channels.values.toList()
    }

    /** Records a view in the account's watch history, like YouTube's own player does. */
    fun markWatched(videoId: String) {
        val player = YoutubeStreamHelper.getWebMetadataPlayerResponse(
            NewPipe.getPreferredLocalization(),
            NewPipe.getPreferredContentCountry(),
            videoId
        )
        val baseUrl = player.getObject("playbackTracking")
            .getObject("videostatsPlaybackUrl")
            .getString("baseUrl") ?: return
        val random = SecureRandom()
        val cpn = (1..CPN_LENGTH).map { CPN_ALPHABET[random.nextInt(CPN_ALPHABET.length)] }.joinToString("")
        val separator = if (baseUrl.contains('?')) "&" else "?"
        DownloaderImpl.getInstance().get("$baseUrl${separator}ver=2&cpn=$cpn")
    }

    private fun browse(browseId: String, continuation: String?): JsonObject {
        val localization = NewPipe.getPreferredLocalization()
        val builder = YoutubeParsingHelper.prepareDesktopJsonBuilder(
            localization,
            NewPipe.getPreferredContentCountry()
        )
        if (continuation != null) {
            builder.value("continuation", continuation)
        } else {
            builder.value("browseId", browseId)
        }
        val body = JsonWriter.string(builder.done()).toByteArray(Charsets.UTF_8)
        val response = YoutubeParsingHelper.getJsonPostResponse("browse", body, localization)
        val loggedOut = response.getObject("responseContext")
            .getObject("mainAppWebResponseContext")
            .getBoolean("loggedOut", false)
        if (loggedOut) {
            // otherwise an anonymous answer would look like an empty account
            throw NotSignedInException()
        }
        return response
    }

    class NotSignedInException : Exception("YouTube did not accept the session: sign in again")

    /** Video entries of a home page, in order; skips ads, Shorts and other shelves. */
    private fun collect(node: Any?, out: MutableList<JsonObject>) {
        when (node) {
            is JsonObject -> for ((key, value) in node) {
                when (key) {
                    "videoRenderer" -> (value as? JsonObject)?.let(out::add)

                    "lockupViewModel" -> (value as? JsonObject)
                        ?.takeIf { it.getString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO" }
                        ?.let(out::add)

                    // never shown: ads, Shorts and mixed shelves
                    "adSlotRenderer", "richSectionRenderer", "reelShelfRenderer" -> Unit

                    else -> collect(value, out)
                }
            }

            is JsonArray -> node.forEach { collect(it, out) }
        }
    }

    private fun findAll(node: Any?, keys: Set<String>, out: MutableList<JsonObject>) {
        when (node) {
            is JsonObject -> for ((key, value) in node) {
                if (key in keys && value is JsonObject) out.add(value) else findAll(value, keys, out)
            }

            is JsonArray -> node.forEach { findAll(it, keys, out) }
        }
    }

    private fun continuationToken(node: Any?): String? {
        when (node) {
            is JsonObject -> {
                node.getObject("continuationItemRenderer").getObject("continuationEndpoint")
                    .getObject("continuationCommand").getString("token")
                    ?.let { return it }
                for (value in node.values) {
                    continuationToken(value)?.let { return it }
                }
            }

            is JsonArray -> for (value in node) {
                continuationToken(value)?.let { return it }
            }
        }
        return null
    }
}
