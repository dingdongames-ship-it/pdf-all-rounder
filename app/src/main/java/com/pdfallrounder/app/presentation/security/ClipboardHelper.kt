package com.pdfallrounder.app.presentation.security

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Clipboard security helper.
 *
 * Android's clipboard is shared across all apps — any app can read clipboard
 * contents. This helper:
 *
 * 1. **Auto-clears** sensitive data after a short timeout (passwords, tokens).
 * 2. **Prevents leakage** of PDF passwords and document paths.
 * 3. **API 33+**: Uses [ClipboardManager.setPrimaryClip] with
 *    [ClipDescription.EXTRA_IS_SENSITIVE] to block other apps from reading.
 */
object ClipboardHelper {

    private const val CLEAR_DELAY_MS = 60_000L // 60 seconds

    private val handler = Handler(Looper.getMainLooper())

    /**
     * Copy sensitive text to the clipboard with automatic expiry.
     *
     * On API 33+ the clip is marked as sensitive so clipboard managers
     * and other apps cannot read it. On older devices we rely on
     * time-based clearing.
     *
     * @param context Application or Activity context.
     * @param label   Human-readable label (shown in clipboard preview).
     * @param text    The sensitive text to copy.
     * @param autoClearMs  Milliseconds before auto-clearing. -1 to disable.
     */
    fun copySensitive(
        context: Context,
        label: String,
        text: String,
        autoClearMs: Long = CLEAR_DELAY_MS
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)

        // API 33+: Mark the clip as sensitive to block external reads
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description?.extras = android.os.PersistableBundle().apply {
                putBoolean("android.text.extra.IS_SENSITIVE", true)
            }
        }

        clipboard.setPrimaryClip(clip)

        // Schedule auto-clear
        if (autoClearMs > 0) {
            val runnable = Runnable { clearClipboard(context) }
            handler.removeCallbacksAndMessages(CLEAR_TOKEN)
            handler.postAtTime(runnable, CLEAR_TOKEN, android.os.SystemClock.uptimeMillis() + autoClearMs)
        }
    }

    /**
     * Immediately clear the clipboard.
     */
    fun clearClipboard(context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // Set empty clip — this clears the clipboard
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        handler.removeCallbacksAndMessages(CLEAR_TOKEN)
    }

    /** Token for removing scheduled clear callbacks. */
    private val CLEAR_TOKEN = Any()

    /**
     * Check if the clipboard currently contains text (for UI hints).
     */
    fun hasClipboardText(context: Context): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.hasPrimaryClip() &&
               clipboard.primaryClipDescription?.hasMimeType("text/plain") == true
    }

    /**
     * Get text from clipboard (returns null if empty or not text).
     */
    fun getClipboardText(context: Context): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        if (!clipboard.hasPrimaryClip()) return null
        val item = clipboard.primaryClip?.getItemAt(0) ?: return null
        return item.text?.toString()
    }
}
