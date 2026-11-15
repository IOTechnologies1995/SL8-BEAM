package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.PermissionHelper
import com.example.data.local.BeamJson
import com.example.data.local.BeamTypeConverters
import com.example.data.local.ConversationEntity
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
import com.example.receiver.SmsStatusReceiver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

  @Test
  fun `sms status receiver marks SENT cleanly on RESULT_OK and status code 0 without radio error`() {
    assertTrue(SmsStatusReceiver.isSentSuccess(Activity.RESULT_OK, -1))
    assertTrue(SmsStatusReceiver.isSentSuccess(0, -1))
    assertFalse(SmsStatusReceiver.isSentSuccess(0, 1))
    assertFalse(SmsStatusReceiver.isSentSuccess(SmsManager.RESULT_ERROR_NO_SERVICE, -1))
    assertEquals(
      "No cellular signal",
      SmsStatusReceiver.describeSmsFault(SmsManager.RESULT_ERROR_NO_SERVICE, -1)
    )
    assertEquals(
      "Carrier status code 0 (err 38)",
      SmsStatusReceiver.describeSmsFault(0, 38)
    )

    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val db = app.container.database
    val convId = "conv-status-test"
    val okMsgId = "msg-status-ok"
    val errMsgId = "msg-status-err"

    runBlocking {
      db.conversationDao().upsertConversation(
        ConversationEntity(
          id = convId,
          title = "+15550199",
          isGroup = false,
          channelType = ChannelType.SMS,
          recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo("+15550199", "+15550199")))
        )
      )
      db.messageDao().insertMessages(
        listOf(
          MessageEntity(
            id = okMsgId,
            conversationId = convId,
            senderName = "You",
            isFromMe = true,
            body = "or if i am not",
            channelType = ChannelType.SMS,
            timestamp = 10_000L,
            status = MessageDeliveryStatus.SENDING
          ),
          MessageEntity(
            id = errMsgId,
            conversationId = convId,
            senderName = "You",
            isFromMe = true,
            body = "err code test",
            channelType = ChannelType.SMS,
            timestamp = 11_000L,
            status = MessageDeliveryStatus.SENDING
          )
        )
      )
    }

    val okIntent = Intent(app, SmsStatusReceiver::class.java).apply {
      action = SmsStatusReceiver.ACTION_SMS_SENT
      putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, okMsgId)
      putExtra(SmsStatusReceiver.EXTRA_RECIPIENT_ADDRESS, "+15550199")
      putExtra(SmsStatusReceiver.EXTRA_MESSAGE_BODY, "or if i am not")
      putExtra(SmsStatusReceiver.EXTRA_RETRY_COUNT, 0)
    }
    app.sendOrderedBroadcast(okIntent, null, null, null, Activity.RESULT_OK, null, null)
    shadowOf(app.mainLooper).idle()

    val errIntent = Intent(app, SmsStatusReceiver::class.java).apply {
      action = SmsStatusReceiver.ACTION_SMS_SENT
      putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, errMsgId)
      putExtra(SmsStatusReceiver.EXTRA_RECIPIENT_ADDRESS, "+15550199")
      putExtra(SmsStatusReceiver.EXTRA_MESSAGE_BODY, "err code test")
      putExtra(SmsStatusReceiver.EXTRA_RETRY_COUNT, 1)
      putExtra("errorCode", 28)
    }
    app.sendOrderedBroadcast(errIntent, null, null, null, SmsManager.RESULT_ERROR_GENERIC_FAILURE, null, null)

    shadowOf(app.mainLooper).idle()

    val messages = runBlocking {
      withTimeout(5_000L) {
        db.messageDao().observeMessagesForConversation(convId).first { list ->
          val ok = list.firstOrNull { it.id == okMsgId }
          val err = list.firstOrNull { it.id == errMsgId }
          ok != null && ok.status != MessageDeliveryStatus.SENDING &&
            err != null && err.status != MessageDeliveryStatus.SENDING
        }
      }
    }
    shadowOf(app.mainLooper).idle()

    val okMsg = messages.first { it.id == okMsgId }
    val errMsg = messages.first { it.id == errMsgId }
    assertEquals("okMsg statusDetail=${okMsg.statusDetail}", MessageDeliveryStatus.SENT, okMsg.status)
    assertEquals("", okMsg.statusDetail)
    assertEquals(MessageDeliveryStatus.FAILED, errMsg.status)
    assertTrue(errMsg.statusDetail.contains("err 28"))
  }
}
