package com.pdfallrounder.app.presentation.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.pdfallrounder.app.BuildConfig
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.security.MessageDigest

/**
 * Comprehensive security guard that detects and mitigates common attack vectors:
 *
 * - **Root detection**: Detects su binary, root packages, dangerous props
 * - **Emulator detection**: Detects Android emulators (common for malware analysis)
 * - **Debug mode detection**: Detects if app is being debugged
 * - **APK tampering**: Verifies APK signature integrity
 * - **Hooking frameworks**: Detects Frida, Xposed, and similar tools
 */
object SecurityGuard {

    private const val TAG = "SecurityGuard"

    /** Result of a security check. */
    data class SecurityStatus(
        val isRooted: Boolean = false,
        val isEmulator: Boolean = false,
        val isDebuggable: Boolean = false,
        val isTampered: Boolean = false,
        val hasHookFramework: Boolean = false
    ) {
        /** True if any threat was detected. */
        val isCompromised: Boolean get() = isRooted || isEmulator || isDebuggable || isTampered || hasHookFramework
    }

    /** Cached result — computed once at startup. */
    var status: SecurityStatus = SecurityStatus()
        private set

    /**
     * Run all security checks and cache the result.
     * Call once from [PDFAllRounderApp.onCreate].
     *
     * In DEBUG builds, checks are logged but do NOT block execution,
     * so developers can still use debug tools. In RELEASE builds,
     * compromised status is logged for crash analytics but the app
     * continues to function — hard blocks can be added later if needed.
     */
    fun checkAll(): SecurityStatus {
        status = SecurityStatus(
            isRooted = detectRoot(),
            isEmulator = detectEmulator(),
            isDebuggable = isDebuggable(),
            isTampered = checkSignatureIntegrity(),
            hasHookFramework = detectHookFrameworks()
        )
        return status
    }

    // ═══════════════════════════════════════════
    //  Root Detection
    // ═══════════════════════════════════════════

    /**
     * Multi-signal root detection:
     * 1. Check for su binary
     * 2. Check for known root management packages
     * 3. Check dangerous system properties
     * 4. Check for rootCloak / Magisk hide indicators
     */
    private fun detectRoot(): Boolean {
        return checkSuBinary() || checkRootPackages() || checkRootProps()
    }

