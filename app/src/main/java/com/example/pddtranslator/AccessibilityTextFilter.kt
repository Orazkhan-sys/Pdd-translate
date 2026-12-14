package com.example.pddtranslator

import java.util.Locale

/**
 * Text extraction filter: translate actual on-screen strings, not Accessibility
 * alt labels for product photos, swatches, galleries, play controls or videos.
 *
 * This runs before ML Kit so decorative ALT strings never enter the queue.
 * OCR is not used.
 */
object AccessibilityTextFilter {
    private val decorativeLabels = setOf(
        "图", "图片", "图标", "照片", "主图", "商品主图", "商品图片",
        "商品风格图", "商品款式图", "风格图", "款式图", "展示图",
        "预览图", "轮播图", "缩略图", "商品展示图", "详情图",
        "视频", "商品视频", "播放", "播放视频", "点击播放",
        "视频播放", "暂停播放", "图片预览", "查看大图", "查看图片",
        "点击查看大图", "图片轮播", "图片列表"
    )

    // Examples: 商品风格图1, 主图2/6, 视频3, 缩略图12.
    private val numberedMediaLabel = Regex(
        "^(?:商品)?(?:主|详情|风格|款式|展示|预览|轮播)?" +
            "(?:图片|视频|照片|图|缩略图)(?:[0-9一二三四五六七八九十]+(?:/[0-9]+)?)?$"
    )
    private val mediaResourceId = Regex(
        "(?:^|_)(?:img|image|pic|photo|thumb|thumbnail|poster|" +
            "cover|video|gallery|carousel|banner|icon|play)(?:_|$)"
    )

    private val cyrillic = Regex("[\u0400-\u04FF]")

    private fun compact(value: String): String =
        value.trim().replace(Regex("[\\s·•：:，,。.!！()（）\\[\\]]+"), "")

    private fun mediaDescription(value: String, descriptionOnly: Boolean): Boolean {
        val s = compact(value)
        if (s in decorativeLabels || numberedMediaLabel.matches(s)) return true
        // "Style" and "Play" should be omitted when they are ALT-only labels.
        if (descriptionOnly && s in setOf("风格", "商品风格", "款式", "播放按钮", "视频按钮")) return true
        // English ALT text must not turn into floating Russian product-image labels.
        val english = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        if (descriptionOnly && (english in setOf(
                "style", "style image", "product image", "product photo",
                "product picture", "play", "play video", "video",
                "thumbnail", "cover image", "gallery", "product style image",
                "product details image", "product video", "banner"
            ) || Regex("""^(?:product |style |detail |cover )?(?:image|photo|picture|video|thumbnail)\s*[0-9]+(?:/[0-9]+)?$""").matches(english))
        ) return true
        return false
    }

    private fun mediaClass(className: String): Boolean {
        val name = className.lowercase(Locale.ROOT)
        return name.contains("imageview") || name.contains("imagebutton") ||
            name.contains("videoview") || name.contains("textureview") ||
            name.contains("surfaceview")
    }

    /**
     * The className and resourceId come from AccessibilityNodeInfo.
     * Width/height are the clipped visible bounds in screen pixels.
     */
    fun candidate(
        text: String,
        description: String,
        className: String,
        resourceId: String,
        childCount: Int,
        width: Int,
        height: Int,
        density: Float
    ): String? {
        val actualText = text.trim()
        val descriptionOnly = actualText.isEmpty()
        val source = if (!descriptionOnly) actualText
            else if (childCount == 0) description.trim()
            else {
                // Pinduoduo sometimes exposes a short search badge only as
                // the contentDescription of a small ViewGroup. Accept only
                // standalone commerce phrases in a badge-sized rectangle.
                // Never use a parent card's large ALT description as an overlay.
                val d = description.trim()
                val dp = density.coerceAtLeast(0.5f)
                val badgeSize = width / dp in 35f..350f && height / dp in 8f..72f
                if (badgeSize && SearchBadgeClassifier.isWholeBadge(d)) d else return null
            }

        if (source.isEmpty() || !TranslationRouter.isTranslatable(source)) return null
        // Short strings that mix Cyrillic with ideographs are user names ("Анна 安娜").
        // Translating them gives "Анна Анна", so leave names alone.
        if (cyrillic.containsMatchIn(source) && source.length <= 30) return null
        if (mediaDescription(source, descriptionOnly)) return null
        if (descriptionOnly) {
            // Images/videos frequently expose accessibility descriptions even
            // though there is no corresponding visible string to cover.
            if (mediaClass(className)) return null
            val id = resourceId.substringAfterLast('/').lowercase(Locale.ROOT)
            if (mediaResourceId.containsMatchIn(id)) return null
            val dp = density.coerceAtLeast(0.5f)
            // A big image/card should never be covered by its entire ALT label.
            if (width / dp >= 160f && height / dp >= 145f) return null
        }
        return source
    }
}
