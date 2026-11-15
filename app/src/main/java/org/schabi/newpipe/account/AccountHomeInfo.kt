package org.schabi.newpipe.account

import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListInfo
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** The account's YouTube home page as a [ListInfo], for the standard list UI. */
class AccountHomeInfo(items: List<StreamInfoItem>, continuation: String?) :
    ListInfo<InfoItem>(
        ServiceList.YouTube.serviceId,
        ListLinkHandler(URL, URL, ID, emptyList(), null),
        ""
    ) {
    init {
        relatedItems = ArrayList<InfoItem>(items)
        nextPage = pageOf(continuation)
    }

    companion object {
        const val ID = "tubetube_account_home"
        const val URL = "tubetube://account/home"

        fun pageOf(continuation: String?): Page? = continuation?.let { Page(URL, it) }
    }
}
