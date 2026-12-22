package com.pluginisland.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Bundle

/**
 * Builds promoted Live Update cards from a [IslandContract].
 *
 * The composer never edits title/subtitle/chip text: every string from the
 * contract is placed into the notification verbatim. It also never creates
 * synthetic status wording or parses speed strings.
 */
object NotificationComposer {
    const val CHANNEL_ID = "island_bridge_cards"
    const val CHANNEL_NAME = "ColorOS Island Cards"
    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    private val requestPromotedOngoingMethod: java.lang.reflect.Method? by lazy {
        runCatching {
            Notification.Builder::class.java.getMethod(
                "setRequestPromotedOngoing",
                Boolean::class.javaPrimitiveType,
            )
        }.getOrNull()
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "ColorOS 16+ Live Island cards forwarded by ColorOS Island"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        contract: IslandContract,
        actions: List<Notification.Action> = emptyList(),
        contentIntent: PendingIntent? = null,
        sourceSmallIcon: Icon? = null,
        sourceLargeIcon: Icon? = null,
        timeMs: Long? = null,
    ): Notification {
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setContentTitle(contract.title)
            .setColor(contract.color)
            .setOngoing(contract.ongoing)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            // Always use the progress category for the bridge's own card,
            // including incoming-message islands. ColorOS Fluid Cloud does
            // not promote cards categorized as CATEGORY_MESSAGE (it treats
            // them as ordinary conversation notifications), while the same
            // status card with CATEGORY_PROGRESS is promoted normally.
            .setCategory(Notification.CATEGORY_PROGRESS)

        // Keep the source app's identity in the island/status bar. The source
        // notification's small icon is the same icon SystemUI would show for
        // that app, and the launcher icon is used as the expanded large icon.
        val appliedSmallIcon = sourceSmallIcon != null &&
            runCatching { builder.setSmallIcon(sourceSmallIcon) }.isSuccess
        if (!appliedSmallIcon) {
            builder.setSmallIcon(R.drawable.ic_stat_island)
        }
        if (sourceLargeIcon != null) {
            runCatching {
                builder.setLargeIcon(
                    if (contract.id == IncomingPromotion.CONTRACT_ID) {
                        avatarIcon(context, sourceLargeIcon)
                    } else {
                        toBitmapIcon(context, sourceLargeIcon)
                    },
                )
            }
        }
        if (contract.autoHideMs > 0L && contract.id != IncomingPromotion.CONTRACT_ID) {
            // SystemUI removes the card after the timeout even if the bridge
            // process is temporarily busy; the listener's handler also cancels
            // it and the plugin sends a cancel contract. Incoming cards use
            // only the listener timer: ColorOS Fluid Cloud does not promote
            // notifications carrying a system auto-timeout.
            runCatching { builder.setTimeoutAfter(contract.autoHideMs + 500L) }
        }

        if (contract.subtitle.isNotEmpty()) {
            builder.setContentText(contract.subtitle)
        }
        if (contract.id == IncomingPromotion.CONTRACT_ID) {
            // Small header label with the real message time, e.g. 14:19:55.
            builder.setSubText(
                IncomingPromotion.formatClockTime(timeMs ?: System.currentTimeMillis()),
            )
        }
        if (contract.chip.isNotEmpty()) {
            builder.setShortCriticalText(contract.chip)
        }
        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        when (contract.mode) {
            IslandMode.PROGRESS -> {
                val pct = contract.normalizedProgress
                builder.setProgress(100, pct, false)
                // Material 3 progress bar: one full-length segment tinted
                // with the transfer state color from the contract, plus a
                // thin vertical line tracker instead of the system arrow.
                builder.setStyle(
                    Notification.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgress(pct)
                        .addProgressSegment(
                            Notification.ProgressStyle.Segment(100).setColor(contract.color),
                        )
                        .setProgressTrackerIcon(
                            Icon.createWithResource(context, R.drawable.ic_progress_tracker_md3),
                        ),
                )
            }

            IslandMode.INDETERMINATE -> {
                builder.setProgress(0, 0, true)
                builder.setStyle(
                    Notification.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgressIndeterminate(true),
                )
            }

            IslandMode.DONE -> {
                builder.setProgress(100, 100, false)
                builder.setAutoCancel(true)
                builder.setStyle(
                    Notification.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgress(100)
                        .addProgressSegment(
                            Notification.ProgressStyle.Segment(100).setColor(contract.color),
                        )
                        .setProgressTrackerIcon(
                            Icon.createWithResource(context, R.drawable.ic_progress_tracker_md3),
                        ),
                )
            }

            IslandMode.TIMER -> {
                builder.setUsesChronometer(true)
                builder.setShowWhen(true)
                builder.setWhen(System.currentTimeMillis())
            }

            IslandMode.STATUS -> {
                if (contract.id == IncomingPromotion.CONTRACT_ID) {
                    // Promoted message card without any progress bar. BigTextStyle
                    // is one of the rich styles eligible for Android 16 Live
                    // Updates, so ColorOS Fluid Cloud promotes it while the card
                    // keeps Telegram's title, message, avatar and actions intact.
                    builder.setStyle(
                        Notification.BigTextStyle().bigText(contract.subtitle),
                    )
                }
            }

            IslandMode.CANCEL -> {
                // Standard style; no progress bar.
            }
        }

        if (contract.keepActions) {
            for (action in actions.take(3)) {
                // Promoted Android 16 Live Updates hide RemoteInput actions
                // (inline reply boxes are stripped by SystemUI/CDD). Keep a
                // visible standard "Reply" action on the incoming card that
                // opens the real chat instead of dropping the button.
                val outgoing = if (
                    contract.id == IncomingPromotion.CONTRACT_ID &&
                    contentIntent != null &&
                    hasRemoteInput(action)
                ) {
                    runCatching {
                        Notification.Action.Builder(
                            action.icon,
                            action.title,
                            contentIntent,
                        ).build()
                    }.getOrDefault(action)
                } else {
                    action
                }
                // Forward the original action object verbatim (icon, title and
                // PendingIntent), so the source app handles it in the background.
                builder.addAction(outgoing)
            }
        }

        // API 36.0 fallback: the framework reads this extras key on Android 16.
        val extras = Bundle().apply {
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        }
        builder.addExtras(extras)

        // API 36.1+: direct builder method when present at runtime.
        requestPromotedOngoingMethod?.let { method ->
            runCatching { method.invoke(builder, true) }
        }

        return builder.build()
    }

