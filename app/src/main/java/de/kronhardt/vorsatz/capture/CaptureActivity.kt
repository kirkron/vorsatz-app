package de.kronhardt.vorsatz.capture

import android.content.Intent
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
        vm.open(key = "capture-${intent.hashCode()}", prefill = prefillFrom(intent))
        setContent {
            VorsatzTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    val state by vm.state.collectAsStateWithLifecycle()
                    TaskTunnelScreen(
                        vm = vm, state = state, today = LocalDate.now(),
                        onClose = { finish() },
                        onSaved = { Toast.makeText(this, R.string.snack_saved, Toast.LENGTH_SHORT).show(); finish() },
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
        vm.open(key = "capture-${intent.hashCode()}", prefill = prefillFrom(intent))
    }

    companion object {
        private const val TITLE_MAX = 80

        /** Shared text: short single line -> title; longer text -> first line as title, full text in notes. */
        fun prefillFrom(intent: Intent?): TaskDraft =
            if (intent?.action != Intent.ACTION_SEND) TaskDraft()
            else prefill(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getStringExtra(Intent.EXTRA_TEXT))

        /** Pure part of [prefillFrom], unit-tested. */
        fun prefill(subjectExtra: String?, textExtra: String?): TaskDraft {
            val subject = subjectExtra?.trim().orEmpty()
            val text = textExtra?.trim().orEmpty()
            val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            val title = (subject.ifBlank { firstLine }).take(TITLE_MAX)
            val notes = if (text.length > TITLE_MAX || text.contains('\n') || (subject.isNotBlank() && text.isNotBlank())) text else ""
            return TaskDraft(title = title, notes = notes)
        }
    }
}
