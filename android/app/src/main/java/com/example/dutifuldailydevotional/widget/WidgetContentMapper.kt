package com.example.dutifuldailydevotional.widget

import com.example.dutifuldailydevotional.model.Devotional

enum class WidgetLayoutKind { DISCREET, SMALL, MEDIUM }

data class WidgetContent(
    val layoutKind: WidgetLayoutKind,
    val theme: String,
    val passage: String? = null,
    val reference: String? = null,
)

object WidgetContentMapper {
    const val WIDE_WIDTH_DP = 220

    // The user's discreet setting applies equally to home and keyguard hosts.
    @Suppress("UNUSED_PARAMETER")
    fun map(
        devotional: Devotional?,
        discreetWidget: Boolean,
        isKeyguard: Boolean,
        minWidthDp: Int,
        minHeightDp: Int,
        placeholderTitle: String,
        placeholderBody: String,
    ): WidgetContent {
        val wide = minWidthDp >= WIDE_WIDTH_DP && minHeightDp >= 100
        return when {
            devotional == null -> {
                // Use the four-line field even on small hosts. The reference fits only one line.
                val prompt = if (wide) "$placeholderTitle\n$placeholderBody" else placeholderBody
                WidgetContent(WidgetLayoutKind.DISCREET, prompt)
            }
            discreetWidget -> WidgetContent(WidgetLayoutKind.DISCREET, devotional.theme)
            wide -> WidgetContent(
                WidgetLayoutKind.MEDIUM, devotional.theme, devotional.passageText, devotional.reference,
            )
            else -> WidgetContent(WidgetLayoutKind.SMALL, devotional.theme, reference = devotional.reference)
        }
    }
}
