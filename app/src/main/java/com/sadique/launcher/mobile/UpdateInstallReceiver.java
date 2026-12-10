package com.sadique.launcher.mobile;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/** Receives Android's signed-package installation result and opens its required user confirmation. */
public final class UpdateInstallReceiver extends BroadcastReceiver {
    static final String ACTION_INSTALL_RESULT = "com.sadique.launcher.mobile.UPDATE_INSTALL_RESULT";

    @Override public void onReceive(Context context, Intent result) {
        int status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm;
            if (Build.VERSION.SDK_INT >= 33) confirm = result.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
            else {
                //noinspection deprecation
                confirm = result.getParcelableExtra(Intent.EXTRA_INTENT);
            }
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { context.startActivity(confirm); }
                catch (RuntimeException blocked) {
                    Toast.makeText(context, "Open Android's update confirmation to finish installing.", Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        if (status != PackageInstaller.STATUS_SUCCESS) {
            String message = result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(context, message == null || message.isEmpty()
                    ? "Android could not install the update." : message, Toast.LENGTH_LONG).show();
        }
    }
}
