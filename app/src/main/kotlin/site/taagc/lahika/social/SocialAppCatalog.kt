package site.taagc.lahika.social

data class SocialApp(
    val name: String,
    val packageName: String
)

/**
 * Launches installed social apps only. Account reading, posting and messaging
 * require each provider's official API and user-authorized account connection.
 */
object SocialAppCatalog {
    val apps = listOf(
        SocialApp("WhatsApp", "com.whatsapp"),
        SocialApp("WhatsApp Business", "com.whatsapp.w4b"),
        SocialApp("Facebook", "com.facebook.katana"),
        SocialApp("Instagram", "com.instagram.android"),
        SocialApp("TikTok", "com.zhiliaoapp.musically"),
        SocialApp("Telegram", "org.telegram.messenger"),
        SocialApp("X", "com.twitter.android")
    )
}
