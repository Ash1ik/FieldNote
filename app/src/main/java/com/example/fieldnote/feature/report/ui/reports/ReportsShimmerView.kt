package com.example.fieldnote.feature.report.ui.reports

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.example.fieldnote.R

/**
 * Lightweight, zero-dependency shimmer skeleton that mirrors `item_report.xml` cards.
 *
 * Uses a single [ValueAnimator] to sweep a diagonal [LinearGradient] shader across
 * placeholder bars. Animation starts automatically while attached and visible, and
 * stops automatically when hidden or detached.
 */
class ReportsShimmerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val cardRadius = resources.getDimension(R.dimen.fn_reports_row_radius)
    private val cardStroke = resources.getDimension(R.dimen.fn_reports_card_stroke)
    private val cardPadding = resources.getDimension(R.dimen.fn_reports_space_12)
    private val cardSpacing = resources.getDimension(R.dimen.fn_reports_space_8)
    private val badgeRadius = resources.getDimension(R.dimen.fn_reports_badge_radius)

    private val titleBarHeight = 13f * density
    private val metaBarHeight = 9f * density
    private val badgeHeight = 20f * density
    private val badgeWidth = 64f * density
    private val lineGap = 8f * density
    private val barRadius = 5f * density
    private val cardHeight = (cardPadding * 2f) + titleBarHeight + lineGap + metaBarHeight + lineGap + badgeHeight

    private val titleWidthRatios = floatArrayOf(0.76f, 0.58f, 0.82f, 0.65f, 0.70f, 0.62f)
    private val rect = RectF()
    private val shaderMatrix = Matrix()
    private var shimmerShader: LinearGradient? = null
    private var shimmerProgress = 0f

    private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.fn_surface)
        style = Paint.Style.FILL
    }

    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.fn_border)
        style = Paint.Style.STROKE
        strokeWidth = cardStroke
    }

    private val shimmerBaseColor = ContextCompat.getColor(context, R.color.fn_shimmer_base)
    private val shimmerHighlightColor = ContextCompat.getColor(context, R.color.fn_shimmer_highlight)

    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = shimmerBaseColor
        style = Paint.Style.FILL
    }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { valueAnimator ->
            shimmerProgress = valueAnimator.animatedValue as Float
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0) return

        // Create a diagonal gradient spanning the view width so the highlight sweeps smoothly left-to-right.
        shimmerShader = LinearGradient(
            -w.toFloat(), 0f,
            0f, cardHeight * 0.6f,
            intArrayOf(shimmerBaseColor, shimmerHighlightColor, shimmerBaseColor),
            floatArrayOf(0.25f, 0.5f, 0.75f),
            Shader.TileMode.CLAMP,
        )
        shimmerPaint.shader = shimmerShader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val viewWidth = width.toFloat()
        if (viewWidth <= 0f || height <= 0) return

        // Shift the gradient from fully left of the view (-0) to fully past the right edge (+2 * width).
        shimmerShader?.let { shader ->
            shaderMatrix.setTranslate(shimmerProgress * viewWidth * 2f, 0f)
            shader.setLocalMatrix(shaderMatrix)
        }

        val halfStroke = cardStroke / 2f
        val contentLeft = cardPadding
        val contentRight = viewWidth - cardPadding
        val availableWidth = (contentRight - contentLeft).coerceAtLeast(0f)

        var top = 0f
        var index = 0
        while (top < height && index < titleWidthRatios.size) {
            // Card background and border matching item_report.xml.
            rect.set(halfStroke, top + halfStroke, viewWidth - halfStroke, top + cardHeight - halfStroke)
            canvas.drawRoundRect(rect, cardRadius, cardRadius, cardFillPaint)
            canvas.drawRoundRect(rect, cardRadius, cardRadius, cardStrokePaint)

            // Title placeholder bar.
            var lineTop = top + cardPadding
            val titleWidth = availableWidth * titleWidthRatios[index]
            rect.set(contentLeft, lineTop, contentLeft + titleWidth, lineTop + titleBarHeight)
            canvas.drawRoundRect(rect, barRadius, barRadius, shimmerPaint)

            // Timestamp / meta placeholder bar.
            lineTop += titleBarHeight + lineGap
            val metaWidth = availableWidth * 0.36f
            rect.set(contentLeft, lineTop, contentLeft + metaWidth, lineTop + metaBarHeight)
            canvas.drawRoundRect(rect, barRadius, barRadius, shimmerPaint)

            // Right-aligned status pill placeholder bar.
            lineTop += metaBarHeight + lineGap
            rect.set(contentRight - badgeWidth, lineTop, contentRight, lineTop + badgeHeight)
            canvas.drawRoundRect(rect, badgeRadius, badgeRadius, shimmerPaint)

            top += cardHeight + cardSpacing
            index++
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimationState()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimationState()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimationState()
    }

    private fun updateAnimationState() {
        val shouldAnimate = isAttachedToWindow && isShown && windowVisibility == VISIBLE
        if (shouldAnimate) {
            if (!animator.isRunning) animator.start()
        } else {
            animator.cancel()
        }
    }
}
