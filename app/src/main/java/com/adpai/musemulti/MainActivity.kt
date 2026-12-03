package com.adpai.musemulti

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Dashboard M3: daftar kartu akun + tambah / ganti nama / hapus / bisukan / cek update. */
class MainActivity : AppCompatActivity() {

    private lateinit var accountStore: AccountStore
    private lateinit var dashboard: DashboardStore
    private lateinit var accountList: LinearLayout
    private lateinit var emptyCard: MaterialCardView
    private lateinit var statsText: TextView
    private lateinit var versionText: TextView

    private val slotColors = listOf(
        R.color.slot_color_0, R.color.slot_color_1, R.color.slot_color_2, R.color.slot_color_3,
        R.color.slot_color_4, R.color.slot_color_5, R.color.slot_color_6, R.color.slot_color_7,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        accountStore = AccountStore(this)
        dashboard = DashboardStore(this)
        accountList = findViewById(R.id.accountList)
        emptyCard = findViewById(R.id.emptyCard)
        statsText = findViewById(R.id.statsText)
        versionText = findViewById(R.id.versionText)
        setSupportActionBar(findViewById(R.id.toolbar))
        versionText.text = "v${BuildConfig.VERSION_NAME} • com.adpai.musemulti"

        findViewById<ExtendedFloatingActionButton>(R.id.addAccountFab).setOnClickListener {
            showAddAccountDialog()
        }
        findViewById<MaterialButton>(R.id.checkUpdateButton).setOnClickListener {
            checkUpdate(force = true)
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_check_update) {
            checkUpdate(force = true)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    /** Urutan kartu: belum dibaca terbanyak dulu, lalu terakhir dibuka. */
    private fun refresh() {
        val accounts = accountStore.load()
        accountList.removeAllViews()
        emptyCard.visibility = if (accounts.isEmpty()) View.VISIBLE else View.GONE
        val online = accounts.count { dashboard.getStats(it.slotId).loggedIn }
        val unread = accounts.sumOf { dashboard.getStats(it.slotId).unread }
        val replies = accounts.sumOf { dashboard.getStats(it.slotId).repliesToday }
        statsText.text = getString(R.string.stats_summary, accounts.size, online, unread, replies)
        val sorted = accounts.sortedWith(
            compareByDescending<AccountStore.Account> { dashboard.getStats(it.slotId).unread }
                .thenByDescending { dashboard.getStats(it.slotId).lastOpenedAt }
        )
        sorted.forEach { account -> accountList.addView(buildAccountCard(account)) }
    }

    private fun buildAccountCard(account: AccountStore.Account): View {
        val stats = dashboard.getStats(account.slotId)
        val view = LayoutInflater.from(this).inflate(R.layout.item_account, accountList, false)
        val avatar = view.findViewById<TextView>(R.id.avatarText)
        avatar.text = account.name.firstOrNull()?.uppercase().orEmpty()
        avatar.background.mutate().setTint(
            ContextCompat.getColor(this, slotColors[stats.colorIndex % slotColors.size])
        )
        view.findViewById<TextView>(R.id.accountName).text = account.name
        view.findViewById<TextView>(R.id.accountStatus).text =
            if (stats.loggedIn) getString(R.string.logged_in) else getString(R.string.not_logged_in)

        val unreadChip = view.findViewById<Chip>(R.id.unreadChip)
        unreadChip.text = if (stats.unread > 0) {
            "${stats.unread} ${getString(R.string.unread)}"
        } else {
            getString(R.string.unread) + ": 0"
        }
        view.findViewById<Chip>(R.id.lastOpenedChip).text =
            getString(R.string.last_opened) + ": " + formatLastOpened(stats.lastOpenedAt)
        val mutedChip = view.findViewById<Chip>(R.id.mutedChip)
        mutedChip.visibility = if (stats.muted) View.VISIBLE else View.GONE
        if (stats.muted) mutedChip.text = getString(R.string.muted)

        view.findViewById<MaterialButton>(R.id.openButton).setOnClickListener { openAccount(account) }
        view.findViewById<MaterialButton>(R.id.menuButton).setOnClickListener {
            showAccountMenu(account)
        }
        return view
    }

    private fun openAccount(account: AccountStore.Account) {
        AccountRegistry.slotById(account.slotId)?.let {
            startActivity(Intent(this, it.activity))
        }
    }

    private fun showAddAccountDialog() {
        val slot = accountStore.firstFreeSlot(accountStore.load())
        if (slot == null) {
            Toast.makeText(this, R.string.no_slots_left, Toast.LENGTH_SHORT).show()
            return
        }
        val inputLayout = TextInputLayout(this).apply {
            hint = getString(R.string.account_name_label)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        }
        val input = TextInputEditText(this).apply { setText(slot.defaultName) }
        inputLayout.addView(input)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            addView(inputLayout)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add_account)
            .setMessage(R.string.account_name_hint)
            .setView(container)
            .setPositiveButton(R.string.add_and_open) { _, _ ->
                val account = accountStore.addAccount(input.text?.toString().orEmpty())
                if (account != null) {
                    refresh()
                    openAccount(account)
                } else {
                    Toast.makeText(this, R.string.no_slots_left, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showAccountMenu(account: AccountStore.Account) {
        val stats = dashboard.getStats(account.slotId)
        val items = arrayOf(
            getString(R.string.rename_account),
            if (stats.muted) "Nyalakan notifikasi" else getString(R.string.muted),
            getString(R.string.delete_account),
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(account.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showRenameDialog(account)
                    1 -> {
                        dashboard.setMuted(account.slotId, !stats.muted)
                        refresh()
                    }
                    2 -> showDeleteDialog(account)
                }
            }
            .show()
    }

    private fun showRenameDialog(account: AccountStore.Account) {
        val inputLayout = TextInputLayout(this).apply {
            hint = getString(R.string.account_name_label)
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        }
        val input = TextInputEditText(this).apply { setText(account.name) }
        inputLayout.addView(input)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            addView(inputLayout)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rename_account)
            .setMessage(R.string.rename_hint)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                accountStore.renameAccount(account.slotId, input.text?.toString().orEmpty())
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteDialog(account: AccountStore.Account) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.delete_account) + " " + account.name + "?")
            .setMessage(R.string.delete_account_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                accountStore.deleteAccountData(account.slotId)
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun checkUpdate(force: Boolean) {
        Toast.makeText(this, R.string.checking_update, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            when (val result = UpdateChecker.check(this@MainActivity, force)) {
                is UpdateChecker.CheckResult.UpdateAvailable -> {
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle(getString(R.string.update_available) + " " + result.info.tag)
                        .setMessage(result.info.htmlUrl ?: "")
                        .setPositiveButton(R.string.open) { _, _ ->
                            result.info.htmlUrl?.let {
                                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it)))
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
                UpdateChecker.CheckResult.UpToDate ->
                    Toast.makeText(this@MainActivity, R.string.up_to_date, Toast.LENGTH_SHORT).show()
                is UpdateChecker.CheckResult.Failed ->
                    Toast.makeText(this@MainActivity, result.reason, Toast.LENGTH_SHORT).show()
                UpdateChecker.CheckResult.NotDue -> Unit
            }
        }
    }

    fun formatLastOpened(timestamp: Long): String {
        if (timestamp <= 0) return "-"
        return SimpleDateFormat("d MMM HH:mm", Locale("id")).format(Date(timestamp))
    }
}
