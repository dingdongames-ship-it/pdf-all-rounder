package com.pdfallrounder.app.features

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.play.core.splitinstall.SplitInstallManager
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallSessionState
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus

/**
 * Launches the on-demand translation feature from the base app.
 *
 * The feature module (:features:translate) cannot be referenced at compile
 * time, so this class:
 *  1. checks whether the "translate" split is installed,
 *  2. installs it on demand via [SplitInstallManager] if not, and
 *  3. starts its activity by class name (Google's documented pattern for
 *     accessing feature-module code).
 */
object TranslationFeatureLauncher {

    private const val TAG = "TranslationFeature"

    /** Feature module name (must match the Gradle project name). */
    const val FEATURE_NAME = "translate"

    /** Fully-qualified activity class inside the feature module. */
    private const val ACTIVITY_CLASS =
        "com.pdfallrounder.app.features.translate.TranslationActivity"

    /** Intent extra with the page text — mirrors the feature's EXTRA_TEXT. */
    const val EXTRA_TEXT = "translate_text"

    /** UI feedback states surfaced to the caller (reader menu). */
    enum class State {
        /** The module is being downloaded/installed. */
        DOWNLOADING,
        /** Installed and the translation screen was launched. */
        LAUNCHED,
        /** Install failed (e.g. no network, Play services unavailable). */
        FAILED
    }

    fun isInstalled(context: Context): Boolean =
        SplitInstallManagerFactory.create(context).installedModules.contains(FEATURE_NAME)

    /**
     * Installs (if needed) and launches the translation screen for [text].
     * [onState] is invoked on the main thread for each [State] transition.
     */
    fun openTranslation(context: Context, text: String, onState: (State) -> Unit) {
        // Fast path FIRST: the module's classes are already loadable (fused into
        // the base APK, delivered at install time, or installed locally for
        // testing) - launch directly without even touching SplitInstallManager
        // (which can throw on devices without Play services support).
        if (isClassAvailable(ACTIVITY_CLASS)) {
            launchActivity(context, text)
            onState(State.LAUNCHED)
            return
        }

        val manager = SplitInstallManagerFactory.create(context)
        if (manager.installedModules.contains(FEATURE_NAME)) {
            launchActivity(context, text)
            onState(State.LAUNCHED)
            return
        }

        val listener = object : SplitInstallStateUpdatedListener {
            override fun onStateUpdate(state: SplitInstallSessionState) {
                when (state.status()) {
                    SplitInstallSessionStatus.INSTALLED -> {
                        manager.unregisterListener(this)
                        launchActivity(context, text)
                        onState(State.LAUNCHED)
                    }
                    SplitInstallSessionStatus.FAILED,
                    SplitInstallSessionStatus.CANCELED -> {
                        manager.unregisterListener(this)
                        onState(State.FAILED)
                    }
                    else -> onState(State.DOWNLOADING)
                }
            }
        }
        manager.registerListener(listener)

        val request = SplitInstallRequest.newBuilder().addModule(FEATURE_NAME).build()
        manager.startInstall(request)
            .addOnFailureListener { e ->
                manager.unregisterListener(listener)
                Log.w(TAG, "Split install failed: ${e.message}")
                onState(State.FAILED)
            }
        onState(State.DOWNLOADING)
    }

    /** True if [className] is loadable from this APK set (any installed split).
     *  Internal so unit tests can assert the fast-path gate. */
    internal fun isClassAvailable(className: String): Boolean = try {
        Class.forName(className)
        true
    } catch (e: ClassNotFoundException) {
        false
    }

    private fun launchActivity(context: Context, text: String) {
        try {
            val activityClass = Class.forName(ACTIVITY_CLASS)
            val intent = Intent(context, activityClass).apply {
                putExtra(EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: ClassNotFoundException) {
            Log.e(TAG, "Translation activity not found — module not loaded", e)
        }
    }
}
