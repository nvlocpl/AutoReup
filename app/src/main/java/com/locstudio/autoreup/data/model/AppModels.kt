package com.locstudio.autoreup.data.model

enum class WatermarkMode(val label: String) {
    TEXT("Tem chữ"),
    LOGO("Logo PNG"),
    BOTH("Logo + Chữ"),
    OFF("Tắt nhãn")
}

enum class WatermarkStyle(val label: String, val badgeTag: String) {
    NEON_3D_PURPLE("3D Tím Xanh", "3D Đậm"),
    FIRE_3D_BLOCK("3D Lửa Cháy", "Rực lửa"),
    NEON_CYAN_PINK("Neon Cyber", "TikTok"),
    GOLD_METALLIC_3D("Gold Hoàng Gia", "Sang trọng"),
    STREET_GRAFFITI("Graffiti Phố", "Đường phố"),
    BUBBLE_POP("Tròn Nổi Bật", "Cute Pop"),
    SCRIPT_NEON("Thư Pháp Uốn", "Cọ mềm"),
    PATTAYA_GLOW("Cọ Phát Sáng", "Xanh băng"),
    ELEGANT_SIGNATURE("Chữ Ký Đậm", "Nghệ thuật"),
    CUTE_MALI("Viết Tay Cute", "Dễ thương"),
    SPORT_ITALIC("Nghiêng Tốc Độ", "Thể thao"),
    CLEAN_MINIMAL("Trắng Tối Giản", "Sạch nét"),
    NEO_PILL("Tem Đóng Khung", "Nền tối"),
    RETRO_SLAB_STAMP("Biển Hiệu Đỏ", "Đóng dấu")
}

enum class WatermarkSubStyle(val label: String, val badgeTag: String) {
    NEON_BRUSH_GREEN("Cọ Neon Xanh", "Cọ mềm"),
    PATTAYA_CYAN("Cọ Phát Sáng", "Xanh băng"),
    MARKER_SUNSET("Bút Lông Nghệ", "Hoàng hôn"),
    CUTE_HANDWRITTEN("Viết Tay Cute", "Dễ thương"),
    ELEGANT_CURSIVE("Chữ Ký Thanh", "Sang trọng"),
    GRAFFITI_TAG("Ký Đường Phố", "Đường phố"),
    TECH_MONO_TAG("Thẻ Công Nghệ", "Hiện đại"),
    SUBTITLE_BADGE("Tem Nền Tối", "Dễ đọc")
}

enum class WatermarkPosition(
    val label: String,
    val shortLabel: String,
    val bgAnchorX: Float,
    val bgAnchorY: Float,
    val overlayAnchorX: Float,
    val overlayAnchorY: Float
) {
    TOP_LEFT(
        label = "Góc trên trái (Safe)",
        shortLabel = "Trên trái",
        bgAnchorX = -0.88f,
        bgAnchorY = 0.80f,
        overlayAnchorX = -1f,
        overlayAnchorY = 1f
    ),
    TOP_RIGHT(
        label = "Góc trên phải (Safe)",
        shortLabel = "Trên phải",
        bgAnchorX = 0.88f,
        bgAnchorY = 0.80f,
        overlayAnchorX = 1f,
        overlayAnchorY = 1f
    ),
    TOP_CENTER(
        label = "Giữa phía trên (Safe)",
        shortLabel = "Giữa trên",
        bgAnchorX = 0f,
        bgAnchorY = 0.82f,
        overlayAnchorX = 0f,
        overlayAnchorY = 1f
    ),
    BOTTOM_LEFT_SAFE(
        label = "Góc dưới trái (Né chữ)",
        shortLabel = "Dưới trái",
        bgAnchorX = -0.88f,
        bgAnchorY = -0.52f,
        overlayAnchorX = -1f,
        overlayAnchorY = -1f
    ),
    CENTER_SUBTLE(
        label = "Giữa khung hình (Mờ)",
        shortLabel = "Giữa video",
        bgAnchorX = 0f,
        bgAnchorY = 0f,
        overlayAnchorX = 0f,
        overlayAnchorY = 0f
    ),
    CUSTOM(
        label = "Tự kéo trên video",
        shortLabel = "Tự kéo",
        bgAnchorX = 0f,
        bgAnchorY = 0f,
        overlayAnchorX = 0f,
        overlayAnchorY = 0f
    )
}

