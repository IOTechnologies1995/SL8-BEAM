package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.PermissionHelper
import com.example.data.local.BeamJson
import com.example.data.local.BeamTypeConverters
import com.example.data.local.MessageEntity
import com.example.model.AttachmentItem
import com.example.model.BeamAccentPreset
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import com.example.model.EmailPreset
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Beam", appName)
  }

  @Test
  fun `all six protocols are configured and roundtrip through converters`() {
    val converters = BeamTypeConverters()
    assertEquals(6, ChannelType.entries.size)
    ChannelType.entries.forEach { channel ->
      val stored = converters.fromChannelType(channel)
      assertEquals(channel, converters.toChannelType(stored))
    }
  }

  @Test
  fun `email config and recipients serialize cleanly`() {
    val cfg = EmailBridgeConfig(
      emailAddress = "operator@beam.io",
      password = "app-secret-password",
      smtpHost = EmailPreset.GMAIL.smtpHost,
      smtpPort = EmailPreset.GMAIL.smtpPort,
      smtpUseImplicitTls = false,
      imapHost = EmailPreset.GMAIL.imapHost,
      imapPort = EmailPreset.GMAIL.imapPort,
      displayName = "BEAM Ops"
    )
    val decoded = BeamJson.decodeEmailConfig(BeamJson.encodeEmailConfig(cfg))
    assertEquals(cfg, decoded)

    val recipients = listOf(RecipientInfo("Alice", "+15550100"), RecipientInfo("Bob", "bob@beam.io"))
    assertEquals(recipients, BeamJson.decodeRecipients(BeamJson.encodeRecipients(recipients)))

    val attachments = listOf(AttachmentItem("content://test/1", "spec.pdf", "application/pdf", 2048L))
    assertEquals(attachments, BeamJson.decodeAttachments(BeamJson.encodeAttachments(attachments)))
  }

  @Test
  fun `default sms intent and status inspection succeed`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val status = PermissionHelper.inspectStatus(context)
    assertFalse(status.isDefaultSmsApp)
    assertNotNull(PermissionHelper.buildSetDefaultSmsIntent(context))
    assertTrue(PermissionHelper.requiredSmsPermissions.isNotEmpty())
  }

  @Test
  fun `destination address normalization strips formatting while preserving shortcodes and plus prefix`() {
    assertEquals("5551234567", DirectSmsDispatcher.normalizeDestinationAddress("(555) 123-4567"))
    assertEquals("+15551234567", DirectSmsDispatcher.normalizeDestinationAddress(" +1 (555) 123-4567 "))
    assertEquals("ALERTS-US", DirectSmsDispatcher.normalizeDestinationAddress(" ALERTS-US "))
    assertEquals("ops@beam.io", DirectSmsDispatcher.normalizeDestinationAddress(" ops@beam.io "))
    assertEquals("", DirectSmsDispatcher.normalizeDestinationAddress("   "))
  }

  @Test
  fun `customization config defaults and enum presets are valid`() {
    val defaults = BeamCustomizationConfig()
    assertEquals(BeamAccentPreset.ELECTRIC_CYAN, defaults.accentPreset)
    assertEquals(BeamShapeStyle.SHARP_CUT, defaults.shapeStyle)
    assertEquals(BeamUiDensity.STANDARD, defaults.uiDensity)
    assertEquals(BeamToneStyle.CYBER_CHIRP, defaults.toneStyle)
    assertEquals(BeamNotificationStyle.HUD_TACTICAL, defaults.notificationStyle)
    assertTrue(defaults.showHudGrid)
    assertTrue(defaults.notificationVibrate)
    assertEquals(6, BeamAccentPreset.entries.size)
    assertEquals(3, BeamShapeStyle.entries.size)
    assertEquals(3, BeamUiDensity.entries.size)
    assertEquals(5, BeamToneStyle.entries.size)
    assertEquals(3, BeamNotificationStyle.entries.size)
  }

  @Test
  fun `message entity statusDetail defaults empty and preserves diagnostic reason`() {
    val msg = MessageEntity(
      id = "msg-1",
      conversationId = "conv-1",
      senderName = "BEAM",
      isFromMe = true,
      body = "Test payload",
      channelType = ChannelType.RCS,
      timestamp = 1_000L,
      status = MessageDeliveryStatus.FAILED,
      statusDetail = "Carrier SMS error code 1"
    )
    assertEquals("Carrier SMS error code 1", msg.statusDetail)

    val clean = MessageEntity(
      id = "msg-2",
      conversationId = "conv-1",
      senderName = "BEAM",
      isFromMe = true,
      body = "Clean payload",
      channelType = ChannelType.SMS,
      timestamp = 2_000L,
      status = MessageDeliveryStatus.SENT
    )
    assertEquals("", clean.statusDetail)
  }
}
