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
    SOLAR_AMBER("Reactor Amber", 0xFFFFB800, 0xFFFFE07D, 0xFF2B2004),
    CRIMSON_PULSE("Redline Rose", 0xFFFF4D6D, 0xFFFF8DA1, 0xFF310B14),
    STEALTH_WHITE("Stealth Mono", 0xFFFFFFFF, 0xFFC2D1DE, 0xFF1A222B)
}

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

data class BeamCustomizationConfig(
    val accentPreset: BeamAccentPreset = BeamAccentPreset.ELECTRIC_CYAN,
    val shapeStyle: BeamShapeStyle = BeamShapeStyle.SHARP_CUT,
    val uiDensity: BeamUiDensity = BeamUiDensity.STANDARD,
    val showHudGrid: Boolean = true,
    val toneStyle: BeamToneStyle = BeamToneStyle.CYBER_CHIRP,
    val notificationStyle: BeamNotificationStyle = BeamNotificationStyle.HUD_TACTICAL,
    val notificationVibrate: Boolean = true,
    val notificationQuickReplyEnabled: Boolean = true,
    val notificationRingtoneUri: String? = null,
    val notificationRingtoneTitle: String = "BEAM Synth Chimes"
)