    /**
     * Turns the sender avatar into a plain, coloured, round bitmap. Telegram's
     * Person icon can be an adaptive bitmap; rendering that through its mask
     * produced a grey disc on black, so the real bitmap layer is used instead.
     */
    private fun avatarIcon(context: Context, icon: Icon): Icon {
        val size = 192
        val drawable = runCatching { icon.loadDrawable(context) }.getOrNull() ?: return icon
        val source: Bitmap? = when {
            drawable is BitmapDrawable -> drawable.bitmap
            drawable is AdaptiveIconDrawable && drawable.foreground is BitmapDrawable ->
                (drawable.foreground as BitmapDrawable).bitmap
            else -> null
        }?.let { bmp ->
            if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
        } ?: runCatching {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bmp))
            bmp
        }.getOrNull()
        if (source == null || source.width <= 0 || source.height <= 0) return icon
        return runCatching {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            // Centre-crop to a square so non-square avatars are not squashed.
            val side = minOf(source.width, source.height)
            val left = (source.width - side) / 2
            val top = (source.height - side) / 2
            canvas.drawBitmap(source, Rect(left, top, left + side, top + side), Rect(0, 0, size, size), paint)
            Icon.createWithBitmap(out)
        }.getOrDefault(icon)
    }


    private fun hasRemoteInput(action: Notification.Action): Boolean = runCatching {
        val method = Notification.Action::class.java.getMethod("getRemoteInputs")
        val inputs = method.invoke(action) as? Array<*>
        inputs != null && inputs.isNotEmpty()
    }.getOrDefault(false)

    /** Draws any source Icon (bitmap, resource, content) to a local bitmap. */
    private fun toBitmapIcon(context: Context, icon: Icon): Icon {
        if (runCatching { icon.type == Icon.TYPE_BITMAP }.getOrDefault(false)) return icon
        return runCatching {
            val drawable = icon.loadDrawable(context) ?: return icon
            val size = 128
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            Icon.createWithBitmap(bitmap)
        }.getOrDefault(icon)
    }

    fun post(
        context: Context,
        notificationId: Int,
        contract: IslandContract,
        actions: List<Notification.Action>,
        contentIntent: PendingIntent?,
        sourceSmallIcon: Icon? = null,
        sourceLargeIcon: Icon? = null,
        timeMs: Long? = null,
    ): Boolean {
        return try {
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm == null) {
                BridgeEventLog.append(context, "composer error: no NotificationManager")
                return false
            }
            nm.notify(
                notificationId,
                build(
                    context,
                    contract,
                    actions,
                    contentIntent,
                    sourceSmallIcon,
                    sourceLargeIcon,
                    timeMs,
                ),
            )
            true
        } catch (t: Throwable) {
            BridgeEventLog.append(
                context,
                "composer error: ${t.javaClass.simpleName}: ${t.message.orEmpty().take(80)}",
            )
            false
        }
    }

    fun cancel(context: Context, notificationId: Int) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
        }.onFailure {
            BridgeEventLog.append(context, "composer cancel error: ${it.javaClass.simpleName}")
        }
    }
}
