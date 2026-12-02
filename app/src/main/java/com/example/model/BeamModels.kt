package com.example.model

import kotlinx.serialization.Serializable

enum class ChannelType(
    val displayName: String,
    val protocolTag: String,
    val supportsGroup: Boolean,
    val supportsRichMedia: Boolean
) {
    SMS("SMS", "SMS", supportsGroup = true, supportsRichMedia = false),
    MMS("MMS", "MMS", supportsGroup = true, supportsRichMedia = true),
    RCS("RCS", "RCS", supportsGroup = true, supportsRichMedia = true),
    EMAIL("Email", "EMAIL", supportsGroup = true, supportsRichMedia = true),
    DISCORD("Discord", "DISCORD", supportsGroup = true, supportsRichMedia = true),
    MESSENGER("Messenger", "MESSENGER", supportsGroup = true, supportsRichMedia = true)
}

enum class InboxFilter(val label: String) {
    ALL("All"),
    SMS_MMS("SMS/MMS"),
    RCS("RCS"),
    EMAIL("Email"),
    DISCORD("Discord"),
    MESSENGER("Messenger")
}

enum class MessageDeliveryStatus(val label: String) {
    SENDING("TRANSMITTING"),
    SENT("TRANSMITTED"),
    DELIVERED("DELIVERED"),
    HANDED_TO_SYSTEM("CARRIER LINK"),
    SCHEDULED("QUEUED"),
    FAILED("FAULT")
}

enum class ScheduledBeamStatus(val label: String) {
    PENDING("ARMED"),
    AWAITING_HANDOFF("READY"),
    SENT("TRANSMITTED"),
    CANCELLED("ABORTED"),
    FAILED("FAULT")
}

@Serializable
data class RecipientInfo(
    val name: String,
    val address: String
)

@Serializable
data class AttachmentItem(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long
) {
    val isImage: Boolean
        get() = mimeType.startsWith("image/")

    val isVideo: Boolean
        get() = mimeType.startsWith("video/")

    val isAudio: Boolean
        get() = mimeType.startsWith("audio/")
}

@Serializable
data class EmailBridgeConfig(
    val emailAddress: String = "",
    val password: String = "",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 587,
    val smtpUseImplicitTls: Boolean = false,
    val imapHost: String = "imap.gmail.com",
    val imapPort: Int = 993,
    val displayName: String = "BEAM"
)

enum class EmailPreset(
    val label: String,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpImplicitTls: Boolean,
    val imapHost: String,
    val imapPort: Int
) {
    GMAIL("Gmail", "smtp.gmail.com", 587, false, "imap.gmail.com", 993),
    OUTLOOK("Outlook", "smtp.office365.com", 587, false, "outlook.office365.com", 993),
    YAHOO("Yahoo", "smtp.mail.yahoo.com", 465, true, "imap.mail.yahoo.com", 993),
    ICLOUD("iCloud", "smtp.mail.me.com", 587, false, "imap.mail.me.com", 993),
    CUSTOM("Custom", "", 587, false, "", 993)
}

data class CarrierRcsDiagnostics(
    val hasTelephony: Boolean,
    val isDefaultSmsApp: Boolean,
    val defaultSmsPackage: String?,
    val carrierName: String,
    val rcsCarrierSupported: Boolean,
    val isGoogleMessagesInstalled: Boolean,
    val isDiscordAppInstalled: Boolean,
    val isMessengerAppInstalled: Boolean
)

enum class BeamAccentPreset(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val deepContainerHex: Long
) {
    ELECTRIC_CYAN("Cyber Cyan", 0xFF00E5FF, 0xFF66F2FF, 0xFF05242C),
    PLASMA_TEAL("Matrix Teal", 0xFF00FFA3, 0xFF70FFD1, 0xFF04291E),
    ORBITAL_BLUE("Orbital Blue", 0xFF38B6FF, 0xFF8AD6FF, 0xFF072136),
    NEBULA_VIOLET("Nebula Violet", 0xFFB87BFF, 0xFFDCBAFF, 0xFF23113A),
    SOLAR_AMBER("Reactor Amber", 0xFFFFB800, 0xFFFFE07D, 0xFF2B2004),
    CRIMSON_PULSE("Redline Rose", 0xFFFF4D6D, 0xFFFF8DA1, 0xFF310B14),
    HYPER_LIME("Volt Lime", 0xFFA6FF00, 0xFFD4FF7A, 0xFF1D2B03),
    STEALTH_WHITE("Stealth Mono", 0xFFFFFFFF, 0xFFC2D1DE, 0xFF1A222B)
}

