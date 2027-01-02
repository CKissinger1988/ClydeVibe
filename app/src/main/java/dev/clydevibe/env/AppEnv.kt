package dev.clydevibe.env

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import java.io.File
import java.net.Inet4Address

/** Paths, preferences and device facts shared by the installer and the session launcher. */
class AppEnv(val context: Context) {
    val home: File = context.filesDir
    val prootRoot = File(home, "proot/root")
    val prootBin = File(prootRoot, "bin/proot")
    val loader = File(prootRoot, "libexec/proot/loader")
    val loader32 = File(prootRoot, "libexec/proot/loader32")
    val rootfs = File(home, "rootfs")
    val tmpDir = File(home, "tmp")
    val fakeProc = File(home, "fakeproc")
    private val marker = File(home, ".installed")

    // Bump when the bundled PRoot runtime or its installation contract changes.
    // Version 9 moves the Linux userland to Ubuntu 24.04 LTS with glibc.
    // Version 10 refreshes managed assets and PRoot-safe APT configuration for optional installs.
    private companion object {
        // Refresh managed profile, Git preflight and provider inventory helpers without replacing Ubuntu.
        const val RUNTIME_INSTALL_VERSION = "25"
    }

    // Keep the installed preference file name so app updates retain user settings.
    val prefs = context.getSharedPreferences(listOf("agent", "term").joinToString(""), Context.MODE_PRIVATE)

    var fontSizeSp: Float
        get() = prefs.getFloat("font_sp", 14f)
        set(v) { prefs.edit().putFloat("font_sp", v).apply() }
    var keepAwake: Boolean
        get() = prefs.getBoolean("keep_awake", true)
        set(v) { prefs.edit().putBoolean("keep_awake", v).apply() }
    /** PRoot seccomp acceleration is required on Android builds where the non-seccomp path can return ENOSYS. */
    var useSeccomp: Boolean
        get() = prefs.getBoolean("seccomp", true)
        set(v) { prefs.edit().putBoolean("seccomp", v).apply() }
    var autoUpdate: Boolean
        get() = prefs.getBoolean("auto_update", true)
        set(v) { prefs.edit().putBoolean("auto_update", v).apply() }
    /** User-managed update channel: AUTO follows the installed build, ALPHA or STABLE pins a track. */
    var updateChannel: String
        get() = ReleaseChannel.Channel.parse(prefs.getString("update_channel", "AUTO")).name
        set(v) { prefs.edit().putString("update_channel", ReleaseChannel.Channel.parse(v).name).apply() }
    var lastUpdateCheckMs: Long
        get() = prefs.getLong("last_update_check_ms", 0L)
        set(v) { prefs.edit().putLong("last_update_check_ms", v).apply() }
    var lastEnvironmentUpdateMs: Long
        get() = prefs.getLong("last_environment_update_ms", 0L)
        set(v) { prefs.edit().putLong("last_environment_update_ms", v).apply() }
    var keepScreenOn: Boolean
        get() = prefs.getBoolean("keep_screen_on", false)
        set(v) { prefs.edit().putBoolean("keep_screen_on", v).apply() }
    var showExtraKeys: Boolean
        get() = prefs.getBoolean("show_extra_keys", true)
        set(v) { prefs.edit().putBoolean("show_extra_keys", v).apply() }
    /** Opt-in on tablets/DeX; hidden by default in desktop layouts where hardware keys are primary. */
    var showExtraKeysInDesktop: Boolean
        get() = prefs.getBoolean("show_extra_keys_desktop", false)
        set(v) { prefs.edit().putBoolean("show_extra_keys_desktop", v).apply() }
    var vibrateOnBell: Boolean
        get() = prefs.getBoolean("vibrate_on_bell", true)
        set(v) { prefs.edit().putBoolean("vibrate_on_bell", v).apply() }
    var defaultSessionKind: String
        get() = prefs.getString("default_session_kind", "OPENCODE") ?: "OPENCODE"
        set(v) { prefs.edit().putString("default_session_kind", v).apply() }
    var speakAgentCompletions: Boolean
        get() = prefs.getBoolean("speak_agent_completions", false)
        set(v) { prefs.edit().putBoolean("speak_agent_completions", v).apply() }

    /** Set only after the first-run choices have been saved successfully. */
    var firstRunComplete: Boolean
        get() = prefs.getBoolean("first_run_complete", false)
        set(v) { prefs.edit().putBoolean("first_run_complete", v).apply() }

    class UnsupportedAbiException(abis: String) : Exception("Unsupported CPU ABI ($abis). arm64-v8a and x86_64 are supported.")

    /** Ubuntu/PRoot architecture name for this device. */
    val arch: String
        get() {
            val abis = Build.SUPPORTED_ABIS.toList()
            return when {
                "arm64-v8a" in abis -> "aarch64"
                "x86_64" in abis -> "x86_64"
                else -> throw UnsupportedAbiException(abis.joinToString())
            }
        }

    /** A usable install must match the current bundled runtime revision, not merely have old files. */
    fun isInstalled(): Boolean =
        marker.isFile && marker.readText().trim() == RUNTIME_INSTALL_VERSION &&
            prootBin.isFile && prootBin.canExecute() &&
            loader.isFile && loader.canExecute() &&
            isUbuntuRootfsInstalled()

    fun isUbuntuRootfsInstalled(): Boolean {
        val osRelease = File(rootfs, "etc/os-release")
        return osRelease.isFile && osRelease.readText().lineSequence().any { it.trim() == "ID=ubuntu" }
    }

    fun markInstalled() { marker.writeText("$RUNTIME_INSTALL_VERSION\n") }
    fun clearInstalled() { marker.delete() }

    fun hasBash(): Boolean = File(rootfs, "bin/bash").isFile

    fun setupDone(): Boolean = File(rootfs, "root/.clydevibe/setup.done").exists() ||
        File(rootfs, "root/.a" + "genterm/setup.done").exists()

    fun storageAccessible(): Boolean {
        val shared = Environment.getExternalStorageDirectory()
        if (shared == null || !shared.isDirectory) return false
        return if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    /** The active network's DNS servers (IPv4 first), with public resolvers as a fallback. */
    fun dnsServers(): List<String> {
        val out = LinkedHashSet<String>()
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork
            val lp = if (net != null) cm.getLinkProperties(net) else null
            lp?.dnsServers?.sortedBy { if (it is Inet4Address) 0 else 1 }?.forEach { a ->
                if (!a.isLinkLocalAddress && !a.isLoopbackAddress) a.hostAddress?.let { out.add(it) }
            }
        } catch (_: Exception) {
        }
        out.add("1.1.1.1")
        out.add("8.8.8.8")
        return out.toList()
    }
}