data class AntiDupConfig(
    val enabled: Boolean = true,
    val speedMultiplier: Float = 1.03f,
    val zoomPercent: Float = 102f,
    val brightnessBoost: Float = 3f,    // HslAdjustment lightness: -20f..20f
    val contrastBoost: Float = 0.05f,   // Contrast: -0.25f..0.25f
    val saturationBoost: Float = 2f     // HslAdjustment saturation: -20f..20f
)

data class BrandConfig(
    val mode: WatermarkMode = WatermarkMode.TEXT,
    val channelName: String = "@LocShorts",
    val subText: String = "",
    val style: WatermarkStyle = WatermarkStyle.NEON_3D_PURPLE,
    val subStyle: WatermarkSubStyle = WatermarkSubStyle.NEON_BRUSH_GREEN,
    val logoPath: String? = null,
    val position: WatermarkPosition = WatermarkPosition.TOP_LEFT,
    val customCenterX: Float = 0.5f,
    val customCenterY: Float = 0.16f,
    val opacityPercent: Int = 85,
    val scalePercent: Int = 30
)

data class CaptionConfig(
    val stripOldHashtags: Boolean = true,
    val stripMentions: Boolean = false,
    val defaultHashtags: String = "#shorts #tiktok #xuhuong #viral"
)

enum class VideoFramingMode(val label: String, val description: String) {
    SMART_BLUR_DUAL(
        label = "Tối ưu YT + TikTok (Nền mờ)",
        description = "Co nhẹ 90% trên nền mờ Video Blur: chống YouTube Shorts 20:9 cắt hai bên, không viền đen xấu"
    ),
    FULL_9_16_BLUR_OTHERS(
        label = "Tràn viền 9:16",
        description = "Video 9:16 giữ tràn viền 100%; video 3:4, vuông, ngang tự thêm nền mờ 1080x1920"
    ),
    SAFE_BLACK_BOX(
        label = "Khung đen 900px",
        description = "Thu nội dung <= 900px rộng căn giữa khung 1080x1920 nền đen thuần #000000"
    )
}

data class ReupSettings(
    val antiDup: AntiDupConfig = AntiDupConfig(),
    val brand: BrandConfig = BrandConfig(),
    val caption: CaptionConfig = CaptionConfig(),
    val framingMode: VideoFramingMode = VideoFramingMode.SMART_BLUR_DUAL,
    val autoRunOnShare: Boolean = true,
    val updateRepoSlug: String = ""
)

data class AppReleaseInfo(
    val tagName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long
)

data class DownloadedVideo(
    val sourceUrl: String,
    val resolvedUrl: String,
    val localFilePath: String,
    val originalTitle: String,
    val authorHandle: String,
    val durationSec: Int,
    val providerName: String,
    val isHd: Boolean
)

data class ProcessedVideo(
    val localFilePath: String,
    val shareUriString: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val finalCaption: String,
    val isProcessed: Boolean = true,
    val savedToDevice: Boolean = false,
    val sourceFilePath: String = ""
)

data class ProcessedHistoryItem(
    val id: String,
    val createdAtMillis: Long,
    val sourceUrl: String,
    val authorHandle: String,
    val finalCaption: String,
    val outputFilePath: String,
    val shareUriString: String,
    val sourceFilePath: String = ""
)

enum class PipelineStage {
    IDLE,
    DOWNLOADING,
    DOWNLOADED,
    PROCESSING,
    READY,
    ERROR
}

enum class PublishTarget(val label: String) {
    TIKTOK("Đăng TikTok"),
    YOUTUBE_SHORTS("Đăng YouTube Shorts"),
    SYSTEM_SHARE("Chia sẻ khác")
}
