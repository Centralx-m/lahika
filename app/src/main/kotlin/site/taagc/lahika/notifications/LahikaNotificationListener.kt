package site.taagc.lahika.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Android invokes this service only after the user enables Notification Access
 * for Lahika in system settings. No notification content is persisted or
 * transmitted by this initial scaffold.
 */
class LahikaNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Notification processing will be implemented with local-only controls.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // No-op until the user enables a specific notification workflow.
    }
}
