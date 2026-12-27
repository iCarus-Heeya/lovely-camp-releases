package com.lovelyreader

import android.graphics.BitmapFactory
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lovelyreader.ui.video.FullscreenActions
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.lovelyreader.ui.LovelyReaderApp
import com.lovelyreader.ui.theme.LovelyReaderTheme
import com.lovelyreader.ui.video.videoFullscreenBehavior
import java.io.PrintWriter
import java.io.StringWriter

class MainActivity : ComponentActivity() {
    private val crashFile by lazy { java.io.File(filesDir, "last-startup-crash.txt") }
    private var splashScreen: androidx.core.splashscreen.SplashScreen? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenOwner: WebChromeClient? = null
    private var webBack: OnBackPressedCallback? = null
    private var originalCutoutMode: Int? = null
    private var previousBehavior: Int? = null
    private var previousOrientation: Int? = null
    @Volatile
    private var appReady = false

    fun enterVideoFullscreen(
        view: View,
        callback: WebChromeClient.CustomViewCallback,
        owner: WebChromeClient
    ) {
        // The inline fullscreen button and the provider share one window. A second
        // request must not tear down the current host or change orientation again.
        if (isFinishing || isDestroyed || fullscreenView != null || previousOrientation != null) {
            callback.onCustomViewHidden()
            return
        }
        fullscreenOwner = owner
        fullscreenCallback = callback
        val host = object : FrameLayout(this@MainActivity) {
            private val toolbar = ComposeView(context).apply {
                setContent { FullscreenActions(exit = { exitVideoFullscreen() }) }
            }
            private val hide = Runnable { toolbar.visibility = View.INVISIBLE }
            private val accessibility = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)

            init {
                setBackgroundColor(android.graphics.Color.BLACK)
                addView(view, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
                addView(toolbar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            }

            private fun showTools() {
                removeCallbacks(hide)
                toolbar.visibility = View.VISIBLE
                if (accessibility?.isTouchExplorationEnabled != true) postDelayed(hide, 4200L)
            }

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                showTools()
            }

            override fun onDetachedFromWindow() {
                removeCallbacks(hide)
                super.onDetachedFromWindow()
            }

            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) removeCallbacks(hide)
                val handled = super.dispatchTouchEvent(event)
                if (isAttachedToWindow && (event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL)) showTools()
                return handled
            }
        }
        fullscreenView = host
        webBack = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = exitVideoFullscreen()
        }.also { onBackPressedDispatcher.addCallback(this, it) }
        enterVideoImmersive()
        addContentView(host, ViewGroup.LayoutParams(-1, -1))
    }

    fun enterVideoImmersive() {
        if (previousOrientation == null) previousOrientation = requestedOrientation
        // Only overlay controls avoid the camera cutout. The picture stays centred
        // even on a display with an asymmetric left or right inset.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            if (originalCutoutMode == null) originalCutoutMode = attrs.layoutInDisplayCutoutMode
            attrs.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
        val behavior = videoFullscreenBehavior()
        requestedOrientation = if (behavior.preferLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setVideoSystemBars(hidden = behavior.hideSystemBars)
    }

    fun exitVideoImmersive() {
        requestedOrientation = previousOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        previousOrientation = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) originalCutoutMode?.let { mode ->
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = mode }
            originalCutoutMode = null
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setVideoSystemBars(hidden = false)
    }

    fun exitVideoFullscreen(notifyPage: Boolean = true, owner: WebChromeClient? = null) {
        // A provider can finish hiding after a retry has installed another WebView.
        if (owner != null && owner !== fullscreenOwner) return
        val host = fullscreenView as? FrameLayout ?: return
        fullscreenView = null
        fullscreenOwner = null
        webBack?.remove()
        webBack = null
        (host.parent as? ViewGroup)?.removeView(host)
        host.removeAllViews()
        val callback = fullscreenCallback
        fullscreenCallback = null
        exitVideoImmersive()
        if (notifyPage) callback?.onCustomViewHidden()
    }

    private fun setVideoSystemBars(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (Build.VERSION.SDK_INT < 35) WindowCompat.setDecorFitsSystemWindows(window, !hidden)
        if (hidden) {
            if (previousBehavior == null) previousBehavior = controller.systemBarsBehavior
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            previousBehavior?.let { controller.systemBarsBehavior = it }
            previousBehavior = null
        }
    }

    override fun onBackPressed() {
        if (fullscreenView != null) exitVideoFullscreen() else super.onBackPressed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        installCrashRecorder()
        if (crashFile.exists()) {
            showStartupCrashScreen(crashFile.readText())
            return
        }

        // Do not gate Android 12's system splash on Compose state. On some
        // emulator/Android 12 combinations that gate can leave the activity
        // showing a permanent blank system-splash surface. RandomSplash below
        // owns the app-level transition instead.
        splashScreen?.setKeepOnScreenCondition { false }

        val splashBitmap = decodeSplashBitmap()

        runCatching {
            setContent {
                LovelyReaderTheme {
                    LovelyReaderApp(
                        splashBitmap = splashBitmap,
                        onSplashReady = {}
                    )
                }
            }
            appReady = true
        }.onFailure { error ->
            writeCrash(error)
            showStartupCrashScreen(error.stackTraceToString())
        }
    }

    private fun decodeSplashBitmap(): android.graphics.Bitmap? {
        // Pick a random image from the splash assets each launch so the startup
        // screen feels fresh. The compressed assets are already normalized for
        // orientation and size, so decoding here is fast.
        return runCatching {
            val files = assets.list("splash")?.filter {
                it.endsWith(".png", ignoreCase = true) ||
                    it.endsWith(".jpg", ignoreCase = true) ||
                    it.endsWith(".jpeg", ignoreCase = true)
            } ?: emptyList()
            val path = files.randomOrNull()?.let { "splash/$it" } ?: return@runCatching null
            assets.open(path).use { stream -> BitmapFactory.decodeStream(stream) }
        }.getOrNull()
            ?: runCatching {
                BitmapFactory.decodeResource(resources, R.drawable.splash_window_bg)
            }.getOrNull()
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (shouldPersistStartupCrash(appReady)) writeCrash(throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrash(throwable: Throwable) {
        runCatching {
            val writer = StringWriter()
            throwable.printStackTrace(PrintWriter(writer))
            crashFile.writeText(writer.toString())
        }
    }

    private fun showStartupCrashScreen(trace: String) {
        // 立即移除启动图，避免背景干扰错误文字。
        splashScreen?.setKeepOnScreenCondition { false }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
            setBackgroundColor(android.graphics.Color.BLACK)
        }
        val title = TextView(this).apply {
            text = "启动失败记录"
            textSize = 22f
            setTextColor(android.graphics.Color.WHITE)
        }
        val message = TextView(this).apply {
            text = "上次启动时发生崩溃。请拍下这页给我，我会按堆栈修。点下面按钮可以清除记录并重试启动。"
            textSize = 16f
            setTextColor(android.graphics.Color.LTGRAY)
        }
        val retry = Button(this).apply {
            text = "清除记录并重试"
            setOnClickListener {
                crashFile.delete()
                recreate()
            }
        }
        val traceView = TextView(this).apply {
            text = trace
            textSize = 12f
            setTextColor(android.graphics.Color.GREEN)
            setPadding(0, 24, 0, 0)
        }
        content.addView(title)
        content.addView(message)
        content.addView(retry)
        content.addView(traceView)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(content)
        })
    }
}
