package com.pluginisland.bridge

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * Posts a 5-second demo ProgressStyle card with working Pause/Resume and
 * Cancel actions, so users can verify Live Updates promotion on their device.
 */
object TestCardController {
    const val ACTION_TOGGLE_PAUSE = "com.pluginisland.bridge.test.ACTION_TOGGLE_PAUSE"
    const val ACTION_CANCEL = "com.pluginisland.bridge.test.ACTION_CANCEL"

    private const val TOTAL_TICKS = 20
    private const val TICK_MS = 250L
    private const val AUTO_HIDE_MS = 3000L
    private const val TOTAL_BYTES = 5L * 1024L * 1024L
    private const val SPEED_BYTES_PER_SEC = TOTAL_BYTES / 5.0

    private val COLOR_PROGRESS = 0xFF2AABEE.toInt()
    private val COLOR_PAUSED = 0xFFFF9F0A.toInt()
    private val COLOR_DONE = 0xFF34C759.toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var running = false
    private var paused = false
    private var done = false
    private var ticks = 0

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running || done) return
            if (!paused) {
                ticks += 1
                if (ticks >= TOTAL_TICKS) {
                    done = true
                    running = false
                    postUpdate()
                    handler.postDelayed(hideRunnable, AUTO_HIDE_MS)
                    return
                }
                postUpdate()
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val hideRunnable = Runnable { stopAndCancel() }

    fun start(context: Context) {
        stopAndCancel()
        appContext = context.applicationContext
        running = true
        paused = false
        done = false
        ticks = 0
        postUpdate()
        handler.postDelayed(tickRunnable, TICK_MS)
    }

    fun onAction(context: Context, action: String?) {
        appContext = context.applicationContext
        when (action) {
            ACTION_TOGGLE_PAUSE -> {
                if (running && !done) {
                    val wasPaused = paused
                    paused = !paused
                    if (wasPaused) {
                        handler.removeCallbacks(tickRunnable)
                        handler.postDelayed(tickRunnable, TICK_MS)
                    }
                    postUpdate()
                }
            }
            ACTION_CANCEL -> stopAndCancel()
        }
    }

    private fun stopAndCancel() {
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(hideRunnable)
        appContext?.let { NotificationComposer.cancel(it, NotificationIds.TEST_CARD_ID) }
        running = false
        paused = false
        done = false
        ticks = 0
    }

    private fun postUpdate() {
        val ctx = appContext ?: return
        val pct = if (done) 100 else (ticks * 100) / TOTAL_TICKS
        val title = ctx.getString(R.string.test_transfer_title)
        val subtitle = if (done) {
            ctx.getString(R.string.test_done_subtitle)
        } else {
            val speed = String.format(Locale.US, "%.1f MB/s", SPEED_BYTES_PER_SEC / (1024.0 * 1024.0))
            val leftTicks = (TOTAL_TICKS - ticks).coerceAtLeast(0)
            val leftSec = (leftTicks + 3) / 4
            "ZIP • $pct% • $speed • ${leftSec}s ${ctx.getString(R.string.test_left)}"
        }
        val chip = if (done) ctx.getString(R.string.done) else "$pct%"
        val color = when {
            done -> COLOR_DONE
            paused -> COLOR_PAUSED
            else -> COLOR_PROGRESS
        }
        val contract = IslandContract(
            id = "test_card",
            mode = if (done) IslandMode.DONE else IslandMode.PROGRESS,
            title = title,
            subtitle = subtitle,
            chip = chip,
            progress = pct,
            max = 100,
            color = color,
            ongoing = !done,
            autoHideMs = 0L,
            keepActions = !done,
            sourceLabel = ctx.getString(R.string.app_name),
        )
        val actions = if (done) emptyList() else listOf(
            buildAction(
                ctx,
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                ctx.getString(if (paused) R.string.btn_resume else R.string.btn_pause),
                ACTION_TOGGLE_PAUSE,
                101,
            ),
            buildAction(
                ctx,
                android.R.drawable.ic_menu_close_clear_cancel,
                ctx.getString(R.string.btn_cancel),
                ACTION_CANCEL,
                102,
            ),
        )
        NotificationComposer.post(
            ctx,
            NotificationIds.TEST_CARD_ID,
            contract,
            actions,
            contentIntent(ctx),
        )
    }

    private fun buildAction(
        ctx: Context,
        iconRes: Int,
        label: String,
        action: String,
        requestCode: Int,
    ): Notification.Action {
        val intent = Intent(ctx, TestActionReceiver::class.java).setAction(action)
        val pi = PendingIntent.getBroadcast(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(iconRes, label, pi).build()
    }

    private fun contentIntent(ctx: Context): PendingIntent? {
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        } ?: return null
        return PendingIntent.getActivity(
            ctx,
            NotificationIds.TEST_CARD_ID,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
