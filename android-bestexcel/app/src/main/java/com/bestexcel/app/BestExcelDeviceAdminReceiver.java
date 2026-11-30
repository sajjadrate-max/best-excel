package com.bestexcel.app;

import android.app.admin.DeviceAdminReceiver;

/**
 * Marker receiver so this app can become a Device Admin. Declares no
 * policies of its own (see device_admin_policy.xml) -- simply being an
 * active admin is what makes Android require deactivating it first,
 * before an uninstall is allowed.
 */
public class BestExcelDeviceAdminReceiver extends DeviceAdminReceiver {
}
