package com.aizram.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.aizram.launcher.auth.MicrosoftAuthManager
import com.aizram.launcher.model.LauncherProfile
import com.aizram.launcher.model.McVersionInfo
import com.aizram.launcher.model.MinecraftAccount
import com.aizram.launcher.model.RendererBackend
import com.aizram.launcher.mojang.VersionManifestClient
import com.aizram.launcher.runtime.RuntimeBridge
import com.aizram.launcher.storage.ProfileStore
import com.aizram.launcher.ui.ControlsOverlayView
import com.google.android.material.tabs.TabLayout
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var store: ProfileStore
    private lateinit var manifestClient: VersionManifestClient
    private lateinit var runtimeBridge: RuntimeBridge

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var profiles = mutableListOf<LauncherProfile>()
    private var account: MinecraftAccount? = null
    private var versions = listOf<McVersionInfo>()

    // UI views
    private lateinit var contentContainer: LinearLayout
    private lateinit var accountStatusText: TextView
    private lateinit var logText: TextView
    private lateinit var profileSpinner: Spinner
    private lateinit var rendererSpinner: Spinner
    private lateinit var ramLabel: TextView
    private lateinit var ramSeek: SeekBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        store = ProfileStore(this)
        manifestClient = VersionManifestClient(store)
        runtimeBridge = RuntimeBridge(store)
        profiles = store.loadProfiles()
        account = store.loadAccount()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D1117"))
        }

        // Top Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            setBackgroundColor(Color.parseColor("#161B22"))
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Aizram (AZ Launcher)"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        header.addView(title)
        root.addView(header)

        // Tabs
        val tabs = TabLayout(this).apply {
            setBackgroundColor(Color.parseColor("#161B22"))
            setTabTextColors(Color.parseColor("#8B949E"), Color.WHITE)
            setSelectedTabIndicatorColor(Color.parseColor("#1E88E5"))
            addTab(newTab().setText("Play"))
            addTab(newTab().setText("Versions"))
            addTab(newTab().setText("Controls"))
            addTab(newTab().setText("Legal & Rights"))
        }
        root.addView(tabs)

        // Scrollable Content Area
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        // Persistent Mojang Disclaimer Footer
        val footer = TextView(this).apply {
            text = getString(R.string.mojang_disclaimer)
            textSize = 10f
            setTextColor(Color.parseColor("#8B949E"))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.parseColor("#161B22"))
        }
        root.addView(footer)

        setContentView(root)

        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                when (tab.position) {
                    0 -> showPlayTab()
                    1 -> showVersionsTab()
                    2 -> showControlsTab()
                    3 -> showLegalTab()
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        showPlayTab()
    }

    private fun showPlayTab() {
        contentContainer.removeAllViews()

        accountStatusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(8))
        }
        updateAccountLabel()
        contentContainer.addView(accountStatusText)

        val authRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(16))
        }
        val signInBtn = Button(this).apply {
            text = "Microsoft Sign-In"
            setOnClickListener { startMicrosoftLogin() }
        }
        val signOutBtn = Button(this).apply {
            text = "Sign Out"
            setOnClickListener {
                account = null
                store.saveAccount(null)
                updateAccountLabel()
                appendLog("Signed out.")
            }
        }
        authRow.addView(signInBtn)
        authRow.addView(signOutBtn)
        contentContainer.addView(authRow)

        contentContainer.addView(sectionLabel("Profile"))
        profileSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                profiles.map { "${it.name} [${it.versionId}]" }
            )
        }
        contentContainer.addView(profileSpinner)

        contentContainer.addView(sectionLabel("Renderer Backend"))
        rendererSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                RendererBackend.values().map { it.displayName }
            )
        }
        contentContainer.addView(rendererSpinner)

        val currentProfile = profiles.first()
        ramLabel = sectionLabel("Max RAM: ${currentProfile.maxRamMb} MB")
        contentContainer.addView(ramLabel)

        ramSeek = SeekBar(this).apply {
            max = 3072
            progress = (currentProfile.maxRamMb - 512).coerceAtLeast(0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val mb = 512 + (p / 128) * 128
                    ramLabel.text = "Max RAM: $mb MB"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        contentContainer.addView(ramSeek)

        val launchBtn = Button(this).apply {
            text = "Launch Game"
            setBackgroundColor(Color.parseColor("#2E7D32"))
            setTextColor(Color.WHITE)
            setOnClickListener { handleLaunch() }
        }
        contentContainer.addView(launchBtn)

        contentContainer.addView(sectionLabel("Launcher Log"))
        logText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#C9D1D9"))
            setBackgroundColor(Color.parseColor("#161B22"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            text = "Aizram (AZ Launcher) ready.\n"
        }
        contentContainer.addView(logText)
    }

    private fun showVersionsTab() {
        contentContainer.removeAllViews()
        val refreshBtn = Button(this).apply {
            text = "Fetch Official Mojang Versions"
            setOnClickListener { fetchVersionsList() }
        }
        contentContainer.addView(refreshBtn)

        logText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#C9D1D9"))
            setPadding(0, dp(8), 0, dp(8))
            text = "Tap above to load official releases from piston-meta.mojang.com."
        }
        contentContainer.addView(logText)

        for (v in versions.take(15)) {
            val row = Button(this).apply {
                text = "Download ${v.id} (${v.type})"
                setOnClickListener { downloadVersion(v) }
            }
            contentContainer.addView(row)
        }
    }

    private fun showControlsTab() {
        contentContainer.removeAllViews()
        val preview = ControlsOverlayView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(320)
            )
        }
        contentContainer.addView(preview)
    }

    private fun showLegalTab() {
        contentContainer.removeAllViews()
        val legalBody = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#E6EDF3"))
            text = buildString {
                appendLine(getString(R.string.mojang_disclaimer))
                appendLine()
                appendLine(getString(R.string.mojang_rights))
                appendLine()
                appendLine("• No copyrighted Minecraft assets, JARs, or textures are bundled in Aizram.")
                appendLine("• Ownership is verified directly with Microsoft/Mojang Services.")
                appendLine("• Subject to the Minecraft EULA (https://www.minecraft.net/eula).")
            }
        }
        contentContainer.addView(legalBody)

        val eulaBtn = Button(this).apply {
            text = "Open Official Minecraft EULA"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.minecraft.net/eula")))
            }
        }
        contentContainer.addView(eulaBtn)
    }

    private fun startMicrosoftLogin() {
        appendLog("Requesting Microsoft device code...")
        ioExecutor.execute {
            try {
                val prompt = MicrosoftAuthManager.requestDeviceCode()
                runOnUiThread {
                    appendLog("Go to ${prompt.verificationUri} and enter code: ${prompt.userCode}")
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(prompt.verificationUri)))
                }
                val loggedIn = MicrosoftAuthManager.pollDeviceToken(prompt)
                store.saveAccount(loggedIn)
                runOnUiThread {
                    account = loggedIn
                    updateAccountLabel()
                    appendLog("Signed in as ${loggedIn.username} (ownership verified).")
                }
            } catch (e: Exception) {
                runOnUiThread { appendLog("Auth error: ${e.message}") }
            }
        }
    }

    private fun fetchVersionsList() {
        appendLog("Fetching Mojang version_manifest_v2.json...")
        ioExecutor.execute {
            try {
                val list = manifestClient.fetchManifest(includeSnapshots = false)
                runOnUiThread {
                    versions = list
                    showVersionsTab()
                    appendLog("Loaded ${list.size} official release versions (showing latest 15).")
                }
            } catch (e: Exception) {
                runOnUiThread { appendLog("Manifest error: ${e.message}") }
            }
        }
    }

    private fun downloadVersion(v: McVersionInfo) {
        appendLog("Starting download for ${v.id}...")
        ioExecutor.execute {
            try {
                manifestClient.downloadVersion(v) { msg ->
                    runOnUiThread { appendLog(msg) }
                }
            } catch (e: Exception) {
                runOnUiThread { appendLog("Download failed: ${e.message}") }
            }
        }
    }

    private fun handleLaunch() {
        val idx = profileSpinner.selectedItemPosition.coerceAtLeast(0)
        val p = profiles[idx].copy(
            maxRamMb = 512 + (ramSeek.progress / 128) * 128,
            renderer = RendererBackend.values()[rendererSpinner.selectedItemPosition.coerceAtLeast(0)]
        )
        profiles[idx] = p
        store.saveProfiles(profiles)

        val check = runtimeBridge.prepareLaunch(p, account)
        if (!check.ready) {
            appendLog("Cannot launch yet. Missing:")
            for (m in check.missingItems) appendLog("  - $m")
        } else {
            appendLog("All checks passed! Launch command:")
            appendLog(check.commandPreview.joinToString(" "))
        }
    }

    private fun updateAccountLabel() {
        val acc = account
        accountStatusText.text = if (acc == null) {
            "Account: Not signed in (Microsoft account required)"
        } else {
            "Account: ${acc.username} (Verified Owner)"
        }
    }

    private fun appendLog(line: String) {
        if (::logText.isInitialized) {
            logText.append("$line\n")
        }
    }

    private fun sectionLabel(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#58A6FF"))
        setPadding(0, dp(10), 0, dp(4))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }
}
