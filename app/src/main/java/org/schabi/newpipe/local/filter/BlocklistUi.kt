package org.schabi.newpipe.local.filter

import android.content.Context
import org.schabi.newpipe.info_list.InfoListAdapter

/** Drops newly blocked channels/words from a list already on screen. */
object BlocklistUi {
    @JvmStatic
    fun prune(context: Context, adapter: InfoListAdapter) {
        val items = adapter.itemsList
        val kept = ContentBlocklist.filter(context, items)
        if (kept.size != items.size) {
            val copy = ArrayList(kept)
            adapter.clearStreamItemList()
            adapter.addInfoItemList(copy)
        }
    }
}
