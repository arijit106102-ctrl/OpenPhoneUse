package com.phoneuse.security

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.phoneuse.i18n.tr

/**
 * Device Administrator receiver used by Lost-Phone Guard to lock the screen immediately
 * when triggered by the user's configured secret SMS code or from Settings.
 */
class KairoDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(
            context,
            tr("KAIRO Device Admin enabled for Lost-Phone Guard", "분실 방지용 KAIRO 기기 관리자가 활성화되었어요"),
            Toast.LENGTH_SHORT,
        ).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(
            context,
            tr("KAIRO Device Admin disabled", "KAIRO 기기 관리자가 비활성화되었어요"),
            Toast.LENGTH_SHORT,
        ).show()
    }
}
