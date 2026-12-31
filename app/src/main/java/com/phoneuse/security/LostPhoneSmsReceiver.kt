package com.phoneuse.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Listens for incoming SMS messages and invokes [LostPhoneGuard] if the configured secret trigger
 * code matches. When disabled or non-matching, returns immediately without storing or reading messages.
 */
class LostPhoneSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return
        val sender = messages.firstOrNull()?.displayOriginatingAddress.orEmpty()
        val body = messages.joinToString("") { it.displayMessageBody.orEmpty() }
        if (body.isBlank()) return

        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                LostPhoneGuard.handleIncomingSms(app, sender, body)
            } catch (e: Exception) {
                Log.w("LostPhoneSmsReceiver", "Failed to process trigger: ${e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }
}
