package com.example.voice

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import kotlin.math.abs

const val EXTRA_LAUNCH_LIVE_VOICE = "extra_launch_live_voice"

/**
 * Displays a draggable, pulsing glowing Cole AI avatar on top of the device home screen
 * or other apps using SYSTEM_ALERT_WINDOW when the user says "Hey Cole".
 */
object ColeAvatarOverlayManager {
  private val mainHandler = Handler(Looper.getMainLooper())
  private var overlayView: View? = null
  private var statusTextView: TextView? = null
  private var pulseAnimator: ValueAnimator? = null
  private val autoHideRunnable = Runnable { hideInternal() }

  fun canDrawOverlay(context: Context): Boolean =
    Settings.canDrawOverlays(context)

  fun openOverlayPermissionSettings(context: Context) {
    val intent =
      Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { context.startActivity(intent) }
  }

  /**
   * Shows or refreshes the floating Cole avatar on the home screen.
   * Returns true if the overlay was displayed, false if overlay permission is missing.
   */
  fun show(context: Context, caption: String = "Hey! I'm listening"): Boolean {
    val appContext = context.applicationContext
    if (!canDrawOverlay(appContext)) return false

    mainHandler.post {
      showInternal(appContext, caption)
    }
    return true
  }

  fun hide() {
    mainHandler.post { hideInternal() }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun showInternal(context: Context, caption: String) {
    mainHandler.removeCallbacks(autoHideRunnable)
    if (overlayView != null) {
      statusTextView?.text = caption
      mainHandler.postDelayed(autoHideRunnable, 22_000L)
      return
    }

    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val dm = context.resources.displayMetrics
    fun dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, dm).toInt()

    val layoutType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        layoutType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        x = 0
        y = dp(96f)
      }

    val root =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
      }

    val avatarContainer = FrameLayout(context)
    val orbSize = dp(104f)
    val orbView = ColeFloatingOrbView(context)
    avatarContainer.addView(orbView, FrameLayout.LayoutParams(orbSize, orbSize, Gravity.CENTER))

    // Small dismiss X badge
    val dismissBadge =
      TextView(context).apply {
        text = "×"
        setTextColor(Color.WHITE)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(220, 15, 22, 56))
            setStroke(dp(1f), Color.argb(140, 139, 92, 246))
          }
        setOnClickListener { hideInternal() }
      }
    val dismissParams =
      FrameLayout.LayoutParams(dp(28f), dp(28f), Gravity.TOP or Gravity.END).apply {
        topMargin = dp(4f)
        marginEnd = dp(4f)
      }
    avatarContainer.addView(dismissBadge, dismissParams)
    root.addView(avatarContainer)

    // Translucent midnight caption pill below the orb
    val pill =
      TextView(context).apply {
        text = caption
        setTextColor(Color.parseColor("#F1F5FF"))
        textSize = 13f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999f).toFloat()
            setColor(Color.argb(228, 13, 18, 46))
            setStroke(dp(1f), Color.argb(150, 99, 102, 241))
          }
      }
    statusTextView = pill
    val pillParams =
      LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply {
        topMargin = dp(4f)
      }
    root.addView(pill, pillParams)

    // Drag or tap to launch Live Voice chat with Cole
    var startX = 0
    var startY = 0
    var touchX = 0f
    var touchY = 0f
    var moved = false

    avatarContainer.setOnTouchListener { _, event ->
      when (event.action) {
        MotionEvent.ACTION_DOWN -> {
          startX = params.x
          startY = params.y
          touchX = event.rawX
          touchY = event.rawY
          moved = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = (event.rawX - touchX).toInt()
          val dy = (event.rawY - touchY).toInt()
          if (abs(dx) > dp(6f) || abs(dy) > dp(6f)) {
            moved = true
            params.x = startX + dx
            params.y = (startY + dy).coerceAtLeast(dp(24f))
            runCatching { wm.updateViewLayout(root, params) }
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (!moved) {
            hideInternal()
            val launch =
              Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_LAUNCH_LIVE_VOICE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
              }
            runCatching { context.startActivity(launch) }
          }
          true
        }
        else -> false
      }
    }

    pulseAnimator =
      ValueAnimator.ofFloat(0.88f, 1.08f).apply {
        duration = 1200L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { anim ->
          orbView.pulseFactor = anim.animatedValue as Float
          orbView.invalidate()
        }
        start()
      }

    val added = runCatching { wm.addView(root, params) }.isSuccess
    if (added) {
      overlayView = root
      mainHandler.postDelayed(autoHideRunnable, 22_000L)
    } else {
      pulseAnimator?.cancel()
      pulseAnimator = null
      statusTextView = null
    }
  }

  private fun hideInternal() {
    mainHandler.removeCallbacks(autoHideRunnable)
    pulseAnimator?.cancel()
    pulseAnimator = null
    val view = overlayView ?: return
    overlayView = null
    statusTextView = null
    runCatching {
      val context = view.context
      val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
      wm.removeView(view)
    }
  }
}

