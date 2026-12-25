package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.local.MedicineEntity
import com.example.localization.TimeSlot
import java.util.Calendar

private const val TAG = "AlarmScheduler"

object AlarmScheduler {

    const val EXTRA_MEDICINE_ID = "extra_medicine_id"
    const val EXTRA_SLOT_KEY = "extra_slot_key"
    const val EXTRA_FROM_ALARM = "extra_from_alarm"
    const val EXTRA_IS_TEST = "extra_is_test"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.canUseFullScreenIntent()
    }

    fun scheduleMedicineAlarms(context: Context, medicine: MedicineEntity) {
        cancelMedicineAlarms(context, medicine.id)
        if (!medicine.isActive) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val slots = medicine.activeSlots()

        slots.forEach { slotKey ->
            val (hour, minute) = medicine.timeForSlot(slotKey)
            val triggerAt = nextTriggerMillis(hour, minute)
            val alarmPendingIntent = buildAlarmPendingIntent(context, medicine.id, slotKey)
            val showAppPendingIntent = buildShowAppPendingIntent(context, medicine.id, slotKey)

            try {
                if (canScheduleExactAlarms(context)) {
                    // setAlarmClock wakes reliably through Doze mode and prioritizes the alarm UI
                    val clockInfo = AlarmManager.AlarmClockInfo(triggerAt, showAppPendingIntent)
                    alarmManager.setAlarmClock(clockInfo, alarmPendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        alarmPendingIntent
                    )
                }
                Log.d(TAG, "Scheduled offline alarm med=${medicine.name} slot=$slotKey at $hour:$minute")
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm permission denied; falling back to inexact alarm", e)
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    alarmPendingIntent
                )
            }
        }
    }

    fun cancelMedicineAlarms(context: Context, medicineId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        TimeSlot.entries.forEach { slot ->
            val pi = buildAlarmPendingIntent(context, medicineId, slot.key)
            alarmManager.cancel(pi)
        }
    }

    fun rescheduleAll(context: Context, medicines: List<MedicineEntity>) {
        medicines.filter { it.isActive }.forEach { scheduleMedicineAlarms(context, it) }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        medicineId: Long,
        slotKey: String
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_MEDICINE_ID, medicineId)
            putExtra(EXTRA_SLOT_KEY, slotKey)
        }
        val slotOrdinal = TimeSlot.fromKey(slotKey).ordinal
        val requestCode = ((medicineId * 10L) + slotOrdinal).toInt()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildShowAppPendingIntent(
        context: Context,
        medicineId: Long,
        slotKey: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_MEDICINE_ID, medicineId)
            putExtra(EXTRA_SLOT_KEY, slotKey)
            putExtra(EXTRA_FROM_ALARM, true)
        }
        val slotOrdinal = TimeSlot.fromKey(slotKey).ordinal
        val requestCode = 50000 + ((medicineId * 10L) + slotOrdinal).toInt()
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return target.timeInMillis
    }
}
