package de.kronhardt.vorsatz.capture

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Quick Settings tile "New task" (FR-TSK-4): opens the task tunnel from anywhere. */
class NewTaskTileService : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    // D-91: remembered, so the quick-capture screen can say "Tile added" (the system has no query for it)
    override fun onTileAdded() = setAdded(this, true)
    override fun onTileRemoved() = setAdded(this, false)

    companion object {
        private const val KEY = "qs_tile_added"
        fun isAdded(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean(KEY, false)
        fun setAdded(c: Context, added: Boolean) =
            c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean(KEY, added).apply()
    }
}
