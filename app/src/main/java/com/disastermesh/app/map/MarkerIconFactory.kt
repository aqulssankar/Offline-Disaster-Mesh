package com.disastermesh.app.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.disastermesh.app.data.model.ConfidenceLevel
import com.disastermesh.app.data.model.MeshMessage
import com.disastermesh.app.data.model.MessageType
import com.disastermesh.app.security.CorroborationEngine

/**
 * Builds map pin drawables with:
 * - Type color: Red (SOS), Orange (Medical), Grey (Road Blocked), Blue (Shelter), Green (Safe)
 * - Confidence outline: Dashed (Unverified), Solid (Corroborated), Double Ring (Responder-Verified)
 */
object MarkerIconFactory {

    fun colorForType(type: MessageType): Int = when (type) {
        MessageType.SOS -> Color.parseColor("#D32F2F")
        MessageType.MEDICAL_NEED -> Color.parseColor("#F57C00")
        MessageType.ROAD_BLOCKED -> Color.parseColor("#616161")
        MessageType.SHELTER_CAPACITY -> Color.parseColor("#1976D2")
        MessageType.SAFE -> Color.parseColor("#388E3C")
        MessageType.VERIFY -> Color.parseColor("#7B1FA2")
    }

    fun shortBadgeForType(type: MessageType): String = when (type) {
        MessageType.SOS -> "SOS"
        MessageType.MEDICAL_NEED -> "MED"
        MessageType.ROAD_BLOCKED -> "RD"
        MessageType.SHELTER_CAPACITY -> "SH"
        MessageType.SAFE -> "OK"
        MessageType.VERIFY -> "VR"
    }

    fun createPinDrawable(
        context: Context,
        type: MessageType,
        confidence: ConfidenceLevel,
        clusterCount: Int = 1,
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val sizePx = (44f * density).toInt()
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outerR = sizePx * 0.43f
        val innerR = sizePx * 0.32f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorForType(type)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, innerR, fillPaint)

        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.8f * density
            if (confidence == ConfidenceLevel.UNVERIFIED) {
                pathEffect = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
            }
        }
        canvas.drawCircle(cx, cy, innerR, outlinePaint)

        if (confidence == ConfidenceLevel.RESPONDER_VERIFIED) {
            val outerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFD600")
                style = Paint.Style.STROKE
                strokeWidth = 2.6f * density
            }
            canvas.drawCircle(cx, cy, outerR, outerRing)
        } else if (confidence == ConfidenceLevel.CORROBORATED) {
            val solidRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#212121")
                style = Paint.Style.STROKE
                strokeWidth = 1.8f * density
            }
            canvas.drawCircle(cx, cy, outerR * 0.9f, solidRing)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 10.5f * density
            isFakeBoldText = true
        }
        val label = if (clusterCount > 1) "+$clusterCount" else shortBadgeForType(type)
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, cy - yOffset, textPaint)

        return BitmapDrawable(context.resources, bmp)
    }

    data class MapCluster(
        val primary: MeshMessage,
        val members: List<MeshMessage>,
    )

    /**
     * Groups nearby pins at low zoom levels (< 14.5) while keeping highest-priority pin on top.
     */
    fun clusterMessages(messages: List<MeshMessage>, zoomLevel: Double): List<MapCluster> {
        if (zoomLevel >= 14.5 || messages.size <= 1) {
            return messages.map { MapCluster(it, listOf(it)) }
        }
        val radiusMeters = when {
            zoomLevel < 11.0 -> 3000.0
            zoomLevel < 13.0 -> 1200.0
            else -> 450.0
        }
        val remaining = messages.toMutableList()
        val clusters = mutableListOf<MapCluster>()
        while (remaining.isNotEmpty()) {
            val seed = remaining.removeAt(0)
            val grouped = mutableListOf(seed)
            val iter = remaining.iterator()
            while (iter.hasNext()) {
                val candidate = iter.next()
                val dist = CorroborationEngine.haversineMeters(
                    seed.lat,
                    seed.lon,
                    candidate.lat,
                    candidate.lon,
                )
                if (dist <= radiusMeters) {
                    grouped += candidate
                    iter.remove()
                }
            }
            clusters += MapCluster(seed, grouped)
        }
        return clusters
    }
}
