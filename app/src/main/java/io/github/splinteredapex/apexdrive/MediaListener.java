package io.github.splinteredapex.apexdrive;

import android.service.notification.NotificationListenerService;

/**
 * Exists only so Android lets Apex Drive see what is playing (track name, artwork).
 * It does not read or store your notifications.
 */
public class MediaListener extends NotificationListenerService {
}
