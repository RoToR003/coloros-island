package com.pluginisland.bridge

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/**
 * Listens to source notifications and forwards Bridge Contract v1 payloads
 * (plus optional legacy progress mirrors) as promoted Live Update cards.
 */
class IslandNotificationListener : NotificationListenerService() {

    private lateinit var prefs: BridgePreferences
    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private data class CardRecord(
        val cardKey: String,
        val notificationId: Int,
        val sourceKey: String?,
        var autoHideRunnable: Runnable? = null,
    )

    private data class CachedMessageSource(
        val source: StatusBarNotification,
        val postedAt: Long,
    )

    private data class PendingIncoming(
        val armContract: IslandContract,
        val cardKey: String,
        val createdAt: Long,
    )

    private val records = mutableMapOf<String, CardRecord>()
    private val cardBySourceKey = mutableMapOf<String, String>()
    private val appIconCache = mutableMapOf<String, Icon?>()
    private val sourceSmallIconCache = mutableMapOf<String, Icon?>()

    // The plugin sends a silent arm contract for a new incoming message.
    // Telegram's real MessagingStyle notification arrives at almost the same
    // time (before or after the arm). Cache whichever comes first briefly so
    // the real notification can be promoted verbatim into the island.
    private val recentMessageSources = mutableMapOf<String, CachedMessageSource>()
    private val pendingIncoming = mutableMapOf<String, PendingIncoming>()
    private val pendingTimeouts = mutableMapOf<String, Runnable>()

    // Removing a source notification after promoting its contract would make
    // the system report it as removed; ignore only the removals we caused.
    private val suppressedSourceRemovals = mutableMapOf<String, Long>()

    // Direct mode: signature (message count + last timestamp + text) of the last
    // message we promoted per Telegram notification key, so Telegram re-posting
    // the same notification never pops the island twice.
    private val directSignatures = mutableMapOf<String, String>()
    private val armTimeoutMs = mutableMapOf<String, Long>()
    @Volatile private var replaying = false

    companion object {
        private const val SOURCE_REMOVAL_SUPPRESS_MS = 2000L
        private const val INCOMING_SOURCE_WINDOW_MS = IncomingPromotion.SOURCE_FRESH_WINDOW_MS
        private const val INCOMING_PENDING_TIMEOUT_MS = IncomingPromotion.PENDING_WAIT_MS
        private const val ACTIVE_MESSAGE_MAX_AGE_MS = IncomingPromotion.SOURCE_FRESH_WINDOW_MS
    }

