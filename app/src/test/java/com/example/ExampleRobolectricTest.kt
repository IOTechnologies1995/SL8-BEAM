package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import com.example.audio.BeamSoundPlayer
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.MmsPduBuilder
import com.example.data.dispatch.MmsPduParser
import com.example.data.dispatch.PermissionHelper
import com.example.data.dispatch.SystemDispatchHelper
import com.example.data.local.BeamJson
import com.example.data.local.BeamTypeConverters
import com.example.data.local.ContactDirectoryHelper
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
import com.example.receiver.NotificationReplyReceiver
import com.example.receiver.SmsStatusReceiver
import com.example.worker.BeamNotificationHelper
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Before
  fun resetFileProviderStaticCache() {
    // androidx.core.content.FileProvider caches PathStrategy statically across tests,
    // while Robolectric allocates a fresh filesDir per test method.
    runCatching {
      val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      field.isAccessible = true
      (field.get(null) as? MutableMap<*, *>)?.clear()
    }
  }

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
    assertTrue(defaults.notificationQuickReplyEnabled)
    assertNull(defaults.notificationRingtoneUri)
    assertEquals("BEAM Synth Chimes", defaults.notificationRingtoneTitle)
    assertEquals(com.example.model.BeamColorTheme.OBSIDIAN_CYBER, defaults.colorTheme)
    assertEquals(8, BeamAccentPreset.entries.size)
    assertEquals(7, com.example.model.BeamColorTheme.entries.size)
    assertEquals(8, com.example.model.BeamWallpaperPreset.entries.size)
    assertEquals(3, BeamShapeStyle.entries.size)
    assertEquals(3, BeamUiDensity.entries.size)
    assertEquals(11, BeamToneStyle.entries.size)
    assertEquals(3, BeamNotificationStyle.entries.size)
  }

  @Test
  fun `all non-silent notification tones synthesize distinct pcm buffers`() {
    val player = BeamSoundPlayer()
    BeamToneStyle.entries.forEach { tone ->
      val send = player.synthesizeSendSamples(tone)
      val receive = player.synthesizeReceiveSamples(tone)
      val error = player.synthesizeErrorSamples(tone)
      if (tone == BeamToneStyle.SILENT) {
        assertEquals(0, send.size)
        assertEquals(0, receive.size)
        assertEquals(0, error.size)
      } else {
        assertTrue("${tone.name} send empty", send.isNotEmpty())
        assertTrue("${tone.name} receive empty", receive.isNotEmpty())
        assertTrue("${tone.name} error empty", error.isNotEmpty())
      }
    }
  }

  @Test
  fun `notification quick reply action attaches RemoteInput and receiver extracts payload cleanly`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val action = BeamNotificationHelper.buildQuickReplyAction(
      context = app,
      conversationId = "conv-qr-1",
      notificationId = 4242,
      senderTitle = "Alice"
    )
    assertEquals("Quick Reply", action.title)
    assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_REPLY, action.semanticAction)
    val remoteInputs = action.remoteInputs
    assertNotNull(remoteInputs)
    assertEquals(1, remoteInputs!!.size)
    assertEquals(BeamNotificationHelper.KEY_TEXT_REPLY, remoteInputs[0].resultKey)

    val replyIntent = Intent(app, NotificationReplyReceiver::class.java).apply {
      this.action = BeamNotificationHelper.ACTION_QUICK_REPLY
      putExtra(BeamNotificationHelper.EXTRA_CONVERSATION_ID, "conv-qr-1")
      putExtra(BeamNotificationHelper.EXTRA_NOTIFICATION_ID, 4242)
      putExtra(BeamNotificationHelper.EXTRA_SENDER_TITLE, "Alice")
    }
    val bundle = Bundle().apply {
      putCharSequence(BeamNotificationHelper.KEY_TEXT_REPLY, "Copy, standing by.")
    }
    RemoteInput.addResultsToIntent(remoteInputs, replyIntent, bundle)

    val extracted = NotificationReplyReceiver.extractReplyInput(replyIntent)
    assertNotNull(extracted)
    assertEquals("conv-qr-1", extracted!!.conversationId)
    assertEquals(4242, extracted.notificationId)
    assertEquals("Copy, standing by.", extracted.replyText)
    assertEquals("Alice", extracted.senderTitle)

    // Mark-read action marks unread conversation read via receiver broadcast
    val db = app.container.database
    runBlocking {
      db.conversationDao().upsertConversation(
        ConversationEntity(
          id = "conv-qr-1",
          title = "Alice",
          isGroup = false,
          channelType = ChannelType.SMS,
          recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo("Alice", "+15550111"))),
          unreadCount = 3
        )
      )
    }

    val markReadIntent = Intent(app, NotificationReplyReceiver::class.java).apply {
      this.action = BeamNotificationHelper.ACTION_MARK_READ
      putExtra(BeamNotificationHelper.EXTRA_CONVERSATION_ID, "conv-qr-1")
      putExtra(BeamNotificationHelper.EXTRA_NOTIFICATION_ID, 4242)
    }
    app.sendBroadcast(markReadIntent)
    shadowOf(app.mainLooper).idle()

    val updatedConv = runBlocking {
      withTimeout(5_000L) {
        db.conversationDao().observeConversation("conv-qr-1").first { it != null && it.unreadCount == 0 }
      }
    }
    assertEquals(0, updatedConv?.unreadCount)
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

  @Test
  fun `contact directory normalizes keys and repository relinks number-only threads reliably`() {
    assertEquals("5550148820", ContactDirectoryHelper.normalizePhoneKey("+1 (555) 014-8820"))
    assertEquals("5550148820", ContactDirectoryHelper.normalizePhoneKey("555-014-8820"))
    assertFalse(ContactDirectoryHelper.isMeaningfulContactName("+1 (555) 014-8820", "+15550148820"))
    assertTrue(ContactDirectoryHelper.isMeaningfulContactName("Sarah Connor", "+15550148820"))

    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val db = app.container.database
    val repo = app.container.repository

    runBlocking {
      val conv = repo.createConversation(
        title = "",
        channelType = ChannelType.SMS,
        recipients = listOf(RecipientInfo("+15550148820", "+15550148820"))
      )
      assertEquals("+15550148820", conv.title)

      db.messageDao().insertMessage(
        MessageEntity(
          id = "msg-contact-link-1",
          conversationId = conv.id,
          senderName = "+15550148820",
          isFromMe = false,
          body = "Ping",
          channelType = ChannelType.SMS,
          timestamp = 5_000L,
          status = MessageDeliveryStatus.DELIVERED
        )
      )

      repo.saveContactLink(RecipientInfo("Sarah Connor", "(555) 014-8820"))

      val upgraded = repo.getConversationById(conv.id)
      assertNotNull(upgraded)
      assertEquals("Sarah Connor", upgraded!!.title)
      assertEquals("Sarah Connor", upgraded.recipients.first().name)

      val msgs = db.messageDao().observeMessagesForConversation(conv.id).first()
      assertEquals("Sarah Connor", msgs.first { it.id == "msg-contact-link-1" }.senderName)

      // Calling createConversation again with the same formatted number reuses and preserves contact link
      val reused = repo.createConversation(
        title = "",
        channelType = ChannelType.RCS,
        recipients = listOf(RecipientInfo("5550148820", "5550148820"))
      )
      assertEquals(conv.id, reused.id)
      assertEquals("Sarah Connor", reused.title)
    }
  }

  @Test
  fun `rcs default stays inside BEAM without external activity handoff and mms pdu builds cleanly`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository
    val shadowApp = shadowOf(app)
    shadowApp.clearNextStartedActivities()

    runBlocking {
      assertFalse(repo.routeRcsViaGoogleMessages.first())
      val conv = repo.createConversation(
        title = "Ops Lead",
        channelType = ChannelType.RCS,
        recipients = listOf(RecipientInfo("Ops Lead", "+15550190001"))
      )
      // On Robolectric without SEND_SMS permission, sendMessage must fail in-app rather than
      // launching Google Messages or any external Activity.
      val res = repo.sendMessage(conv, "Staying in BEAM", emptyList())
      assertTrue(res.isFailure)
      assertNull(shadowApp.nextStartedActivity)
    }

    val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
    val payloadFile = File(app.cacheDir, "sample_photo.jpg").apply {
      outputStream().use { out ->
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
      }
    }
    bmp.recycle()
    val item = AttachmentItem(
      uriString = Uri.fromFile(payloadFile).toString(),
      displayName = "sample_photo.jpg",
      mimeType = "image/jpeg",
      sizeBytes = payloadFile.length()
    )
    val pdu = MmsPduBuilder.buildSendReqPdu(
      context = app,
      transactionId = "tx-beam-1",
      recipients = listOf(RecipientInfo("Ops Lead", "+15550190001")),
      body = "Photo inside BEAM",
      attachments = listOf(item)
    )
    assertTrue(pdu.size > 20)
    // OMA MMS X-Mms-Message-Type (0x8C) -> m-send-req (0x80)
    assertEquals(0x8C.toByte(), pdu[0])
    assertEquals(0x80.toByte(), pdu[1])

    val cached = SystemDispatchHelper.resolveAttachment(app, Uri.fromFile(payloadFile))
    assertTrue(cached.uriString.contains("fileprovider") || cached.sizeBytes == payloadFile.length())
  }

  @Test
  fun `incoming mms notification ind and retrieve conf decode photos videos and update room message`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val db = app.container.database

    // 1. Construct a spec-compliant binary WAP-209 M-Notification.ind PDU
    val notifPdu = java.io.ByteArrayOutputStream().apply {
      write(0x8C); write(0x82) // X-Mms-Message-Type: m-notification-ind
      write(0x98); write("tx-in-99".toByteArray()); write(0x00) // Transaction-Id
      write(0x8D); write(0x92) // MMS-Version 1.2
      // From: value-length + Address-present (0x80) + "+15550177777/TYPE=PLMN\0"
      val fromAddr = "+15550177777/TYPE=PLMN".toByteArray()
      write(0x89); write(1 + fromAddr.size + 1); write(0x80); write(fromAddr); write(0x00)
      write(0x96); write("Weekend clip".toByteArray()); write(0x00) // Subject
      write(0x83); write("http://mmsc.carrier.test/mms/get/99".toByteArray()); write(0x00) // Content-Location
    }.toByteArray()

    val parsedNotif = MmsPduParser.parseNotificationInd(notifPdu)
    assertEquals(MmsPduParser.MESSAGE_TYPE_NOTIFICATION_IND, parsedNotif.messageType)
    assertEquals("tx-in-99", parsedNotif.transactionId)
    assertEquals("+15550177777", parsedNotif.fromAddress)
    assertEquals("Weekend clip", parsedNotif.subject)
    assertEquals("http://mmsc.carrier.test/mms/get/99", parsedNotif.contentLocation)

    // 2. Construct a binary M-Retrieve.conf PDU with SMIL (ignored), text/plain, JPEG photo, and MP4 video
    val bmp = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
    val jpegBytes = java.io.ByteArrayOutputStream().apply {
      bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, this)
    }.toByteArray()
    bmp.recycle()
    // Minimal ISO BMFF ftyp header for video/mp4 magic bytes
    val mp4Bytes = byteArrayOf(0, 0, 0, 16, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(), 0, 0, 0, 0)
    val smilBytes = "<smil><body/></smil>".toByteArray()
    val captionBytes = "Check out this photo and clip!".toByteArray()

    fun buildPart(contentTypeBytes: ByteArray, contentLocation: String, data: ByteArray): ByteArray {
      val hdr = java.io.ByteArrayOutputStream().apply {
        write(contentTypeBytes)
        write(0x8E); write(contentLocation.toByteArray()); write(0x00)
      }.toByteArray()
      fun writeUv(out: java.io.ByteArrayOutputStream, v: Int) {
        var n = v
        val buf = ByteArray(5)
        var i = 0
        do {
          buf[i++] = (n and 0x7F).toByte()
          n = n ushr 7
        } while (n != 0)
        for (j in i - 1 downTo 0) {
          var b = buf[j].toInt() and 0x7F
          if (j > 0) b = b or 0x80
          out.write(b)
        }
      }
      return java.io.ByteArrayOutputStream().apply {
        writeUv(this, hdr.size)
        writeUv(this, data.size)
        write(hdr)
        write(data)
      }.toByteArray()
    }

    val retrievePdu = java.io.ByteArrayOutputStream().apply {
      write(0x8C); write(0x84) // m-retrieve-conf
      write(0x98); write("tx-in-99".toByteArray()); write(0x00)
      write(0x8D); write(0x92)
      val fromAddr = "+15550177777/TYPE=PLMN".toByteArray()
      write(0x89); write(1 + fromAddr.size + 1); write(0x80); write(fromAddr); write(0x00)
      write(0x84); write(0xB3) // Content-Type: application/vnd.wap.multipart.related
      write(4) // 4 parts: smil, text, image/jpeg, video/mp4
      write(buildPart(byteArrayOf((0x3E or 0x80).toByte()), "0.smil", smilBytes))
      write(buildPart(byteArrayOf((0x03 or 0x80).toByte()), "caption.txt", captionBytes))
      write(buildPart(byteArrayOf((0x1E or 0x80).toByte()), "sunset.jpg", jpegBytes))
      write(buildPart("video/mp4\u0000".toByteArray(), "clip.mp4", mp4Bytes))
    }.toByteArray()

    // 3. Seed downloading placeholder & write .pdu file, then trigger SmsStatusReceiver ACTION_MMS_DOWNLOADED
    val convId = "conv-mms-dl-1"
    val msgId = "msg-mms-dl-1"
    runBlocking {
      db.conversationDao().upsertConversation(
        ConversationEntity(
          id = convId,
          title = "MMS Carrier",
          isGroup = false,
          channelType = ChannelType.MMS,
          recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo("MMS Carrier", "MMS Carrier")))
        )
      )
      db.messageDao().insertMessage(
        MessageEntity(
          id = msgId,
          conversationId = convId,
          senderName = "MMS Carrier",
          isFromMe = false,
          body = "Downloading MMS media...",
          channelType = ChannelType.MMS,
          timestamp = 20_000L,
          status = MessageDeliveryStatus.SENDING,
          externalMessageId = "mms-loc:http://mmsc.carrier.test/mms/get/99"
        )
      )
    }

    val pduFile = File(File(app.filesDir, "mms_in").apply { mkdirs() }, "download_$msgId.pdu")
    pduFile.writeBytes(retrievePdu)

    val dlIntent = Intent(app, SmsStatusReceiver::class.java).apply {
      action = SmsStatusReceiver.ACTION_MMS_DOWNLOADED
      putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, msgId)
      putExtra(SmsStatusReceiver.EXTRA_CONVERSATION_ID, convId)
      putExtra(SmsStatusReceiver.EXTRA_RECIPIENT_ADDRESS, "+15550177777")
      putExtra(SmsStatusReceiver.EXTRA_SENDER_NAME, "+15550177777")
    }
    app.sendOrderedBroadcast(dlIntent, null, null, null, Activity.RESULT_OK, null, null)
    shadowOf(app.mainLooper).idle()

    val updatedMsg = runBlocking {
      withTimeout(5_000L) {
        db.messageDao().observeMessagesForConversation(convId).first { list ->
          list.firstOrNull { it.id == msgId }?.status == MessageDeliveryStatus.DELIVERED
        }.first { it.id == msgId }
      }
    }

    val updatedConv = runBlocking {
      withTimeout(5_000L) {
        db.conversationDao().observeAllConversations().first { list ->
          list.firstOrNull { it.id == convId }?.lastMessagePreview == "Check out this photo and clip!"
        }.first { it.id == convId }
      }
    }

    assertEquals("Check out this photo and clip!", updatedMsg.body)
    assertEquals("+15550177777", updatedConv.title)
    assertEquals(2, updatedMsg.attachments.size)
    assertTrue(updatedMsg.attachments.any { it.isImage && it.displayName == "sunset.jpg" && it.sizeBytes == jpegBytes.size.toLong() })
    assertTrue(updatedMsg.attachments.any { it.isVideo && it.displayName == "clip.mp4" && it.sizeBytes == mp4Bytes.size.toLong() })
    assertFalse("Temp downloaded PDU file should be cleaned up", pduFile.exists())
  }

  @Test
  fun `color theme and per channel wallpapers persist independently and reset cleanly`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository

    runBlocking {
      repo.setColorTheme(com.example.model.BeamColorTheme.ARCTIC_TITANIUM)
      repo.setChannelWallpaperPreset(ChannelType.SMS, com.example.model.BeamWallpaperPreset.CYBER_GRID)
      repo.setChannelWallpaperPreset(ChannelType.DISCORD, com.example.model.BeamWallpaperPreset.AURORA_WAVE)
      repo.setChannelWallpaperDim(ChannelType.DISCORD, 0.7f)

      val cfg = repo.customizationConfig.first()
      assertEquals(com.example.model.BeamColorTheme.ARCTIC_TITANIUM, cfg.colorTheme)
      assertTrue(cfg.colorTheme.isLight)
      assertEquals(com.example.model.BeamWallpaperPreset.CYBER_GRID, cfg.wallpaperFor(ChannelType.SMS).preset)
      assertEquals(com.example.model.BeamWallpaperPreset.AURORA_WAVE, cfg.wallpaperFor(ChannelType.DISCORD).preset)
      assertEquals(0.7f, cfg.wallpaperFor(ChannelType.DISCORD).dimAlpha, 0.01f)
      assertEquals(com.example.model.BeamWallpaperPreset.DEFAULT_HUD, cfg.wallpaperFor(ChannelType.EMAIL).preset)

      // Reset SMS only; Discord wallpaper should stay intact
      repo.resetChannelWallpaper(ChannelType.SMS)
      val afterReset = repo.customizationConfig.first()
      assertEquals(com.example.model.BeamWallpaperPreset.DEFAULT_HUD, afterReset.wallpaperFor(ChannelType.SMS).preset)
      assertEquals(com.example.model.BeamWallpaperPreset.AURORA_WAVE, afterReset.wallpaperFor(ChannelType.DISCORD).preset)
    }
  }

  @Test
  fun `emoji and emoticon catalog supplies tokens and backspace handles surrogate pairs cleanly`() {
    val faces = com.example.ui.components.EmojiEmoticonCatalog.itemsFor(
      com.example.ui.components.EmojiEmoticonCategory.FACES,
      com.example.ui.components.EmojiEmoticonCatalog.defaultRecents
    )
    val emoticons = com.example.ui.components.EmojiEmoticonCatalog.itemsFor(
      com.example.ui.components.EmojiEmoticonCategory.EMOTICONS,
      com.example.ui.components.EmojiEmoticonCatalog.defaultRecents
    )
    assertTrue(faces.isNotEmpty())
    assertTrue(emoticons.any { it.contains(":-)") || it.contains("¯\\_(ツ)_/¯") })

    // UTF-16 surrogate pair emoji should be deleted as a single unit
    assertEquals("Hi ", com.example.ui.components.EmojiEmoticonCatalog.backspaceLastToken("Hi 🚀"))
    // Emoji with variation selector-16 (U+FE0F) should be deleted cleanly
    assertEquals("Go ", com.example.ui.components.EmojiEmoticonCatalog.backspaceLastToken("Go 🛰️"))
    // Plain ASCII character
    assertEquals("Bea", com.example.ui.components.EmojiEmoticonCatalog.backspaceLastToken("Beam"))
    assertEquals("", com.example.ui.components.EmojiEmoticonCatalog.backspaceLastToken(""))
  }

  @Test
  fun `group mms pdu encodes multiple recipients smil photo and video and parses back cleanly`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val bmp = android.graphics.Bitmap.createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888)
    val photoFile = File(app.cacheDir, "group_pic.jpg").apply {
      outputStream().use { out ->
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
      }
    }
    bmp.recycle()

    val mp4Bytes = byteArrayOf(
      0, 0, 0, 16,
      'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
      'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
      0, 0, 0, 0
    )
    val videoFile = File(app.cacheDir, "group_clip.mp4").apply { writeBytes(mp4Bytes) }

    val recipients = listOf(
      RecipientInfo("Alice", "+15550110001"),
      RecipientInfo("Bob", "+15550110002")
    )
    val attachments = listOf(
      AttachmentItem(Uri.fromFile(photoFile).toString(), "group_pic.jpg", "image/jpeg", photoFile.length()),
      AttachmentItem(Uri.fromFile(videoFile).toString(), "group_clip.mp4", "video/mp4", videoFile.length())
    )

    val pdu = MmsPduBuilder.buildSendReqPdu(
      context = app,
      transactionId = "tx-group-42",
      recipients = recipients,
      body = "Squad media check",
      attachments = attachments,
      maxMmsBytes = 300 * 1024
    )
    assertEquals(0x8C.toByte(), pdu[0])
    assertEquals(0x80.toByte(), pdu[1])

    val parsed = MmsPduParser.parseRetrieveConfAndSaveMedia(app, "group-parse-test", pdu)
    assertEquals("Squad media check", parsed.textBody)
    assertEquals(2, parsed.toAddresses.size)
    assertTrue(parsed.toAddresses.contains("+15550110001"))
    assertTrue(parsed.toAddresses.contains("+15550110002"))
    assertEquals(2, parsed.attachments.size)
    assertTrue(parsed.attachments.any { it.isImage })
    assertTrue(parsed.attachments.any { it.isVideo })

    val peers = parsed.distinctPeerAddresses(ownPhoneKey = "5550110001") {
      ContactDirectoryHelper.normalizePhoneKey(it)
    }
    assertEquals(listOf("+15550110002"), peers)
  }

  @Test
  fun `message reactions toggle switch remove and persist in room`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val db = app.container.database
    val repo = app.container.repository

    runBlocking {
      val conv = repo.createConversation(
        title = "Reaction Test",
        channelType = ChannelType.SMS,
        recipients = listOf(RecipientInfo("Alex", "+15550120001"))
      )
      val msgId = "msg-react-1"
      db.messageDao().insertMessage(
        MessageEntity(
          id = msgId,
          conversationId = conv.id,
          senderName = "Alex",
          isFromMe = false,
          body = "Are we still on for tonight?",
          channelType = ChannelType.SMS,
          timestamp = 30_000L,
          status = MessageDeliveryStatus.DELIVERED
        )
      )

      // Add reaction
      val added = repo.toggleMessageReaction(msgId, "👍").getOrThrow()
      assertEquals(1, added.size)
      assertEquals("👍", added.first().emoji)

      // Switch reaction emoji
      val switched = repo.toggleMessageReaction(msgId, "❤️").getOrThrow()
      assertEquals(1, switched.size)
      assertEquals("❤️", switched.first().emoji)

      // Tapping same emoji removes it
      val cleared = repo.toggleMessageReaction(msgId, "❤️").getOrThrow()
      assertTrue(cleared.isEmpty())

      val stored = db.messageDao().getMessageById(msgId)
      assertNotNull(stored)
      assertTrue(stored!!.reactions.isEmpty())
    }
  }

  @Test
  fun `signature preferences persist and apply without double appending`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository

    runBlocking {
      repo.setSignatureEnabled(true)
      repo.setSignatureText("Sent via BEAM")
      val cfg = repo.customizationConfig.first()
      assertTrue(cfg.signatureEnabled)
      assertEquals("Sent via BEAM", cfg.signatureText)

      val signed = cfg.applySignature("On my way!")
      assertEquals("On my way!\nSent via BEAM", signed)
      // Applying again must not duplicate the signature
      assertEquals(signed, cfg.applySignature(signed))

      repo.setSignatureEnabled(false)
      val disabledCfg = repo.customizationConfig.first()
      assertEquals("On my way!", disabledCfg.applySignature("On my way!"))
    }
  }

  @Test
  fun `discord and messenger bridges report feature not implemented yet and group threads deduplicate`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository

    runBlocking {
      val discordCfgRes = repo.saveAndVerifyDiscordConfig("https://discord.com/api/webhooks/1/2", "", "")
      assertTrue(discordCfgRes.isFailure)
      assertEquals("Feature not implemented yet", discordCfgRes.exceptionOrNull()?.message)

      val messengerCfgRes = repo.saveAndVerifyMessengerConfig("tok", "123", "handle")
      assertTrue(messengerCfgRes.isFailure)
      assertEquals("Feature not implemented yet", messengerCfgRes.exceptionOrNull()?.message)

      val discordConv = repo.createConversation(
        title = "#ops",
        channelType = ChannelType.DISCORD,
        recipients = emptyList()
      )
      val sendRes = repo.sendMessage(discordConv, "Test", emptyList())
      assertTrue(sendRes.isFailure)
      assertEquals("Feature not implemented yet", sendRes.exceptionOrNull()?.message)

      // Group thread deduplication regardless of recipient order or formatting
      val groupA = repo.createConversation(
        title = "",
        channelType = ChannelType.MMS,
        recipients = listOf(
          RecipientInfo("Alice", "+1 (555) 013-0001"),
          RecipientInfo("Bob", "+1 (555) 013-0002")
        )
      )
      assertTrue(groupA.isGroup)
      val groupB = repo.createConversation(
        title = "",
        channelType = ChannelType.SMS,
        recipients = listOf(
          RecipientInfo("Bob", "5550130002"),
          RecipientInfo("Alice", "5550130001")
        )
      )
      assertEquals(groupA.id, groupB.id)

      // Clipboard helper copies text cleanly
      assertTrue(repo.copyTextToClipboard("BEAM", "Copied message body"))
    }
  }

  @Test
  fun `custom notification tone imports from device storage and persists active channel`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository

    val audioFile = File(app.cacheDir, "my_cyber_alert.mp3").apply {
      // Minimal valid-looking ID3 header + frame payload bytes
      writeBytes(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 10, 0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00))
    }

    runBlocking {
      val imported = repo.importCustomNotificationTone(Uri.fromFile(audioFile)).getOrThrow()
      assertEquals("my cyber alert", imported.title)
      assertTrue(imported.uriString.isNotBlank())

      val cfg = repo.customizationConfig.first()
      assertEquals(imported.uriString, cfg.notificationRingtoneUri)
      assertEquals("my cyber alert", cfg.notificationRingtoneTitle)
      assertEquals(imported.uriString, BeamNotificationHelper.customRingtoneUri)
      assertFalse(BeamNotificationHelper.shouldPlaySynthOnIncomingNotification())

      // Resetting back to BEAM Synth restores synth playback
      repo.setNotificationRingtone(null, "BEAM Synth Chimes")
      val resetCfg = repo.customizationConfig.first()
      assertNull(resetCfg.notificationRingtoneUri)
      assertTrue(BeamNotificationHelper.shouldPlaySynthOnIncomingNotification())
    }
  }

  @Test
  fun `skn tone intents extract audio stream and skn package link persists cleanly`() {
    val app = ApplicationProvider.getApplicationContext<BeamApplication>()
    val repo = app.container.repository
    val sampleUri = Uri.parse("content://com.example.skn.fileprovider/tones/pulse_chime.ogg")

    // 1. Direct SKN custom action intent
    val directSknIntent = Intent(com.example.data.dispatch.CustomToneHelper.ACTION_SET_NOTIFICATION_TONE).apply {
      type = "audio/ogg"
      putExtra(Intent.EXTRA_STREAM, sampleUri)
      putExtra(com.example.data.dispatch.CustomToneHelper.EXTRA_TONE_TITLE, "SKN Pulse Chime")
      putExtra(com.example.data.dispatch.CustomToneHelper.EXTRA_SOURCE_APP, "SKN")
    }
    val parsedDirect = com.example.data.dispatch.CustomToneHelper.extractIncomingToneIntent(directSknIntent)
    assertNotNull(parsedDirect)
    assertEquals(sampleUri, parsedDirect!!.uri)
    assertEquals("SKN Pulse Chime", parsedDirect.title)
    assertEquals("SKN", parsedDirect.sourceLabel)

    // 2. Standard Android Share (ACTION_SEND audio/*) from SKN
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
      type = "audio/mpeg"
      putExtra(Intent.EXTRA_STREAM, sampleUri)
      putExtra(Intent.EXTRA_SUBJECT, "SKN Neon Ping")
    }
    val parsedShare = com.example.data.dispatch.CustomToneHelper.extractIncomingToneIntent(shareIntent)
    assertNotNull(parsedShare)
    assertEquals(sampleUri, parsedShare!!.uri)
    assertEquals("SKN Neon Ping", parsedShare.title)

    // 3. Deep-link beam://set-tone
    val deepLinkIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse("beam://set-tone?uri=${Uri.encode(sampleUri.toString())}&title=SKN+Deep+Ping&source=SKN")
    )
    val parsedDeepLink = com.example.data.dispatch.CustomToneHelper.extractIncomingToneIntent(deepLinkIntent)
    assertNotNull(parsedDeepLink)
    assertEquals(sampleUri, parsedDeepLink!!.uri)
    assertEquals("SKN Deep Ping", parsedDeepLink.title)
    assertEquals("SKN", parsedDeepLink.sourceLabel)

    // 4. SKN package persistence in DataStore
    runBlocking {
      repo.setSknPackageName("com.example.skn")
      assertEquals("com.example.skn", repo.customizationConfig.first().sknPackageName)
      repo.setSknPackageName(null)
      assertNull(repo.customizationConfig.first().sknPackageName)
    }
  }
}
