package dev.jasmeetsingh.livestreaming_agora.utils



object AgoraConfig {
    val APP_ID: String = "5e4e545a232f41269b29f258e3c1b32c"

    // For testing without token server, use empty string
    // In production, generate token from your backend
    const val TOKEN: String = ""

    // Default channel name
    const val DEFAULT_CHANNEL = "test_channel"
}