package com.medcheck.app.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.medcheck.app.CheckInActivity

/**
 * 兼容旧版通知、小组件里已经发出的 PendingIntent。
 * 点击只打开对应日期和时段的确认页，绝不在后台写服药记录，也不会把旧通知记成今天。
 */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WIDGET_CHECK_IN = "com.medcheck.app.ACTION_WIDGET_CHECK_IN"
        const val EXTRA_SLOT_ID = "slot_id"
        const val EXTRA_DATE = "date"
        const val EXTRA_MED_ID = "med_id"
        const val ACTION_OPEN_RECORD = "com.medcheck.app.ACTION_OPEN_RECORD"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val slotId = intent.getStringExtra(EXTRA_SLOT_ID)
            ?: intent.getStringExtra(NotificationHelper.EXTRA_SLOT_ID) ?: return
        val date = intent.getStringExtra(EXTRA_DATE)
            ?: intent.getStringExtra(NotificationHelper.EXTRA_DATE) ?: return
        val open = Intent(app, CheckInActivity::class.java).apply {
            action = ACTION_OPEN_RECORD
            data = Uri.Builder().scheme("medcheck").authority("record").appendPath(date).appendPath(slotId).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(CheckInActivity.EXTRA_SLOT_ID, slotId)
            putExtra(CheckInActivity.EXTRA_DATE, date)
        }
        runCatching { app.startActivity(open) }
    }
}