enum class BeamColorTheme(
    val label: String,
    val subtitle: String,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val cardHex: Long,
    val elevatedHex: Long,
    val outlineHex: Long,
    val gridLineHex: Long,
    val onSurfaceHex: Long,
    val onSurfaceMutedHex: Long,
    val isLight: Boolean,
    val recommendedAccent: BeamAccentPreset
) {
    OBSIDIAN_CYBER(
        label = "Obsidian Cyber",
        subtitle = "Pure black, titanium grey & electric cyan",
        backgroundHex = 0xFF030508,
        surfaceHex = 0xFF080D12,
        cardHex = 0xFF0E151D,
        elevatedHex = 0xFF16202B,
        outlineHex = 0xFF263646,
        gridLineHex = 0xFF131D27,
        onSurfaceHex = 0xFFFFFFFF,
        onSurfaceMutedHex = 0xFF8C9BA8,
        isLight = false,
        recommendedAccent = BeamAccentPreset.ELECTRIC_CYAN
    ),
    MIDNIGHT_COBALT(
        label = "Midnight Cobalt",
        subtitle = "Deep orbital navy & alloy blue surfaces",
        backgroundHex = 0xFF040917,
        surfaceHex = 0xFF091326,
        cardHex = 0xFF101D38,
        elevatedHex = 0xFF182A4E,
        outlineHex = 0xFF2B4678,
        gridLineHex = 0xFF152544,
        onSurfaceHex = 0xFFF2F7FF,
        onSurfaceMutedHex = 0xFF8EA8D1,
        isLight = false,
        recommendedAccent = BeamAccentPreset.ORBITAL_BLUE
    ),
    NEBULA_VIOLET(
        label = "Nebula Violet",
        subtitle = "Ultraviolet deep space & plasma dusk",
        backgroundHex = 0xFF080412,
        surfaceHex = 0xFF110A21,
        cardHex = 0xFF1A1132,
        elevatedHex = 0xFF261A46,
        outlineHex = 0xFF423070,
        gridLineHex = 0xFF20153C,
        onSurfaceHex = 0xFFF7F2FF,
        onSurfaceMutedHex = 0xFFA694C9,
        isLight = false,
        recommendedAccent = BeamAccentPreset.NEBULA_VIOLET
    ),
    EMERALD_MATRIX(
        label = "Emerald Matrix",
        subtitle = "Phosphor black & encrypted green telemetry",
        backgroundHex = 0xFF020906,
        surfaceHex = 0xFF06130E,
        cardHex = 0xFF0B1F17,
        elevatedHex = 0xFF122E22,
        outlineHex = 0xFF1F4E3B,
        gridLineHex = 0xFF0F2A1F,
        onSurfaceHex = 0xFFEFFFF7,
        onSurfaceMutedHex = 0xFF82B39D,
        isLight = false,
        recommendedAccent = BeamAccentPreset.PLASMA_TEAL
    ),
    CRIMSON_CARBON(
        label = "Crimson Carbon",
        subtitle = "Tactical smoked carbon & redline glow",
        backgroundHex = 0xFF0B0406,
        surfaceHex = 0xFF15090D,
        cardHex = 0xFF210F15,
        elevatedHex = 0xFF2F1720,
        outlineHex = 0xFF542838,
        gridLineHex = 0xFF2B121B,
        onSurfaceHex = 0xFFFFF4F6,
        onSurfaceMutedHex = 0xFFC4929E,
        isLight = false,
        recommendedAccent = BeamAccentPreset.CRIMSON_PULSE
    ),
    SOLAR_GRAPHITE(
        label = "Solar Graphite",
        subtitle = "Warm titanium graphite & reactor gold",
        backgroundHex = 0xFF0B0906,
        surfaceHex = 0xFF15120C,
        cardHex = 0xFF201C13,
        elevatedHex = 0xFF2D271B,
        outlineHex = 0xFF4F432C,
        gridLineHex = 0xFF272116,
        onSurfaceHex = 0xFFFFFBF2,
        onSurfaceMutedHex = 0xFFBFB193,
        isLight = false,
        recommendedAccent = BeamAccentPreset.SOLAR_AMBER
    ),
    ARCTIC_TITANIUM(
        label = "Arctic Titanium",
        subtitle = "High-contrast frosted laboratory light mode",
        backgroundHex = 0xFFEDF3F8,
        surfaceHex = 0xFFFFFFFF,
        cardHex = 0xFFE2EBF3,
        elevatedHex = 0xFFD4E1EE,
        outlineHex = 0xFF9EB5CA,
        gridLineHex = 0xFFCBD9E6,
        onSurfaceHex = 0xFF09131F,
        onSurfaceMutedHex = 0xFF475C71,
        isLight = true,
        recommendedAccent = BeamAccentPreset.ORBITAL_BLUE
    )
}

