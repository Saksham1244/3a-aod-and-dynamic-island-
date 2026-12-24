package com.glyph3a.aod.island

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Space
import android.widget.TextView
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.MainActivity
import com.glyph3a.aod.aod.AodActivity
import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.glyph.FocusTimerState
import kotlin.math.roundToInt

class DynamicIslandOverlayManager(
    private val context: Context,
    private val app: GlyphPulseApplication
) {
    private val fallbackWindowManager = context.getSystemService(WindowManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var rootCard: LinearLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var activeWindowManager: WindowManager? = null
    private var attached = false
    private var attachedAsAccessibility = false

    private data class CutoutGeometry(
        val topAlignedPx: Int,
        val offsetFromCenterX: Int,
        val holeSpacerPx: Int,
        val collapsedHeightPx: Int,
        val belowCutoutTopPx: Int
    )

    // Latest reactive inputs
    private var latestSettings = AppSettings()
    private var latestBattery = BatterySnapshot()
    private var latestBluetooth: List<BluetoothDeviceBattery> = emptyList()
    private var latestFocus = FocusTimerState()
    private var latestGlyphActive = false
    private var latestGlyphLabel = ""
    private var latestNotif: AodNotificationItem? = null
    private var latestHasOverlay = false
    private var latestInteractive = true
    private var latestKeyguardLocked = false
    private var latestAodVisible = false
    private var latestLandscape = false

    // Transient UI modes
    private var isExpanded = false
    private var isPeekingNotif = false
    private var isTorchOnFromIsland = false
    private var isSeeking = false
    private var currentRenderedMode = IslandMode.HIDDEN

    // View references
    private lateinit var collapsedRow: LinearLayout
    private lateinit var collapsedLeftWing: LinearLayout
    private lateinit var collapsedRightWing: LinearLayout
    private lateinit var collapsedArtView: ImageView
    private lateinit var collapsedLeftText: TextView
    private lateinit var collapsedHoleSpacer: Space
    private lateinit var collapsedDividerDot: TextView
    private lateinit var collapsedRightText: TextView

    private lateinit var peekBox: LinearLayout
    private lateinit var peekHeaderView: TextView
    private lateinit var peekBodyView: TextView

    private lateinit var expandedBox: LinearLayout
    private lateinit var expandedStatusView: TextView
    private lateinit var musicArtView: ImageView
    private lateinit var musicTitleView: TextView
    private lateinit var musicSubtitleView: TextView
    private lateinit var musicOpenBtn: TextView
    private lateinit var musicSeekBar: SeekBar
    private lateinit var musicElapsedView: TextView
    private lateinit var musicDurationView: TextView
    private lateinit var musicPlayPauseBtn: TextView
    private lateinit var budsStripBox: LinearLayout
    private lateinit var budsTextView: TextView
    private lateinit var btnGlyphPulse: TextView
    private lateinit var btnTorch: TextView
    private lateinit var btnFocus: TextView
    private lateinit var notifStripBox: LinearLayout
    private lateinit var notifStripText: TextView

    private val hidePeekRunnable = Runnable {
        if (isPeekingNotif) {
            isPeekingNotif = false
            renderNow()
        }
    }

    private val autoCollapseRunnable = Runnable {
        if (isExpanded) {
            collapse()
        }
    }

    private val progressTickRunnable = object : Runnable {
        override fun run() {
            val media = NotificationRepository.mediaInfo.value
            if (attached && isExpanded && media != null && media.isPlaying && !isSeeking) {
                updateProgressViews()
                handler.postDelayed(this, 1000L)
            }
        }
    }

    fun updateInputs(
        settings: AppSettings,
        battery: BatterySnapshot,
        bluetoothDevices: List<BluetoothDeviceBattery>,
        focusTimer: FocusTimerState,
        isGlyphActive: Boolean,
        glyphLabel: String,
        latestNotification: AodNotificationItem?,
        hasOverlayPermission: Boolean,
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
        isAodVisible: Boolean,
        isLandscape: Boolean
    ) {
        latestSettings = settings
        latestBattery = battery
        latestBluetooth = bluetoothDevices
        latestFocus = focusTimer
        latestGlyphActive = isGlyphActive
        latestGlyphLabel = glyphLabel
        latestNotif = latestNotification
        latestHasOverlay = hasOverlayPermission
        latestInteractive = isInteractive
        latestKeyguardLocked = isKeyguardLocked
        latestAodVisible = isAodVisible
        latestLandscape = isLandscape

        if (!isGlyphActive) {
            isTorchOnFromIsland = false
        }
        renderNow()
    }

    fun triggerNotificationPeek() {
        if (!latestSettings.dynamicIslandEnabled || !latestSettings.dynamicIslandShowNotifications) return
        if (latestNotif == null) return
        if (isExpanded) {
            renderNow()
            return
        }
        isPeekingNotif = true
        handler.removeCallbacks(hidePeekRunnable)
        handler.postDelayed(hidePeekRunnable, 4_800L)
        renderNow()
    }

    fun triggerPreviewExpand() {
        if (!latestHasOverlay) return
        isPeekingNotif = false
        isExpanded = true
        scheduleAutoCollapse()
        renderNow()
    }

    fun collapse() {
        if (!isExpanded && !isPeekingNotif) return
        isExpanded = false
        isPeekingNotif = false
        handler.removeCallbacks(autoCollapseRunnable)
        handler.removeCallbacks(progressTickRunnable)
        renderNow()
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        detachWindow()
    }

    private fun renderNow() {
        val state = DynamicIslandEngine.buildState(
            settings = latestSettings,
            battery = latestBattery,
            bluetoothDevices = latestBluetooth,
            mediaInfo = NotificationRepository.mediaInfo.value,
            focusTimer = latestFocus,
            isGlyphActive = latestGlyphActive,
            glyphModeLabel = latestGlyphLabel,
            latestNotification = latestNotif,
            hasOverlayPermission = latestHasOverlay,
            isInteractive = latestInteractive,
            isKeyguardLocked = latestKeyguardLocked,
            isAodVisible = latestAodVisible,
            isLandscape = latestLandscape,
            isExpanded = isExpanded,
            isPeekingNotification = isPeekingNotif,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )

        if (state.mode == IslandMode.HIDDEN) {
            isExpanded = false
            isPeekingNotif = false
            handler.removeCallbacks(progressTickRunnable)
            detachWindow()
            currentRenderedMode = IslandMode.HIDDEN
            return
        }

        val wantAccessibility = DynamicIslandAccessibilityService.instance != null
        if (attached && wantAccessibility != attachedAsAccessibility) {
            detachWindow()
        }

        ensureAttached(wantAccessibility)
        val root = rootCard ?: return
        val params = windowParams ?: return

        val geom = computeCutoutGeometry()
        val modeChanged = state.mode != currentRenderedMode
        if (modeChanged) {
            val transition = TransitionSet()
                .addTransition(ChangeBounds())
                .addTransition(Fade())
                .setDuration(240L)
                .setInterpolator(OvershootInterpolator(0.75f))
            runCatching { TransitionManager.beginDelayedTransition(root, transition) }
            currentRenderedMode = state.mode
        }

        applyCutoutSpacingForMode(attachedAsAccessibility, geom)
        updateWindowLayoutForMode(state.mode, params, root, attachedAsAccessibility, geom)
        applyCardStyle(root, state)

        collapsedRow.visibility = if (state.mode == IslandMode.IDLE_PILL || state.mode == IslandMode.LIVE_PILL) {
            View.VISIBLE
        } else {
            View.GONE
        }
        peekBox.visibility = if (state.mode == IslandMode.NOTIF_PEEK) View.VISIBLE else View.GONE
        expandedBox.visibility = if (state.mode == IslandMode.EXPANDED) View.VISIBLE else View.GONE

        when (state.mode) {
            IslandMode.IDLE_PILL, IslandMode.LIVE_PILL -> bindCollapsed(state)
            IslandMode.NOTIF_PEEK -> bindPeek(state)
            IslandMode.EXPANDED -> bindExpanded(state)
            IslandMode.HIDDEN -> Unit
        }

        handler.removeCallbacks(progressTickRunnable)
        if (state.mode == IslandMode.EXPANDED && state.isPlaying && state.durationMs > 0L) {
            handler.postDelayed(progressTickRunnable, 1000L)
        }
    }

    private fun bindCollapsed(state: IslandState) {
        val art = NotificationRepository.mediaInfo.value?.artworkBitmap
        if (state.hasMedia && art != null && state.activityType == IslandActivityType.MEDIA) {
            collapsedArtView.visibility = View.VISIBLE
            collapsedArtView.setImageBitmap(art)
        } else {
            collapsedArtView.visibility = View.GONE
        }

        collapsedLeftText.text = state.leftWingText
        collapsedLeftText.setTextColor(
            if (state.activityType == IslandActivityType.NONE) Color.parseColor("#D4D4DC")
            else state.accentHex
        )

        collapsedRightText.text = state.rightWingText
        collapsedRightText.setTextColor(
            if (state.activityType == IslandActivityType.CHARGING) Color.parseColor("#4ADE80")
            else Color.WHITE
        )
    }

    private fun bindPeek(state: IslandState) {
        peekHeaderView.text = "${state.notifAppName.uppercase()} • ${state.notifTitle}"
        peekBodyView.text = state.notifText.ifBlank { "New message received" }
    }

    private fun bindExpanded(state: IslandState) {
        expandedStatusView.text = state.statusSubtext

        val media = NotificationRepository.mediaInfo.value
        val art = media?.artworkBitmap
        if (art != null) {
            musicArtView.setImageBitmap(art)
            musicArtView.setPadding(0, 0, 0, 0)
        } else {
            musicArtView.setImageResource(android.R.drawable.ic_media_play)
            musicArtView.setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        if (state.hasMedia) {
            musicTitleView.text = state.trackTitle
            musicSubtitleView.text = state.trackSubtitle.ifBlank { "Playing on ${state.mediaAppName}" }
            musicOpenBtn.visibility = View.VISIBLE
            musicPlayPauseBtn.text = if (state.isPlaying) "❚❚ PAUSE" else "▶ PLAY"
        } else {
            musicTitleView.text = "Ready for Music"
            musicSubtitleView.text = "Tap ▶ to resume last player or open media app"
            musicOpenBtn.visibility = View.GONE
            musicPlayPauseBtn.text = "▶ PLAY"
        }

        updateProgressViews(state)

        if (state.budsSummary.isNotBlank()) {
            budsStripBox.visibility = View.VISIBLE
            budsTextView.text = state.budsSummary
        } else {
            budsStripBox.visibility = View.GONE
        }

        btnGlyphPulse.text = if (state.isGlyphActive && !state.isFocusRunning && !isTorchOnFromIsland) {
            "GLYPH OFF"
        } else {
            "GLYPH %"
        }
        styleActionPill(btnGlyphPulse, active = state.isGlyphActive && !isTorchOnFromIsland && !state.isFocusRunning)

        btnTorch.text = if (isTorchOnFromIsland && state.isGlyphActive) "TORCH ON" else "TORCH"
        styleActionPill(btnTorch, active = isTorchOnFromIsland && state.isGlyphActive)

        btnFocus.text = if (state.isFocusRunning) "STOP ${state.focusRemainingText}" else "25m FOCUS"
        styleActionPill(btnFocus, active = state.isFocusRunning)

        if (state.hasNotification) {
            notifStripBox.visibility = View.VISIBLE
            val snippet = listOf(state.notifTitle, state.notifText)
                .filter { it.isNotBlank() }
                .joinToString(": ")
            notifStripText.text = "[${state.notifAppName}] $snippet"
        } else {
            notifStripBox.visibility = View.GONE
        }
    }

    private fun updateProgressViews(precomputed: IslandState? = null) {
        val media = NotificationRepository.mediaInfo.value
        if (media == null || media.durationMs <= 0L) {
            musicSeekBar.isEnabled = false
            musicSeekBar.progress = 0
            musicElapsedView.text = "--:--"
            musicDurationView.text = "--:--"
            return
        }
        val posMs = precomputed?.positionMs
            ?: DynamicIslandEngine.computeTrackPositionMs(media, SystemClock.elapsedRealtime())
        val durMs = media.durationMs
        val pct = ((posMs * 100f) / durMs).toInt().coerceIn(0, 100)
        musicSeekBar.isEnabled = true
        musicSeekBar.progress = pct
        musicElapsedView.text = DynamicIslandEngine.formatDurationMs(posMs)
        musicDurationView.text = DynamicIslandEngine.formatDurationMs(durMs)
    }

    private fun ensureAttached(useAccessibility: Boolean) {
        if (attached) return
        val a11yService = if (useAccessibility) DynamicIslandAccessibilityService.instance else null
        val targetWm = a11yService?.getSystemService(WindowManager::class.java) ?: fallbackWindowManager ?: return
        val usingA11y = a11yService != null

        val geom = computeCutoutGeometry()
        val root = rootCard ?: buildRootView().also { rootCard = it }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (usingA11y) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = if (usingA11y) geom.offsetFromCenterX else 0
            y = if (usingA11y) geom.topAlignedPx else geom.belowCutoutTopPx
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }

        runCatching {
            targetWm.addView(root, params)
            windowParams = params
            activeWindowManager = targetWm
            attachedAsAccessibility = usingA11y
            attached = true
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach Dynamic Island overlay (a11y=$usingA11y): ${err.message}")
        }
    }

    private fun detachWindow() {
        val wm = activeWindowManager ?: fallbackWindowManager
        if (!attached || wm == null) return
        rootCard?.let { view ->
            runCatching { wm.removeViewImmediate(view) }
        }
        attached = false
        attachedAsAccessibility = false
        activeWindowManager = null
        windowParams = null
    }

    private fun applyCutoutSpacingForMode(usingA11y: Boolean, geom: CutoutGeometry) {
        if (usingA11y) {
            collapsedHoleSpacer.visibility = View.VISIBLE
            val spacerLp = collapsedHoleSpacer.layoutParams
            if (spacerLp.width != geom.holeSpacerPx) {
                spacerLp.width = geom.holeSpacerPx
                collapsedHoleSpacer.layoutParams = spacerLp
            }
            val leftLp = collapsedLeftWing.layoutParams as LinearLayout.LayoutParams
            leftLp.width = 0
            leftLp.weight = 1f
            collapsedLeftWing.layoutParams = leftLp

            val rightLp = collapsedRightWing.layoutParams as LinearLayout.LayoutParams
            rightLp.width = 0
            rightLp.weight = 1f
            collapsedRightWing.layoutParams = rightLp

            collapsedDividerDot.visibility = View.GONE
            collapsedRow.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            collapsedRow.minimumHeight = geom.collapsedHeightPx
            collapsedRow.setPadding(dp(6), dp(2), dp(6), dp(2))
            peekBox.setPadding(dp(16), dp(36), dp(16), dp(12))
            expandedBox.setPadding(dp(14), dp(38), dp(14), dp(14))
        } else {
            collapsedRow.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            val leftLp = collapsedLeftWing.layoutParams as LinearLayout.LayoutParams
            leftLp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            leftLp.weight = 0f
            collapsedLeftWing.layoutParams = leftLp

            val rightLp = collapsedRightWing.layoutParams as LinearLayout.LayoutParams
            rightLp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            rightLp.weight = 0f
            collapsedRightWing.layoutParams = rightLp

            collapsedHoleSpacer.visibility = View.GONE
            collapsedDividerDot.visibility = View.VISIBLE
            collapsedRow.minimumHeight = dp(34)
            collapsedRow.setPadding(dp(12), dp(5), dp(12), dp(5))
            peekBox.setPadding(dp(16), dp(12), dp(16), dp(12))
            expandedBox.setPadding(dp(14), dp(14), dp(14), dp(14))
        }
    }

    private fun updateWindowLayoutForMode(
        mode: IslandMode,
        params: WindowManager.LayoutParams,
        root: LinearLayout,
        usingA11y: Boolean,
        geom: CutoutGeometry
    ) {
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        val targetWidth: Int
        val targetFlags: Int
        val targetX: Int
        val targetY: Int

        when (mode) {
            IslandMode.EXPANDED -> {
                targetWidth = dp(344)
                targetFlags = baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                targetX = 0
                targetY = if (usingA11y) geom.topAlignedPx else geom.belowCutoutTopPx
            }
            IslandMode.NOTIF_PEEK -> {
                targetWidth = dp(308)
                targetFlags = baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                targetX = 0
                targetY = if (usingA11y) geom.topAlignedPx else geom.belowCutoutTopPx
            }
            else -> {
                // Fixed symmetric width around selfie lens so left/right wings never push the camera gap off-center
                targetWidth = if (usingA11y) dp(104) else WindowManager.LayoutParams.WRAP_CONTENT
                targetFlags = baseFlags
                targetX = if (usingA11y) geom.offsetFromCenterX else 0
                targetY = if (usingA11y) geom.topAlignedPx else geom.belowCutoutTopPx
            }
        }

        if (params.width != targetWidth || params.flags != targetFlags || params.x != targetX || params.y != targetY) {
            params.width = targetWidth
            params.flags = targetFlags
            params.x = targetX
            params.y = targetY
            if (attached) {
                runCatching { activeWindowManager?.updateViewLayout(root, params) }
            }
        }
    }

    private fun computeCutoutGeometry(): CutoutGeometry {
        val wm = activeWindowManager ?: fallbackWindowManager ?: return CutoutGeometry(
            topAlignedPx = dp(11),
            offsetFromCenterX = 0,
            holeSpacerPx = dp(28),
            collapsedHeightPx = dp(30),
            belowCutoutTopPx = dp(50)
        )

        val metrics = wm.currentWindowMetrics
        val screenWidth = metrics.bounds.width().coerceAtLeast(1080)
        val cutout = metrics.windowInsets.displayCutout
        val rectTop = cutout?.boundingRectTop

        val pathBounds = RectF()
        val hasPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val path = cutout?.cutoutPath
            if (path != null) {
                path.computeBounds(pathBounds, true)
                pathBounds.width() > 2f && pathBounds.height() > 2f
            } else {
                false
            }
        } else {
            false
        }

        val holeCenterX = if (hasPath) pathBounds.centerX() else (screenWidth / 2f)
        val holeCenterY = if (hasPath) {
            pathBounds.centerY()
        } else if (rectTop != null && rectTop.height() > 0) {
            (rectTop.top + rectTop.bottom) / 2f
        } else {
            dp(26).toFloat()
        }
        val holeW = if (hasPath) pathBounds.width() else dp(18).toFloat()
        val holeH = if (hasPath) pathBounds.height() else dp(18).toFloat()

        val collapsedH = (holeH + dp(13)).roundToInt().coerceIn(dp(28), dp(34))
        val topAligned = (holeCenterY - collapsedH / 2f).roundToInt().coerceAtLeast(dp(4))
        val offsetFromCenterX = (holeCenterX - screenWidth / 2f).roundToInt()
        val holeSpacer = (holeW + dp(12)).roundToInt().coerceIn(dp(26), dp(38))
        val cutoutBottom = rectTop?.bottom?.takeIf { it > 0 } ?: dp(48)
        val belowCutoutTop = (cutoutBottom + dp(2)).coerceAtLeast(dp(40))

        return CutoutGeometry(
            topAlignedPx = topAligned,
            offsetFromCenterX = offsetFromCenterX,
            holeSpacerPx = holeSpacer,
            collapsedHeightPx = collapsedH,
            belowCutoutTopPx = belowCutoutTop
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildRootView(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(14).toFloat()
            clipChildren = true
            clipToPadding = true
        }

        // Collapse on outside touch or swipe-up when expanded
        var touchDownY = 0f
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        root.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> {
                    collapse()
                    true
                }
                MotionEvent.ACTION_DOWN -> {
                    touchDownY = event.rawY
                    if (isExpanded) scheduleAutoCollapse()
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val dy = event.rawY - touchDownY
                    if (isExpanded && dy < -(touchSlop * 2.5f)) {
                        collapse()
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        // 1) Collapsed Cutout Pill Row
        collapsedRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(34)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                isPeekingNotif = false
                isExpanded = true
                scheduleAutoCollapse()
                renderNow()
            }
            setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (NotificationRepository.mediaInfo.value != null) {
                    toggleMediaPlayback()
                } else {
                    toggleGlyphBattery()
                }
                true
            }
        }

        collapsedLeftWing = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        collapsedArtView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                marginEnd = dp(4)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D1D24"))
            }
            clipToOutline = true
            visibility = View.GONE
        }

        collapsedLeftText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        collapsedLeftWing.addView(collapsedArtView)
        collapsedLeftWing.addView(collapsedLeftText)

        collapsedHoleSpacer = Space(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(20))
            visibility = View.GONE
        }

        collapsedDividerDot = TextView(context).apply {
            text = " • "
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#525260"))
        }

        collapsedRightWing = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        collapsedRightText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        collapsedRightWing.addView(collapsedRightText)

        collapsedRow.addView(collapsedLeftWing)
        collapsedRow.addView(collapsedHoleSpacer)
        collapsedRow.addView(collapsedDividerDot)
        collapsedRow.addView(collapsedRightWing)

        // 2) Notification Peek Box
        peekBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            visibility = View.GONE
            setOnClickListener {
                openLatestNotification()
            }
        }
        peekHeaderView = TextView(context).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#D71921"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        peekBodyView = TextView(context).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, 0)
        }
        peekBox.addView(peekHeaderView)
        peekBox.addView(peekBodyView)

        // 3) Expanded Control Hub
        expandedBox = buildExpandedHubView()

        root.addView(collapsedRow)
        root.addView(peekBox)
        root.addView(expandedBox)
        return root
    }

    private fun buildExpandedHubView(): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            visibility = View.GONE
        }

        // Top Bar (below punch-hole)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val headerTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleLabel = TextView(context).apply {
            text = "NOTHING (3A) ISLAND"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#D71921"))
        }
        expandedStatusView = TextView(context).apply {
            text = "90% • Ready"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#D4D4DC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerTextCol.addView(titleLabel)
        headerTextCol.addView(expandedStatusView)

        val closeBtn = makeChipButton("✕", bgHex = "#1A1A22", textColor = Color.WHITE) {
            collapse()
        }
        headerRow.addView(headerTextCol)
        headerRow.addView(closeBtn)
        box.addView(headerRow)

        // Music Control Card
        val musicCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111118"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#252530"))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val trackTopRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        musicArtView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(10)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1C1C24"))
                cornerRadius = dp(12).toFloat()
            }
            clipToOutline = true
            setOnClickListener { openMediaPlayer() }
        }
        val trackMetaCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openMediaPlayer() }
        }
        musicTitleView = TextView(context).apply {
            textSize = 13f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        musicSubtitleView = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#9494A0"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        trackMetaCol.addView(musicTitleView)
        trackMetaCol.addView(musicSubtitleView)

        musicOpenBtn = makeChipButton("APP", bgHex = "#1E1E26", textColor = Color.parseColor("#D4D4DC")) {
            openMediaPlayer()
        }
        trackTopRow.addView(musicArtView)
        trackTopRow.addView(trackMetaCol)
        trackTopRow.addView(musicOpenBtn)
        musicCard.addView(trackTopRow)

        musicSeekBar = SeekBar(context).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(Color.parseColor("#D71921"))
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#2A2A35"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val dur = NotificationRepository.mediaInfo.value?.durationMs ?: 0L
                        if (dur > 0L) {
                            musicElapsedView.text = DynamicIslandEngine.formatDurationMs((dur * progress) / 100L)
                        }
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isSeeking = true
                    scheduleAutoCollapse()
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    isSeeking = false
                    val dur = NotificationRepository.mediaInfo.value?.durationMs ?: 0L
                    if (dur > 0L && seekBar != null) {
                        val targetMs = (dur * seekBar.progress) / 100L
                        NotificationRepository.mediaControlDelegate?.seekTo(targetMs)
                    }
                    scheduleAutoCollapse()
                }
            })
        }
        musicCard.addView(musicSeekBar)

        val timeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        musicElapsedView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#9494A0"))
        }
        musicDurationView = TextView(context).apply {
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#9494A0"))
        }
        timeRow.addView(musicElapsedView)
        timeRow.addView(musicDurationView)
        musicCard.addView(timeRow)

        // Media + Volume transport bar
        val transportRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val prevBtn = makeEqualActionPill("⏮", "#1B1B24", Color.WHITE) {
            scheduleAutoCollapse()
            skipPrevMedia()
        }
        musicPlayPauseBtn = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.6f).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
            }
            gravity = Gravity.CENTER
            text = "▶ PLAY"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D71921"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                scheduleAutoCollapse()
                toggleMediaPlayback()
            }
        }
        val nextBtn = makeEqualActionPill("⏭", "#1B1B24", Color.WHITE) {
            scheduleAutoCollapse()
            skipNextMedia()
        }
        val volDownBtn = makeEqualActionPill("🔉-", "#1B1B24", Color.parseColor("#D4D4DC")) {
            scheduleAutoCollapse()
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
        }
        val volUpBtn = makeEqualActionPill("🔊+", "#1B1B24", Color.parseColor("#D4D4DC")) {
            scheduleAutoCollapse()
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
        }

        transportRow.addView(prevBtn)
        transportRow.addView(musicPlayPauseBtn)
        transportRow.addView(nextBtn)
        transportRow.addView(volDownBtn)
        transportRow.addView(volUpBtn)
        musicCard.addView(transportRow)
        box.addView(musicCard)

        // Connected Nothing / CMF Buds & BT Battery Strip
        budsStripBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111118"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#252530"))
            }
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            visibility = View.GONE
            setOnClickListener {
                scheduleAutoCollapse()
                app.bluetoothBatteryRepository.refresh(forceNothingSpp = true)
            }
        }
        budsTextView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#4ADE80"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val syncBtLabel = TextView(context).apply {
            text = "↻ SYNC"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#FF6B2B"))
        }
        budsStripBox.addView(budsTextView)
        budsStripBox.addView(syncBtLabel)
        box.addView(budsStripBox)

        // Quick Features Row 1 (Glyph Battery, Glyph Torch, Focus Timer)
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        btnGlyphPulse = makeEqualActionPill("GLYPH %", "#14141B", Color.WHITE) {
            scheduleAutoCollapse()
            toggleGlyphBattery()
        }
        btnTorch = makeEqualActionPill("TORCH", "#14141B", Color.WHITE) {
            scheduleAutoCollapse()
            toggleGlyphTorch()
        }
        btnFocus = makeEqualActionPill("25m FOCUS", "#14141B", Color.WHITE) {
            scheduleAutoCollapse()
            toggleFocusTimer()
        }
        row1.addView(btnGlyphPulse)
        row1.addView(btnTorch)
        row1.addView(btnFocus)
        box.addView(row1)

        // Quick Features Row 2 (Lock AOD, Mute Audio, Open App)
        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnAod = makeEqualActionPill("AOD NOW", "#14141B", Color.parseColor("#D4D4DC")) {
            collapse()
            AodActivity.launchPreview(context)
        }
        val btnMute = makeEqualActionPill("MUTE", "#14141B", Color.parseColor("#D4D4DC")) {
            scheduleAutoCollapse()
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        }
        val btnApp = makeEqualActionPill("OPEN APP", "#14141B", Color.parseColor("#D4D4DC")) {
            collapse()
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { context.startActivity(intent) }
        }
        row2.addView(btnAod)
        row2.addView(btnMute)
        row2.addView(btnApp)
        box.addView(row2)

        // Latest Filtered Message Bar
        notifStripBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111118"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#252530"))
            }
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            visibility = View.GONE
            setOnClickListener { openLatestNotification() }
        }
        notifStripText = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            textSize = 11f
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val openNotifLabel = TextView(context).apply {
            text = "OPEN →"
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#D71921"))
        }
        notifStripBox.addView(notifStripText)
        notifStripBox.addView(openNotifLabel)
        box.addView(notifStripBox)

        return box
    }

    private fun makeChipButton(text: String, bgHex: String, textColor: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textColor)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
        }
    }

    private fun makeEqualActionPill(
        label: String,
        bgHex: String,
        textColor: Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            gravity = Gravity.CENTER
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#252530"))
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
        }
    }

    private fun styleActionPill(view: TextView, active: Boolean) {
        view.background = GradientDrawable().apply {
            setColor(Color.parseColor(if (active) "#2A1216" else "#14141B"))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), Color.parseColor(if (active) "#D71921" else "#252530"))
        }
        view.setTextColor(if (active) Color.parseColor("#FF7A80") else Color.WHITE)
    }

    private fun applyCardStyle(root: LinearLayout, state: IslandState) {
        val radiusDp = if (state.mode == IslandMode.EXPANDED || state.mode == IslandMode.NOTIF_PEEK) 28 else 22
        val strokeColor = when (state.mode) {
            IslandMode.LIVE_PILL, IslandMode.NOTIF_PEEK -> state.accentHex and 0x00FFFFFF or (0x80 shl 24)
            else -> Color.parseColor("#282834")
        }
        root.background = GradientDrawable().apply {
            setColor(Color.parseColor("#060609"))
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    private fun toggleMediaPlayback() {
        val delegate = NotificationRepository.mediaControlDelegate
        if (delegate != null) {
            delegate.togglePlayPause()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    private fun skipNextMedia() {
        val delegate = NotificationRepository.mediaControlDelegate
        if (delegate != null) {
            delegate.skipNext()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    private fun skipPrevMedia() {
        val delegate = NotificationRepository.mediaControlDelegate
        if (delegate != null) {
            delegate.skipPrevious()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        audioManager?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun openMediaPlayer() {
        collapse()
        val delegate = NotificationRepository.mediaControlDelegate
        if (delegate != null) {
            delegate.openMediaApp()
            return
        }
        val pkg = NotificationRepository.mediaInfo.value?.packageName
        val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launch) }
    }

    private fun toggleGlyphBattery() {
        if (latestGlyphActive && !isTorchOnFromIsland && !latestFocus.isRunning) {
            app.glyphController.turnOff()
        } else {
            isTorchOnFromIsland = false
            app.glyphController.pulseBattery(
                snapshot = latestBattery,
                hasUnreadNotifications = latestNotif != null,
                settings = latestSettings,
                reason = "Island Pulse"
            )
        }
    }

    private fun toggleGlyphTorch() {
        if (isTorchOnFromIsland && latestGlyphActive) {
            isTorchOnFromIsland = false
            app.glyphController.turnOff()
        } else {
            isTorchOnFromIsland = true
            app.glyphController.startTorch(latestSettings.glyphTorchBrightness)
        }
    }

    private fun toggleFocusTimer() {
        isTorchOnFromIsland = false
        if (latestFocus.isRunning) {
            app.glyphController.stopFocusTimer()
            app.glyphController.turnOff()
        } else {
            app.glyphController.startFocusTimer(25, latestSettings.glyphBrightness)
        }
    }

    private fun openLatestNotification() {
        val notif = latestNotif ?: return
        collapse()
        val pending = notif.contentIntent
        if (pending != null) {
            runCatching {
                pending.send()
                return
            }
        }
        val launch = context.packageManager.getLaunchIntentForPackage(notif.packageName)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launch) }
        }
    }

    private fun scheduleAutoCollapse() {
        handler.removeCallbacks(autoCollapseRunnable)
        handler.postDelayed(autoCollapseRunnable, 18_000L)
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "GlyphIsland"
    }
}
