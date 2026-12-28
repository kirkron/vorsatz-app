package de.kronhardt.vorsatz.capture

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.tasks.TaskDraft
import de.kronhardt.vorsatz.tasks.TaskEditorViewModel
import de.kronhardt.vorsatz.tasks.TaskTunnelScreen
import de.kronhardt.vorsatz.ui.theme.VorsatzTheme
import java.time.LocalDate

/**
 * Quick capture (FR-TSK-4/5): opened from the Quick Settings tile and the share sheet. Shows only the task
 * tunnel and closes after saving. Never blocked, even during a lock (FR-TSK-5).
 */
class CaptureActivity : ComponentActivity() {
    private val vm: TaskEditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startCapture(intent, savedInstanceState == null)
        setContent {
            VorsatzTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    val state by vm.state.collectAsStateWithLifecycle()
                    TaskTunnelScreen(
                        vm = vm, state = state, today = LocalDate.now(),
                        onClose = { finish() },
                        onSaved = { _, _ -> Toast.makeText(this, R.string.snack_saved, Toast.LENGTH_SHORT).show(); finish() },
                        onDelete = null,
                    )
                }
            }
        }
    }

    /** singleTask: a second share/tile tap while open starts a fresh draft with the new content. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startCapture(intent, firstTime = true)
    }

    /** Prefill text and copy shared images (D-52). Images are copied once, not again after rotation. */
    private fun startCapture(intent: Intent, firstTime: Boolean) {
        vm.open(key = "capture-${intent.hashCode()}", prefill = prefillFrom(intent))
        if (firstTime) {
            val images = sharedImages(intent)
            if (images.isNotEmpty()) vm.attachShared(images, intent.type)
        }
    }

    companion object {
        /** Shared text -> title/notes per [SharePrefill] (D-52). */
        fun prefillFrom(intent: Intent?): TaskDraft {
            if (intent?.action != Intent.ACTION_SEND && intent?.action != Intent.ACTION_SEND_MULTIPLE) return TaskDraft()
            val r = SharePrefill.of(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            return TaskDraft(title = r.title, notes = r.notes)
        }

        @Suppress("DEPRECATION")
        fun sharedImages(intent: Intent): List<Uri> {
            val type = intent.type.orEmpty()
            if (!type.startsWith("image/") && type != "*/*") return emptyList()
            return when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(
                    if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM),
                )
                Intent.ACTION_SEND_MULTIPLE ->
                    (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
                else -> emptyList()
            }
        }

    }
}
