package app.aero.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.aero.aero

/** Tapping "Update available" in the notification starts the download. */
class UpdateActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DOWNLOAD) context.aero.updater.download()
    }

    companion object {
        const val ACTION_DOWNLOAD = "app.aero.action.DOWNLOAD_UPDATE"
    }
}

/** DownloadManager finished — verify it's our download, then offer to install. */
class DownloadCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
        if (id >= 0) context.aero.updater.onDownloadComplete(id)
    }
}