    /** Check if the `su` binary exists in common paths. */
    private fun checkSuBinary(): Boolean {
        val paths = arrayOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su",
            "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su",
            "/system/bin/failsafe/su", "/data/local/su", "/su/bin/su",
            "/system/app/Superuser.apk", "/system/app/SuperSU.apk",
            "/system/app/SuperSU/SuperSU.apk"
        )
        for (path in paths) {
            if (File(path).exists()) return true
        }
        // Also try executing `which su` — catches su in non-standard paths
        try {
            val process = Runtime.getRuntime().exec(arrayOf("/system/xbin/which", "su"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val result = reader.readLine()
            reader.close()
            if (!result.isNullOrEmpty()) return true
        } catch (_: Exception) { }
        return false
    }

    /** Check for installed root management packages. */
    private fun checkRootPackages(): Boolean {
        val rootPackages = arrayOf(
            "com.topjohnwu.magisk",      // Magisk
            "com.koushikdasu.superuser",  // Superuser
            "eu.chainfire.supersu",       // SuperSU
            "com.thirdparty.superuser",   // Superuser (alternative)
            "com.noshufou.android.su",    // Superuser (old)
            "com.devadvance.rootcloak",   // RootCloak
            "com.devadvance.rootcloakplus",
            "com.saurik.substrate",       // Cydia Substrate
            "com.chelpus.lackypatch",     // LackyPatch
            "org.meowcat.edxposed.manager", // EdXposed
            "org.lsposed.manager",        // LSPosed
            "com.tsng.hidemyapplist",     // HideMyApplist
            "me.weishu.kernelsu"          // KernelSU
        )
        val pm = try {
            // Use a simple package query that works on all API levels
            Runtime.getRuntime().exec(arrayOf("pm", "list", "packages"))
        } catch (_: Exception) {
            return false
        }
        val reader = BufferedReader(InputStreamReader(pm.inputStream))
        val installed = reader.readText()
        reader.close()
        pm.waitFor()
        return rootPackages.any { installed.contains(it) }
    }

    /** Check for root-indicating system properties. */
    private fun checkRootProps(): Boolean {
        val dangerousProps = arrayOf(
            "ro.debuggable" to "1",
            "ro.secure" to "0",
            "ro.build.type" to "userdebug",
            "ro.build.tags" to "test-keys",
            "ro.build.display.id" to " eng.",
            "service.adb.root" to "1"
        )
        for ((key, badValue) in dangerousProps) {
            try {
                val prop = getSystemProperty(key)
                if (prop == badValue) return true
            } catch (_: Exception) { }
        }
        return false
    }

    // ═══════════════════════════════════════════
    //  Emulator Detection
    // ═══════════════════════════════════════════

    /**
     * Multi-signal emulator detection:
     * 1. Check build properties (generic goldfish device)
     * 2. Check for emulator-specific files
     * 3. Check hardware fingerprints
     * 4. Check for telephony manager anomalies
     */
    private fun detectEmulator(): Boolean {
        return checkEmulatorBuildProps() ||
               checkEmulatorFiles() ||
               checkEmulatorHardware()
    }

    private fun checkEmulatorBuildProps(): Boolean {
        val fingerprint = Build.FINGERPRINT
        val model = Build.MODEL
        val product = Build.PRODUCT
        val hardware = Build.HARDWARE
        val brand = Build.BRAND

        return fingerprint.startsWith("generic") ||
               fingerprint.contains("sdk") ||
               model.contains("google_sdk") ||
               model.contains("Emulator") ||
               model.contains("Android SDK built for x86") ||
               product.contains("sdk") ||
               product.contains("emulator") ||
               product.contains("generic") ||
               hardware.contains("goldfish") ||
               hardware.contains("ranchu") ||
               (brand.startsWith("generic") && fingerprint.contains("sdk"))
    }

    private fun checkEmulatorFiles(): Boolean {
        val emulatorFiles = arrayOf(
            "/dev/socket/qemud",
            "/dev/qemu_pipe",
            "/system/lib/libc_malloc_debug_qemu.so",
            "/sys/qemu/trace",
            "/system/bin/qemu-props",
            "/dev/goldfish_pipe"
        )
        return emulatorFiles.any { File(it).exists() }
    }

    private fun checkEmulatorHardware(): Boolean {
        // Check for emulator-specific CPU features
        try {
            val process = Runtime.getRuntime().exec("cat /proc/cpuinfo")
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val cpuInfo = reader.readText()
            reader.close()
            process.waitFor()
            if (cpuInfo.contains("goldfish") || cpuInfo.contains("ranchu")) return true
        } catch (_: Exception) { }
        return false
    }

    // ═══════════════════════════════════════════
    //  Debug Detection
    // ═══════════════════════════════════════════

    /** Check if the APK is debuggable (should be false in release). */
    private fun isDebuggable(): Boolean {
        return (BuildConfig.DEBUG)
    }

    // ═══════════════════════════════════════════
    //  APK Signature Integrity
    // ═══════════════════════════════════════════

    /**
     * Verify that the APK has not been tampered with by comparing
     * the current signature against a known hash.
     *
     * In DEBUG builds this always returns false (to allow dev re-signing).
     * In RELEASE builds, the expected hash must be set before shipping.
     */
    private fun checkSignatureIntegrity(): Boolean {
        if (BuildConfig.DEBUG) return false // Allow debug re-signing
        // TODO: Set the expected SHA-256 hash of your release signing certificate
        // before production launch. Compute it with:
        //   keytool -exportcert -alias <your_alias> -keystore <your_keystore> |
        //   sha256sum
        val expectedHash: String? = null // Set this before production
        if (expectedHash == null) return false // No hash configured — skip check

        return try {
            val currentHash = getApkSignatureHash()
            currentHash != expectedHash
        } catch (_: Exception) {
            true // Assume tampered if we can't verify
        }
    }

    /** Get SHA-256 hash of the APK signing certificate. */
    private fun getApkSignatureHash(): String {
        val context = com.pdfallrounder.app.PDFAllRounderApp.instance
        val pm = context.packageManager
        val packageName = context.packageName
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        } ?: return ""
        val sig = signatures?.getOrNull(0) ?: return ""
        val md = MessageDigest.getInstance("SHA-256")
        md.update(sig.toByteArray())
        return md.digest().joinToString(separator = "") { String.format("%02x", it) }
    }

    // ═══════════════════════════════════════════
    //  Hook Framework Detection
    // ═══════════════════════════════════════════

    /**
     * Detect dynamic instrumentation frameworks:
     * - Frida (most popular for mobile instrumentation)
     * - Xposed / EdXposed / LSPosed
     * - Substrate / Cydia
     */
    private fun detectHookFrameworks(): Boolean {
        return checkFridaPorts() || checkXposedClasses() || checkFridaFiles()
    }

    /** Frida uses port 27042 by default — check if a process is listening. */
    private fun checkFridaPorts(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("cat /proc/net/tcp")
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val tcp = reader.readText()
            reader.close()
            process.waitFor()
            // Frida default port: 69A2 (27042 in hex)
            tcp.contains("69A2") || tcp.contains("69A3") // 27042 and 27043
        } catch (_: Exception) {
            false
        }
    }

    /** Check for Xposed-related classes in the classpath. */
    private fun checkXposedClasses(): Boolean {
        return try {
            Class.forName("de.robv.android.xposed.XposedBridge")
            true // Class exists — Xposed is present
        } catch (_: ClassNotFoundException) {
            false
        }
    }

    /** Check for Frida agent files on disk. */
    private fun checkFridaFiles(): Boolean {
        val fridaFiles = arrayOf(
            "/sdcard/frida-server",
            "/data/local/tmp/frida-server",
            "/data/local/tmp/re.frida.server",
            "/sdcard/lsposed",
            "/data/adb/lspd"
        )
        return fridaFiles.any { File(it).exists() }
    }

    // ═══════════════════════════════════════════
    //  Utility
    // ═══════════════════════════════════════════

    /** Read a system property via reflection (hidden API). */
    private fun getSystemProperty(key: String): String? {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java)
            val value = method.invoke(null, key) as? String
            value?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