private class ColeFloatingOrbView(context: Context) : View(context) {
  var pulseFactor: Float = 1f

  private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val ringPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
    }
  private val wavePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
  private val wavePath = Path()

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val cx = width / 2f
    val cy = height / 2f
    val maxR = minOf(cx, cy) * 0.94f
    val orbR = maxR * 0.66f

    // Pulsing outer bloom
    glowPaint.shader =
      RadialGradient(
        cx,
        cy,
        maxR * pulseFactor,
        intArrayOf(
          Color.argb(135, 124, 58, 237),
          Color.argb(70, 59, 130, 246),
          Color.TRANSPARENT,
        ),
        floatArrayOf(0.2f, 0.65f, 1f),
        Shader.TileMode.CLAMP,
      )
    canvas.drawCircle(cx, cy, maxR * pulseFactor, glowPaint)

    // Midnight gradient orb body
    bodyPaint.shader =
      RadialGradient(
        cx - orbR * 0.25f,
        cy - orbR * 0.25f,
        orbR * 1.25f,
        intArrayOf(
          Color.parseColor("#4F46E5"),
          Color.parseColor("#1D4ED8"),
          Color.parseColor("#0B1136"),
        ),
        null,
        Shader.TileMode.CLAMP,
      )
    canvas.drawCircle(cx, cy, orbR, bodyPaint)

    // Luminous gradient outer ring
    ringPaint.strokeWidth = orbR * 0.14f
    ringPaint.shader =
      LinearGradient(
        cx - orbR,
        cy,
        cx + orbR,
        cy,
        intArrayOf(
          Color.parseColor("#C084FC"),
          Color.parseColor("#3B82F6"),
          Color.parseColor("#22D3EE"),
        ),
        null,
        Shader.TileMode.CLAMP,
      )
    canvas.drawCircle(cx, cy, orbR * 1.04f, ringPaint)

    // Inner glowing waveform mark for Cole
    val w = orbR * 1.24f
    val left = cx - w / 2f
    val h = orbR * 0.68f
    wavePath.reset()
    wavePath.moveTo(left, cy)
    wavePath.lineTo(left + w * 0.16f, cy)
    wavePath.lineTo(left + w * 0.30f, cy - h * 0.56f)
    wavePath.lineTo(left + w * 0.46f, cy + h * 0.62f)
    wavePath.lineTo(left + w * 0.62f, cy - h * 0.72f)
    wavePath.lineTo(left + w * 0.76f, cy + h * 0.40f)
    wavePath.lineTo(left + w * 0.86f, cy)
    wavePath.lineTo(left + w, cy)

    wavePaint.strokeWidth = orbR * 0.12f
    wavePaint.color = Color.WHITE
    canvas.drawPath(wavePath, wavePaint)
  }
}