    override fun onCreate() {
        super.onCreate()
        prefs = BridgePreferences(this)
        NotificationComposer.ensureChannel(this)
        BridgeEventLog.append(this, "listener created")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        prefs = BridgePreferences(this)
        NotificationComposer.ensureChannel(this)
        BridgeEventLog.append(this, "listener connected")
        // Start from a clean slate and re-forward any currently active sources.
        cancelAllCards()
        // Re-forward progress cards, but only REMEMBER already-visible message
        // notifications: they are old and must not pop up as new islands.
        replaying = true
        try {
            runCatching {
                activeNotifications?.forEach { sbn -> onNotificationPosted(sbn) }
            }
        } finally {
            replaying = false
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val source = sbn ?: return
        val pkg = source.packageName ?: return
        if (pkg == packageName) return // never process our own cards
        val notification = source.notification ?: return
        val settings = prefs.snapshot()

        if (!settings.enabled) {
            cancelAllCards()
            return
        }

        val extras = notification.extras
        val contract = islandContractFromBundle(extras)
        if (contract == null && (pkg == BridgePolicy.AYUGRAM_PACKAGE || pkg == BridgePolicy.EXTERAGRAM_PACKAGE)) {
            BridgeEventLog.append(
                this,
                "post ${shortPackage(pkg)} id=${source.id} cat=${notification.category} " +
                    "flags=${notification.flags} title=${shortLog(extras?.getCharSequence(Notification.EXTRA_TITLE))} " +
                    "messages=${extras?.containsKey(Notification.EXTRA_MESSAGES) == true} " +
                    "msg=${isMessageNotification(notification)}",
            )
        }

        if (contract != null) {
            val cardKey = "$pkg:${contract.id}"
            if (contract.mode == IslandMode.CANCEL) {
                BridgeEventLog.append(this, "cancel ${shortPackage(pkg)} ${contract.id}")
                clearPendingIncoming(cardKey)
                cancelCard(cardKey)
                // Remove the plugin's silent cancel-contract notification too;
                // otherwise it can linger as an empty card if cleanup stalls.
                source.key?.let { suppressSourceNotification(it) }
                return
            }
            if (!BridgePolicy.shouldAcceptContract(pkg, packageName, settings)) {
                clearPendingIncoming(cardKey)
                cancelCard(cardKey)
                return
            }
            if (IncomingPromotion.isIncomingContract(contract)) {
                handleIncomingArm(source, contract, cardKey)
                return
            }
            postContractCard(source, contract, cardKey, suppressSource = true)
            return
        }

        // Promote the real Telegram message notification directly. It is
        // never recreated from plugin data: title, body, avatar, actions and
        // content intent all come from Telegram's own notification.
        if (!isMessageNotification(notification) &&
            (pkg == BridgePolicy.AYUGRAM_PACKAGE || pkg == BridgePolicy.EXTERAGRAM_PACKAGE)
        ) {
            BridgeEventLog.append(
                this,
                "skip non-message ${shortPackage(pkg)} id=${source.id} " +
                    "groupSummary=${notification.flags and Notification.FLAG_GROUP_SUMMARY != 0} " +
                    "progress=${extras?.containsKey(Notification.EXTRA_PROGRESS_MAX) == true} " +
                    "ongoing=${notification.flags and Notification.FLAG_ONGOING_EVENT != 0}",
            )
        }
        if (BridgePolicy.shouldAcceptContract(pkg, packageName, settings) &&
            isMessageNotification(notification)
        ) {
            if (settings.incomingDirect && BridgePolicy.isTelegramClient(pkg)) {
                handleDirectIncoming(source, notification)
                return
            }
            val pending = consumePendingIncoming(pkg)
            if (pending != null) {
                BridgeEventLog.append(this, "real message matched pending arm")
                promoteIncoming(pending.armContract, pending.cardKey, source)
                return
            }
            rememberMessageSource(source)
        }

        if (!BridgePolicy.shouldMirrorGeneric(pkg, packageName, settings)) return
        handleGenericNotification(source, notification)
    }

    private fun handleGenericNotification(source: StatusBarNotification, notification: Notification) {
        val extras = notification.extras
        // Never mirror notifications that are already Live Updates (music,
        // browser, charging, etc.) or that explicitly ask to be promoted:
        // otherwise the bridge duplicates them as its own progress cards and
        // ColorOS throws all of them into the Fluid Cloud stack.
        if (notification.flags and Notification.FLAG_PROMOTED_ONGOING != 0) return
        if (extras?.getBoolean("android.requestPromotedOngoing", false) == true) return
        val max = extras?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val progress = extras?.getInt(Notification.EXTRA_PROGRESS, 0) ?: 0
        val indeterminate = extras?.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) ?: false
        // Android 16 can include zero-valued progress extras on ordinary
        // notifications. Only mirror notifications with real progress;
        // otherwise every message/notification gets duplicated.
        val hasProgress = GenericMirror.isProgressNotification(progress, max, indeterminate)
        if (!hasProgress) return

        val tag = source.tag
        val sourceId = if (tag != null) "${source.id}:$tag" else "${source.id}"
        val label = appLabel(source.packageName)
        val input = GenericMirrorInput(
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            progress = progress,
            max = max,
            indeterminate = indeterminate,
            ongoing = source.isOngoing,
            hasProgress = hasProgress,
        )
        val contract = GenericMirror.toContract(
            packageName = source.packageName,
            sourceId = sourceId,
            input = input,
            fallbackTitle = label,
        ) ?: return
        postContractCard(
            source,
            contract,
            "${source.packageName}:${contract.id}",
            suppressSource = false,
        )
    }

