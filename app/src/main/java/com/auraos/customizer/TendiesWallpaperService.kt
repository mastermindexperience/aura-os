package com.auraos.customizer

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder

class TendiesWallpaperService : WallpaperService() {

    companion object {
        const val ACTION_RELOAD_TENDIES = "com.auraos.customizer.ACTION_RELOAD_TENDIES"
        const val ACTION_REFRESH_PREFS = "com.auraos.customizer.ACTION_REFRESH_PREFS"
        private const val TRANSITION_FRAME_INTERVAL_NS = 16_000_000L // ~60 FPS during unlock/scrub
        private const val IDLE_FRAME_INTERVAL_NS = 41_600_000L // ~24 FPS for calm particles/idle
    }

    override fun onCreateEngine(): Engine = TendiesEngine()

    inner class TendiesEngine : Engine(), Choreographer.FrameCallback {

        private var renderer: TendiesSceneRenderer? = null
        private var isVisibleNow = false
        private var isRunningLoop = false
        private var lastDrawnNanos = 0L
        private var xOffsetRatio = 0.5f
        private var touchDownY = 0f
        private var isDragging = false

        private val keyguardMgr by lazy { getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
        private val powerMgr by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }

        private val sysReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        renderer?.setState(TendiesState.SLEEP, immediate = true)
                        stopLoop()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        val locked = try { keyguardMgr.isKeyguardLocked } catch (_: Exception) { false }
                        renderer?.setState(if (locked) TendiesState.LOCKED else TendiesState.UNLOCK)
                        if (isVisibleNow) {
                            drawOneFrame(0.016f)
                            startLoopIfNeeded()
                        }
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        renderer?.setState(TendiesState.UNLOCK)
                        if (isVisibleNow) {
                            drawOneFrame(0.016f)
                            startLoopIfNeeded()
                        }
                    }
                    ACTION_RELOAD_TENDIES -> {
                        reloadScene()
                    }
                    ACTION_REFRESH_PREFS, PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        renderer?.refreshPrefs()
                        if (isVisibleNow) {
                            drawOneFrame(0.016f)
                            if (renderer?.needsContinuousRedraw() == true) startLoopIfNeeded()
                            else stopLoop()
                        }
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            reloadScene()

            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(ACTION_RELOAD_TENDIES)
                addAction(ACTION_REFRESH_PREFS)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(sysReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(sysReceiver, filter)
            }
        }

        private fun reloadScene() {
            renderer?.release()
            val scene = TendiesRepository.loadActiveScene(this@TendiesWallpaperService)
            renderer = scene?.let { TendiesSceneRenderer(this@TendiesWallpaperService, it) }
            val locked = try { keyguardMgr.isKeyguardLocked } catch (_: Exception) { false }
            renderer?.setState(if (locked) TendiesState.LOCKED else TendiesState.UNLOCK, immediate = true)
            drawOneFrame(0.016f)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawOneFrame(0.016f)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisibleNow = visible
            if (visible) {
                val interactive = try { powerMgr.isInteractive } catch (_: Exception) { true }
                val locked = try { keyguardMgr.isKeyguardLocked } catch (_: Exception) { false }
                if (interactive) {
                    renderer?.refreshPrefs()
                    renderer?.setState(if (locked) TendiesState.LOCKED else TendiesState.UNLOCK)
                    drawOneFrame(0.016f)
                    startLoopIfNeeded()
                }
            } else {
                stopLoop()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            val next = xOffset.coerceIn(0f, 1f)
            if (kotlin.math.abs(next - xOffsetRatio) > 0.002f) {
                xOffsetRatio = next
                if (isVisibleNow && !isRunningLoop) {
                    drawOneFrame(0.016f)
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent?) {
            if (event == null) return
            val locked = try { keyguardMgr.isKeyguardLocked } catch (_: Exception) { false }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchDownY = event.y
                    isDragging = locked
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isDragging) {
                        val dy = (touchDownY - event.y).coerceAtLeast(0f)
                        val ratio = (dy / 650f).coerceIn(0f, 1.05f)
                        renderer?.setScrubRatio(ratio)
                        startLoopIfNeeded()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) {
                        val dy = touchDownY - event.y
                        val stillLocked = try { keyguardMgr.isKeyguardLocked } catch (_: Exception) { false }
                        renderer?.endScrub(commitUnlock = !stillLocked || dy > 320f)
                        isDragging = false
                        startLoopIfNeeded()
                    }
                }
            }
        }

        private fun startLoopIfNeeded() {
            if (renderer?.needsContinuousRedraw() != true) {
                stopLoop()
                return
            }
            if (isRunningLoop) return
            isRunningLoop = true
            lastDrawnNanos = SystemClock.elapsedRealtimeNanos()
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stopLoop() {
            if (!isRunningLoop) return
            isRunningLoop = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunningLoop || !isVisibleNow) return
            val interactive = try { powerMgr.isInteractive } catch (_: Exception) { true }
            if (!interactive) {
                stopLoop()
                return
            }
            val r = renderer
            if (r == null) {
                stopLoop()
                return
            }
            val elapsedNs = frameTimeNanos - lastDrawnNanos
            val minIntervalNs = if (r.isTransitioning()) TRANSITION_FRAME_INTERVAL_NS else IDLE_FRAME_INTERVAL_NS
            if (elapsedNs >= minIntervalNs) {
                val dt = (elapsedNs / 1_000_000_000f).coerceIn(0.001f, 0.08f)
                lastDrawnNanos = frameTimeNanos
                drawOneFrame(dt)
                if (!r.needsContinuousRedraw()) {
                    stopLoop()
                    return
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun drawOneFrame(dtSec: Float) {
            val r = renderer ?: return
            val holder = surfaceHolder ?: return
            r.step(dtSec)
            val canvas = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) holder.lockHardwareCanvas() else holder.lockCanvas()
            } catch (_: Exception) {
                null
            } ?: return
            try {
                r.draw(canvas, canvas.width, canvas.height, xOffsetRatio)
            } finally {
                try {
                    holder.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {}
            }
        }

        override fun onDestroy() {
            stopLoop()
            try { unregisterReceiver(sysReceiver) } catch (_: Exception) {}
            renderer?.release()
            renderer = null
            super.onDestroy()
        }
    }
}
