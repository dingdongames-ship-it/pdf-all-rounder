package com.pdfallrounder.app.presentation

import android.app.Activity
import android.content.Context
import java.lang.ref.WeakReference
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Rate-limits and launches the Google Play in-app review flow.
 *
 * The system dialog only appears when the user is eligible and the Play Store
 * is available; [launchReviewFlow] may silently no-op — that is expected.
 * We gate it to at most one prompt per device per 30 days to avoid nagging.
 *
 * Call [maybeLaunchReview] after high-satisfaction actions (successful
 * conversions, merges, exports). [currentActivity] is maintained by
 * MainActivity's lifecycle callbacks.
 */
object InAppReviewManager {

    private const val PREFS = "in_app_review"
    private const val KEY_LAST_PROMPT_MS = "last_prompt_ms"
    private const val MIN_INTERVAL_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * The currently resumed activity, maintained by MainActivity. Held via a
     * [WeakReference] so the singleton never keeps an Activity (and its whole
     * view hierarchy) alive — the stale-activity guard in [maybeLaunchReview]
     * already prevents launching on a backgrounded/finished activity.
     */
    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    var currentActivity: Activity?
        get() = activityRef?.get()
        set(value) {
            activityRef = if (value != null) WeakReference(value) else null
        }

    /** Attempt to show the review dialog; safe to call from any thread. */
    fun maybeLaunchReview() {
        val activity = currentActivity ?: return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_PROMPT_MS, 0L)
        if (System.currentTimeMillis() - last < MIN_INTERVAL_MS) return

        val manager = ReviewManagerFactory.create(activity)
        val request = manager.requestReviewFlow()
        request.addOnCompleteListener { task ->
            // Only launch on the activity that is still current — avoids presenting
            // the dialog on a backgrounded/finished activity.
            if (task.isSuccessful && currentActivity === activity && !activity.isFinishing) {
                val reviewInfo = task.result
                val flow = manager.launchReviewFlow(activity, reviewInfo)
                flow.addOnCompleteListener { result ->
                    if (result.isSuccessful) {
                        prefs.edit().putLong(KEY_LAST_PROMPT_MS, System.currentTimeMillis()).apply()
                    }
                }
            }
        }
    }
}