    private fun shortPackage(pkg: String): String = pkg.substringAfterLast('.')

    private fun isMessageNotification(notification: Notification): Boolean {
        val extras: Bundle? = notification.extras
        val progressMax = extras?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val indeterminate = extras?.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false) == true
        return IncomingPromotion.shouldTreatAsMessageNotification(
            isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            isMessageCategory = notification.category == Notification.CATEGORY_MESSAGE,
            hasTitle = !extras?.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank(),
            hasProgressMax = progressMax > 0 || indeterminate,
            hasMessages = extras?.containsKey(Notification.EXTRA_MESSAGES) == true,
        )
    }

    private fun shortLog(value: Any?, max: Int = 48): String {
        val text = value?.toString()?.replace('\n', ' ')?.trim().orEmpty()
        return if (text.length > max) text.take(max) + "…" else text
    }

    private fun rememberMessageSource(source: StatusBarNotification) {
        val pkg = source.packageName ?: return
        val now = SystemClock.uptimeMillis()
        synchronized(lock) {
            recentMessageSources.entries.removeAll { now - it.value.postedAt > INCOMING_SOURCE_WINDOW_MS }
            recentMessageSources[pkg] = CachedMessageSource(source, now)
        }
    }

    /**
     * Promotes Telegram's real message notification the moment it appears. No
     * plugin signal, no timing race: if Telegram showed a notification for the
     * message (not muted, not in foreground) the island is shown too.
     */
    private fun handleDirectIncoming(source: StatusBarNotification, notification: Notification) {
        val pkg = source.packageName ?: return
        val key = source.key ?: return
        val extras: Bundle? = notification.extras
        val style = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        val messages = runCatching { style?.messages }.getOrNull().orEmpty()
        val lastTs = messages.lastOrNull()?.timestamp ?: notification.`when`
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val signature = "${messages.size}|$lastTs|$text"

        val changed = synchronized(lock) {
            if (directSignatures.size > 200) directSignatures.clear()
            directSignatures.put(key, signature) != signature
        }
        if (!changed) return
        if (replaying) return
        val age = System.currentTimeMillis() - source.postTime
        if (source.postTime > 0L && age > IncomingPromotion.DIRECT_FRESH_WINDOW_MS) {
            BridgeEventLog.append(this, "direct skip stale age=${age}ms key=$key")
            return
        }

        val timeout = synchronized(lock) { armTimeoutMs[pkg] } ?: IncomingPromotion.DEFAULT_TIMEOUT_MS
        val arm = IslandContract(
            id = IncomingPromotion.CONTRACT_ID,
            mode = IslandMode.STATUS,
            title = "",
            subtitle = "",
            chip = "",
            progress = 0,
            max = 100,
            color = IslandContract.DEFAULT_COLOR,
            ongoing = true,
            autoHideMs = timeout,
            keepActions = true,
            sourceLabel = appLabel(pkg),
        )
        BridgeEventLog.append(this, "direct promote ${shortPackage(pkg)} key=$key timeout=${timeout}ms")
        clearPendingIncoming("$pkg:${IncomingPromotion.CONTRACT_ID}")
        promoteIncoming(arm, "$pkg:${IncomingPromotion.CONTRACT_ID}", source)
    }

    private fun handleIncomingArm(
        source: StatusBarNotification,
        contract: IslandContract,
        cardKey: String,
    ) {
        val pkg = source.packageName ?: return
        if (contract.autoHideMs > 0L) {
            synchronized(lock) { armTimeoutMs[pkg] = contract.autoHideMs }
        }
        if (prefs.snapshot().incomingDirect && BridgePolicy.isTelegramClient(pkg)) {
            // Direct mode promotes the real notification itself; the arm only
            // carries the user's timeout. Just remove the silent arm.
            source.key?.let { suppressSourceNotification(it) }
            return
        }
        BridgeEventLog.append(this, "arm ${shortPackage(pkg)} timeout=${contract.autoHideMs}ms")
        source.key?.let { suppressSourceNotification(it) }
        val now = SystemClock.uptimeMillis()
        clearPendingIncoming(cardKey)

        // Ordering A: the real Telegram notification was posted first.
        val cached = synchronized(lock) {
            val item = recentMessageSources[pkg]
            if (item == null) {
                null
            } else if (now - item.postedAt <= INCOMING_SOURCE_WINDOW_MS &&
                item.source.notification?.let { isMessageNotification(it) } == true
            ) {
                recentMessageSources.remove(pkg)
                item.source
            } else {
                if (now - item.postedAt > INCOMING_SOURCE_WINDOW_MS) {
                    recentMessageSources.remove(pkg)
                }
                null
            }
        }
        if (cached != null) {
            BridgeEventLog.append(this, "arm using cached real notification")
            promoteIncoming(contract, cardKey, cached)
            return
        }

        // Ordering A2: the real notification is already active but its
        // onNotificationPosted callback was filtered or arrived earlier.
        val active = findActiveMessageSource(pkg)
        if (active != null) {
            BridgeEventLog.append(this, "arm using active real notification")
            promoteIncoming(contract, cardKey, active)
            return
        }

        // Ordering B: the arm arrived first; wait briefly for Telegram's
        // notification. If none appears, show nothing.
        BridgeEventLog.append(this, "arm waiting for real notification")
        val pending = PendingIncoming(contract, cardKey, now)
        val runnable = Runnable { onIncomingPendingTimeout(cardKey) }
        synchronized(lock) {
            pendingIncoming[cardKey] = pending
            pendingTimeouts.put(cardKey, runnable)?.let { handler.removeCallbacks(it) }
        }
        handler.postDelayed(runnable, INCOMING_PENDING_TIMEOUT_MS)
    }

    private fun findActiveMessageSource(pkg: String): StatusBarNotification? {
        val active = runCatching { activeNotifications }.getOrNull() ?: return null
        val nowWall = System.currentTimeMillis()
        return active.asSequence()
            .filter { it.packageName == pkg }
            .filter { it.notification?.let { notification -> isMessageNotification(notification) } == true }
            .filter { sbn ->
                IncomingPromotion.isFreshSource(nowWall - sbn.postTime)
            }
            .maxByOrNull { it.postTime }
    }

    private fun consumePendingIncoming(packageName: String): PendingIncoming? =
        clearPendingIncoming("$packageName:${IncomingPromotion.CONTRACT_ID}")

    private fun clearPendingIncoming(cardKey: String): PendingIncoming? =
        synchronized(lock) {
            pendingTimeouts.remove(cardKey)?.let { handler.removeCallbacks(it) }
            pendingIncoming.remove(cardKey)
        }

    private fun onIncomingPendingTimeout(cardKey: String) {
        val pending = synchronized(lock) {
            pendingTimeouts.remove(cardKey)
            pendingIncoming.remove(cardKey)
        } ?: return
        BridgeEventLog.append(this, "pending timeout key=$cardKey (no real notification)")
        // Telegram's configured notification was suppressed (muted chat,
        // foreground, own outgoing message, etc.) or never appeared: do not
        // fabricate an island. Do NOT cancel the card key here: a previous
        // message's card may still be visible and nothing was posted for
        // this arm.
    }

    private fun promoteIncoming(
        armContract: IslandContract,
        cardKey: String,
        source: StatusBarNotification,
    ) {
        val pkg = source.packageName ?: return
        val notification = source.notification ?: return
        val extras: Bundle? = notification.extras
        val messagingStyle = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        val messages = runCatching { messagingStyle?.messages }.getOrNull().orEmpty()

        val title = firstNonBlank(
            extras?.getCharSequence(Notification.EXTRA_TITLE),
            extras?.getCharSequence(Notification.EXTRA_TITLE_BIG),
            messagingStyle?.conversationTitle,
            messages.lastOrNull()?.person?.name,
        ) ?: ""
        val body = firstNonBlank(
            extras?.getCharSequence(Notification.EXTRA_TEXT),
            extras?.getCharSequence(Notification.EXTRA_BIG_TEXT),
            messagesText(messages),
            notification.tickerText,
        ) ?: ""

        val effective = IncomingPromotion.buildCardContract(
            arm = armContract,
            title = title,
            body = body,
            fallbackTitle = appLabel(pkg),
        )
        val avatar = messagingPersonIcon(messagingStyle, messages)
            ?: extractSourceLargeIcon(notification)
        val actions = notification.actions?.filterNotNull()?.toList() ?: emptyList()
        BridgeEventLog.append(
            this,
            "promote id=${source.id} title=${shortLog(title)} body=${shortLog(body)} " +
                "msgs=${messages.size} avatar=${if (avatar != null) "yes" else "no"} " +
                "actions=${actions.size}",
        )
        if (title.isBlank()) BridgeEventLog.append(this, "promote WARN empty title")
        synchronized(lock) { recentMessageSources.remove(pkg) }
        val messageTime = messages.mapNotNull { message ->
            message.timestamp.takeIf { it > 0L }
        }.maxOrNull()
            ?: notification.`when`.takeIf { it > 0L }
            ?: source.postTime.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        postContractCard(
            source = source,
            contract = effective,
            cardKey = cardKey,
            // Never cancel Telegram's own notification: cancelling it from a
            // listener fires its deleteIntent (Telegram treats it as a user
            // dismissal and resets stacking) and removes the message from the
            // shade once the island card times out.
            suppressSource = false,
            actionsOverride = actions,
            contentIntentOverride = notification.contentIntent,
            largeIconOverride = avatar,
            timeMsOverride = messageTime,
        )
    }

    private fun messagesText(messages: List<NotificationCompat.MessagingStyle.Message>): String? {
        val text = messages.mapNotNull { message ->
            message.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }.joinToString("\n")
        return text.takeIf { it.isNotEmpty() }
    }

    private fun firstNonBlank(vararg values: Any?): String? {
        for (value in values) {
            val text = value?.toString()?.trim()
            if (!text.isNullOrEmpty()) return text
        }
        return null
    }

    /**
     * Reads the real avatar from Telegram's MessagingStyle Person. Telegram
     * puts the round-cropped sender/chat photo into the latest message's
     * Person icon, which is exactly the image SystemUI shows in the standard
     * notification.
     */
    private fun messagingPersonIcon(
        style: NotificationCompat.MessagingStyle?,
        messages: List<NotificationCompat.MessagingStyle.Message>,
    ): Icon? {
        for (message in messages.asReversed()) {
            val person = runCatching { message.person }.getOrNull() ?: continue
            val iconCompat = runCatching { person.icon }.getOrNull() ?: continue
            val icon = runCatching { iconCompat.toIcon(this) }.getOrNull()
                ?: runCatching { iconCompat.toIcon() }.getOrNull()
            if (icon != null) return icon
            val bitmap = runCatching { iconCompat.bitmap }.getOrNull()
            if (bitmap != null) return Icon.createWithBitmap(bitmap)
        }
        return null
    }

    private fun extractSourceLargeIcon(notification: Notification?): Icon? {
        if (notification == null) return null
        val extras: Bundle? = notification.extras

        // Real MessagingStyle Person avatar first.
        val style = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        if (style != null) {
            val messages = runCatching { style.messages }.getOrNull().orEmpty()
            messagingPersonIcon(style, messages)?.let { return it }
        }

        // Raw EXTRA_MESSAGES bundles (sender_person) as a fallback.
        if (extras != null) {
            iconFromMessagingExtras(extras)?.let { return it }
        }

        runCatching { notification.getLargeIcon() }.getOrNull()?.let { return it }
        @Suppress("DEPRECATION")
        val legacyLargeIcon = runCatching { notification.largeIcon }.getOrNull()
        if (legacyLargeIcon != null) return Icon.createWithBitmap(legacyLargeIcon)
        if (extras != null) {
            for (key in arrayOf(Notification.EXTRA_LARGE_ICON_BIG, Notification.EXTRA_LARGE_ICON)) {
                val bitmap = runCatching { extras.get(key) as? Bitmap }.getOrNull()
                if (bitmap != null) return Icon.createWithBitmap(bitmap)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun personFromMessageBundle(bundle: Bundle): Person? {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                bundle.getParcelable("sender_person", Person::class.java)
            }.getOrNull()?.let { return it }
        }
        return runCatching {
            bundle.get("sender_person") as? Person
        }.getOrNull() ?: runCatching {
            bundle.getParcelable("sender_person") as? Person
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun iconFromMessagingExtras(extras: Bundle): Icon? {
        val raw = runCatching { extras.get(Notification.EXTRA_MESSAGES) }.getOrNull()
            ?: runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
            ?: return null
        val items: List<Any?> = when (raw) {
            is Array<*> -> raw.toList()
            is Iterable<*> -> raw.toList()
            else -> emptyList()
        }
        for (item in items.asReversed()) {
            val bundle = item as? Bundle ?: continue
            val person = personFromMessageBundle(bundle) ?: continue
            val icon = runCatching { person.getIcon() }.getOrNull()
            if (icon != null) return icon
        }
        return null
    }

    private fun postContractCard(
        source: StatusBarNotification,
        contract: IslandContract,
        cardKey: String,
        suppressSource: Boolean,
        actionsOverride: List<Notification.Action>? = null,
        contentIntentOverride: PendingIntent? = null,
        largeIconOverride: Icon? = null,
        timeMsOverride: Long? = null,
    ) {
        val sourceNotification = source.notification ?: return
        val actions = actionsOverride
            ?: sourceNotification.actions?.filterNotNull()?.toList()
            ?: emptyList()
        val contentIntent = contentIntentOverride ?: sourceNotification.contentIntent
        val notificationId = NotificationIds.forCard(source.packageName, contract.id)
        val sourceKey = source.key
        val record = CardRecord(cardKey, notificationId, sourceKey)

        val previous = synchronized(lock) {
            val old = records.put(cardKey, record)
            if (old?.sourceKey != null && old.sourceKey != sourceKey) {
                if (cardBySourceKey[old.sourceKey] == cardKey) {
                    cardBySourceKey.remove(old.sourceKey)
                }
            }
            cardBySourceKey[sourceKey] = cardKey
            old
        }
        previous?.autoHideRunnable?.let { handler.removeCallbacks(it) }

        val largeIcon = largeIconOverride
            ?: extractSourceLargeIcon(sourceNotification)
            ?: appIcon(source.packageName)
        val posted = NotificationComposer.post(
            this,
            notificationId,
            contract,
            actions,
            contentIntent,
            sourceAppSmallIcon(source.packageName) ?: sourceNotification.smallIcon,
            largeIcon,
            timeMsOverride,
        )
        BridgeEventLog.append(
            this,
            "post card key=$cardKey nid=$notificationId mode=${contract.mode} " +
                "title=${shortLog(contract.title)} ok=$posted large=${largeIcon != null}",
        )
        if (!posted) {
            synchronized(lock) {
                if (records[cardKey] === record) {
                    records.remove(cardKey)
                    if (cardBySourceKey[sourceKey] == cardKey) {
                        cardBySourceKey.remove(sourceKey)
                    }
                }
            }
            return
        }

        // The bridge card is now the only visible notification for this
        // transfer. Remove the duplicate source notification for Bridge
        // Contract v1 cards only, so the client status bar does not show two
        // cards; legacy generic mirrors keep their original notification.
        if (suppressSource) {
            suppressSourceNotification(sourceKey)
        }

        if (contract.autoHideMs > 0L) {
            BridgeEventLog.append(this, "auto-hide in ${contract.autoHideMs}ms key=$cardKey")
            val runnable = Runnable { cancelIfCurrent(cardKey, notificationId) }
            record.autoHideRunnable = runnable
            handler.postDelayed(runnable, contract.autoHideMs)
        }
    }

    private fun suppressSourceNotification(sourceKey: String) {
        val now = SystemClock.uptimeMillis()
        synchronized(lock) {
            suppressedSourceRemovals.entries.removeAll { it.value < now }
            suppressedSourceRemovals[sourceKey] = now + SOURCE_REMOVAL_SUPPRESS_MS
        }
        val cancelled = runCatching { cancelNotification(sourceKey) }.isSuccess
        if (!cancelled) {
            BridgeEventLog.append(this, "suppress source cancel failed key=$sourceKey")
            synchronized(lock) { suppressedSourceRemovals.remove(sourceKey) }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val source = sbn ?: return
        val sourceKey = source.key ?: return
        synchronized(lock) { directSignatures.remove(sourceKey) }
        val now = SystemClock.uptimeMillis()
        val suppressed = synchronized(lock) {
            val until = suppressedSourceRemovals[sourceKey]
            when {
                until == null -> false
                now <= until -> true
                else -> {
                    suppressedSourceRemovals.remove(sourceKey)
                    false
                }
            }
        }
        if (suppressed) {
            BridgeEventLog.append(this, "source removed (suppressed) key=$sourceKey")
            return
        }
        val cardKey = synchronized(lock) { cardBySourceKey[sourceKey] }
        BridgeEventLog.append(
            this,
            "source removed key=$sourceKey card=$cardKey",
        )
        if (cardKey != null) {
            cancelCard(cardKey)
        }
    }

    private fun cancelIfCurrent(cardKey: String, notificationId: Int) {
        val isCurrent = synchronized(lock) {
            records[cardKey]?.notificationId == notificationId
        }
        if (isCurrent) {
            BridgeEventLog.append(this, "auto-hide fired key=$cardKey")
            cancelCard(cardKey)
        }
    }

    private fun cancelCard(cardKey: String) {
        val record = synchronized(lock) {
            val removed = records.remove(cardKey) ?: return@synchronized null
            if (removed.sourceKey != null && cardBySourceKey[removed.sourceKey] == cardKey) {
                cardBySourceKey.remove(removed.sourceKey)
            }
            removed
        } ?: return
        BridgeEventLog.append(this, "cancel card key=$cardKey nid=${record.notificationId}")
        record.autoHideRunnable?.let { handler.removeCallbacks(it) }
        NotificationComposer.cancel(this, record.notificationId)
    }

    private fun cancelAllCards() {
        synchronized(lock) {
            pendingIncoming.clear()
            pendingTimeouts.values.forEach { handler.removeCallbacks(it) }
            pendingTimeouts.clear()
        }
        val keys = synchronized(lock) { records.keys.toList() }
        for (key in keys) cancelCard(key)
    }

    private fun appLabel(packageName: String): String {
        return runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    /**
     * Many Telegram forks name their white notification icon `notification`
     * or `ic_notification`. Prefer that own-app icon over the generic
     * download/upload artwork used by the plugin's progress notification.
     */
    private fun sourceAppSmallIcon(packageName: String): Icon? = synchronized(sourceSmallIconCache) {
        if (sourceSmallIconCache.containsKey(packageName)) {
            return@synchronized sourceSmallIconCache[packageName]
        }
        val icon = runCatching {
            val res = packageManager.getResourcesForApplication(packageName)
            val candidates = arrayOf(
                "notification",
                "ic_notification",
                "notification_icon",
                "ic_stat_notify",
                "telegram_logo",
            )
            var found: Icon? = null
            for (name in candidates) {
                val id = res.getIdentifier(name, "drawable", packageName)
                if (id == 0) continue
                val drawable = res.getDrawable(id, null) ?: continue
                val width = 96
                val height = 96
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, width, height)
                drawable.draw(canvas)
                found = Icon.createWithBitmap(bitmap)
                break
            }
            found
        }.getOrNull()
        sourceSmallIconCache[packageName] = icon
        icon
    }

    private fun appIcon(packageName: String): Icon? = synchronized(appIconCache) {
        if (appIconCache.containsKey(packageName)) {
            return@synchronized appIconCache[packageName]
        }
        val icon = runCatching {
            val drawable = packageManager.getApplicationIcon(packageName)
            val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 108
            val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 108
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            Icon.createWithBitmap(bitmap)
        }.getOrNull()
        appIconCache[packageName] = icon
        icon
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        cancelAllCards()
        super.onDestroy()
    }
}
