package org.schabi.newpipe.account

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.Disposable
import org.schabi.newpipe.R
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.fragments.list.BaseListInfoFragment
import org.schabi.newpipe.local.filter.BlocklistUi
import org.schabi.newpipe.local.filter.ContentBlocklist

/** TubeTube Conta: "Recommended" tab, the signed-in account's YouTube home page. */
class AccountHomeFragment :
    BaseListInfoFragment<InfoItem, AccountHomeInfo>(UserAction.REQUESTED_FEED) {

    private var swipeRefresh: SwipeRefreshLayout? = null

    init {
        setInitialData(ServiceList.YouTube.serviceId, AccountHomeInfo.URL, "")
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_suggestions, container, false)

    override fun initViews(rootView: View, savedInstanceState: Bundle?) {
        super.initViews(rootView, savedInstanceState)
        swipeRefresh = rootView.findViewById<SwipeRefreshLayout>(R.id.swipe_refresh_layout).apply {
            setOnRefreshListener {
                isRefreshing = false
                reloadContent()
            }
        }
    }

    override fun onDestroyView() {
        blocklistChanges?.dispose()
        swipeRefresh = null
        super.onDestroyView()
    }

    private val appContext get() = requireContext().applicationContext
    private var blocklistChanges: Disposable? = null

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)
        blocklistChanges = ContentBlocklist.changes
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { BlocklistUi.prune(appContext, infoListAdapter) }
    }

    override fun loadResult(forceLoad: Boolean): Single<AccountHomeInfo> = Single.fromCallable {
        if (!YoutubeAccount.isLoggedIn) {
            AccountHomeInfo(emptyList(), null)
        } else {
            val page = AccountApi.home(null)
            AccountHomeInfo(ContentBlocklist.filter(appContext, page.items), page.continuation)
        }
    }

    override fun loadMoreItemsLogic(): Single<InfoItemsPage<InfoItem>> {
        val token = currentNextPage?.id
        val context = appContext
        return Single.fromCallable {
            val page = AccountApi.home(token)
            InfoItemsPage<InfoItem>(
                ArrayList<InfoItem>(ContentBlocklist.filter(context, page.items)),
                AccountHomeInfo.pageOf(page.continuation),
                emptyList()
            )
        }
    }

    override fun showEmptyState() {
        super.showEmptyState()
        setEmptyStateMessage(
            if (YoutubeAccount.isLoggedIn) R.string.account_home_empty else R.string.account_not_logged_in
        )
    }
}
