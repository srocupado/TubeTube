package org.schabi.newpipe.account

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.util.Collections
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo

/** TubeTube Conta: puts the videos played in the app into the account's YouTube history. */
object AccountHistory {
    private const val TAG = "AccountHistory"
    private val marked: MutableSet<String> = Collections.synchronizedSet(HashSet())

    @JvmStatic
    fun onStream(context: Context, info: StreamInfo) {
        if (!YoutubeAccount.isLoggedIn ||
            info.serviceId != ServiceList.YouTube.serviceId ||
            !PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(context.getString(R.string.account_history_key), true) ||
            !marked.add(info.id)
        ) {
            return
        }
        Completable.fromAction { AccountApi.markWatched(info.id) }
            .subscribeOn(Schedulers.io())
            .subscribe({}, { Log.w(TAG, "Could not add ${info.id} to the account history", it) })
    }
}
