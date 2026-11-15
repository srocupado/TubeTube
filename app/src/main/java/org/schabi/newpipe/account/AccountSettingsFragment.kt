package org.schabi.newpipe.account

import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.settings.BasePreferenceFragment

/** TubeTube Conta: sign in or out, import the account's subscriptions, history switch. */
class AccountSettingsFragment : BasePreferenceFragment() {
    private val disposables = CompositeDisposable()
    private val loginLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updateState()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResourceRegistry()

        requirePreference<Preference>(R.string.account_login_key).setOnPreferenceClickListener {
            loginLauncher.launch(android.content.Intent(requireContext(), AccountLoginActivity::class.java))
            true
        }
        requirePreference<Preference>(R.string.account_logout_key).setOnPreferenceClickListener {
            AlertDialog.Builder(requireContext())
                .setMessage(R.string.account_logout_confirm)
                .setPositiveButton(R.string.account_logout) { _, _ ->
                    YoutubeAccount.logout(requireContext())
                    updateState()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            true
        }
        requirePreference<Preference>(R.string.account_import_subscriptions_key).setOnPreferenceClickListener {
            importSubscriptions(it)
            true
        }
        updateState()
    }

    override fun onDestroy() {
        disposables.dispose()
        super.onDestroy()
    }

    private fun updateState() {
        val loggedIn = YoutubeAccount.isLoggedIn
        requirePreference<Preference>(R.string.account_status_key).setSummary(
            if (loggedIn) R.string.account_status_logged_in else R.string.account_status_logged_out
        )
        requirePreference<Preference>(R.string.account_login_key).isVisible = !loggedIn
        requirePreference<Preference>(R.string.account_logout_key).isVisible = loggedIn
        requirePreference<Preference>(R.string.account_import_subscriptions_key).isEnabled = loggedIn
        requirePreference<Preference>(R.string.account_history_key).isEnabled = loggedIn
    }

    private fun importSubscriptions(preference: Preference) {
        val context = requireContext().applicationContext
        preference.setSummary(R.string.account_import_subscriptions_running)
        disposables.add(
            Single.fromCallable {
                val channels = AccountApi.subscriptions()
                val table = NewPipeDatabase.getInstance(context).subscriptionDAO()
                val known = table.getAll().blockingFirst().mapNotNull { it.url }.toHashSet()
                val added = channels.filter { it.url !in known }.map {
                    SubscriptionEntity(
                        serviceId = ServiceList.YouTube.serviceId,
                        url = it.url,
                        name = it.name,
                        avatarUrl = it.avatarUrl
                    )
                }
                if (added.isNotEmpty()) {
                    table.upsertAll(added)
                }
                Pair(channels.size, added.size)
            }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ (total, added) ->
                    preference.setSummary(R.string.account_import_subscriptions_summary)
                    Toast.makeText(
                        context,
                        getString(R.string.account_import_subscriptions_done, total, added),
                        Toast.LENGTH_LONG
                    ).show()
                }, { error ->
                    preference.setSummary(R.string.account_import_subscriptions_summary)
                    Toast.makeText(
                        context,
                        if (error is AccountApi.NotSignedInException) {
                            getString(R.string.account_session_rejected)
                        } else {
                            getString(R.string.account_error, error.message.orEmpty())
                        },
                        Toast.LENGTH_LONG
                    ).show()
                })
        )
    }
}