@Serializable
enum class BeamWallpaperPreset(val label: String, val subtitle: String) {
    DEFAULT_HUD("Theme HUD", "Follows active color theme"),
    CYBER_GRID("Cyber Grid", "Neon horizon wireframe"),
    AURORA_WAVE("Aurora Wave", "Layered plasma ribbons"),
    HEX_MATRIX("Hex Matrix", "Precision honeycomb mesh"),
    STARFIELD_VOID("Starfield", "Deep orbital star lattice"),
    CIRCUIT_PULSE("Circuit Bus", "Geometric trace pathways"),
    SIGNAL_RINGS("Signal Radar", "Concentric telemetry waves"),
    CUSTOM_PHOTO("Custom Photo", "Your chosen device image")
}

@Serializable
data class ChannelWallpaperConfig(
    val preset: BeamWallpaperPreset = BeamWallpaperPreset.DEFAULT_HUD,
    val customImageUri: String? = null,
    val dimAlpha: Float = 0.42f
)

enum class BeamShapeStyle(val label: String, val subtitle: String) {
    SHARP_CUT("Cyber Cut", "Signature angled corners"),
    ROUNDED_ORBIT("Soft Orbit", "Smooth rounded geometry"),
    BRUTAL_SQUARE("Zero Edge", "Razor-sharp right angles")
}

enum class BeamUiDensity(val label: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    SPACIOUS("Spacious")
}

enum class BeamToneStyle(val label: String, val description: String) {
    CYBER_CHIRP("Cyber Chirp", "Classic BEAM harmonic sweep"),
    ORBITAL_CHIME("Orbital Bell", "Crystalline high-clarity chimes"),
    RETRO_SYNTH("Retro Pulse", "Dual-note cybernetic arpeggio"),
    QUANTUM_DROP("Quantum Drop", "Crisp descending sub-harmonic ping"),
    HYPER_PING("Hyper Ping", "Telemetry sonar pulse with octave echo"),
    PLASMA_BELL("Plasma Bell", "Shimmering FM crystal resonance"),
    SOLAR_HARP("Solar Harp", "Warm ascending 3-note futuristic chord"),
    SUBSPACE_ECHO("Subspace Echo", "Deep atmospheric dual-pulse beacon"),
    CIPHER_BEEP("Cipher Data", "Tight 4-pip encrypted handshake"),
    STEALTH_CLICK("Stealth Tick", "Subtle ultra-short tactile click"),
    SILENT("Silent", "All synthesized chimes muted")
}

enum class BeamNotificationStyle(val label: String, val description: String) {
    HUD_TACTICAL("Full Tactical", "Heads-up banner with expanded message preview"),
    COMPACT_BANNER("Minimal Line", "Clean single-line alert without expansion"),
    STEALTH_PRIVATE("Stealth Private", "Hides sender & payload text on banners")
}

@Serializable
data class MessageReaction(
    val emoji: String,
    val reactorName: String = "You",
    val isFromMe: Boolean = true
)

data class BeamCustomizationConfig(
    val colorTheme: BeamColorTheme = BeamColorTheme.OBSIDIAN_CYBER,
    val accentPreset: BeamAccentPreset = BeamAccentPreset.ELECTRIC_CYAN,
    val shapeStyle: BeamShapeStyle = BeamShapeStyle.SHARP_CUT,
    val uiDensity: BeamUiDensity = BeamUiDensity.STANDARD,
    val showHudGrid: Boolean = true,
    val toneStyle: BeamToneStyle = BeamToneStyle.CYBER_CHIRP,
    val notificationStyle: BeamNotificationStyle = BeamNotificationStyle.HUD_TACTICAL,
    val notificationVibrate: Boolean = true,
    val notificationQuickReplyEnabled: Boolean = true,
    val notificationRingtoneUri: String? = null,
    val notificationRingtoneTitle: String = "BEAM Synth Chimes",
    val sknPackageName: String? = null,
    val channelWallpapers: Map<ChannelType, ChannelWallpaperConfig> = emptyMap(),
    val signatureEnabled: Boolean = false,
    val signatureText: String = "Sent via BEAM"
) {
    fun wallpaperFor(channel: ChannelType): ChannelWallpaperConfig =
        channelWallpapers[channel] ?: ChannelWallpaperConfig()

    fun applySignature(rawBody: String): String {
        val trimmed = rawBody.trim()
        val sig = signatureText.trim()
        if (!signatureEnabled || sig.isEmpty() || trimmed.isEmpty()) return trimmed
        if (trimmed.endsWith(sig)) return trimmed
        return "$trimmed\n$sig"
    }
}


