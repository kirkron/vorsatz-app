package de.kronhardt.vorsatz.lock

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import de.kronhardt.vorsatz.ui.a11yHeading
import de.kronhardt.vorsatz.ui.a11yLive
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import kotlinx.coroutines.launch

/**
 * The block overlay (FR-LCK-2, prototype "overlay"): states why (disclosure, §5.5), offers [Plan now], postponing on
 * alarm-free days (FR-TRG-4) and emergency access by holding 3 s (FR-LCK-5). Neutral copy, no failure colors.
 */
@Composable
fun BlockOverlay(
    appLabel: String,
    lock: LockRepository,
    usualMinutes: suspend () -> Int?,
    onPlanNow: () -> Unit,
    onEmergency: (Long) -> Unit,
    onPostpone: (Long) -> Unit,
    onHome: () -> Unit,
) {
    var usual by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { usual = usualMinutes() }
    var choosing by remember { mutableStateOf(false) }
    val time = rememberTimeFormatter(lock.zone())
    val setup = lock.setupDate
    val paneTitle = stringResource(R.string.overlay_title, appLabel)
    // D-90: TalkBack announces the screen as a pane, and its title as soon as it appears
    Surface(Modifier.fillMaxSize().semantics { this.paneTitle = paneTitle }, color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                Modifier.padding(top = 32.dp).size(64.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_lock), null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp)) }
            Text(paneTitle, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading().a11yLive())
            Text(
                listOfNotNull(
                    usual?.let { stringResource(R.string.plan_time_usual, it) } ?: stringResource(R.string.plan_time_few),
                    setup?.let { stringResource(R.string.overlay_setup, TaskFormat.fullDate(it)) },
                ).joinToString(" "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onPlanNow, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).e2eBounds("plan_now")) {
                Icon(painterResource(R.drawable.ic_event), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.plan_card_start), style = MaterialTheme.typography.titleMedium)
            }
            if (lock.canPostpone()) OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.overlay_no_alarm), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SuggestionChip(onClick = { onPostpone(30) }, label = { Text(stringResource(R.string.overlay_postpone_30)) }, modifier = Modifier.e2eBounds("postpone_30"))
                        SuggestionChip(onClick = { onPostpone(60) }, label = { Text(stringResource(R.string.overlay_postpone_60)) })
                    }
                    Text(stringResource(R.string.overlay_postpone_until, time(lock.latestPostpone())), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.weight(1f))
            if (choosing) {
                Text(stringResource(R.string.emergency_q), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yHeading().a11yLive())
                Text(stringResource(R.string.emergency_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lock.emergencyMinutes.forEach { m ->
                        SuggestionChip(onClick = { onEmergency(m) }, label = { Text(stringResource(R.string.emergency_minutes, m)) }, modifier = Modifier.e2eBounds("emergency_$m"))
                    }
                    TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) }
                }
            } else {
                HoldButton(stringResource(R.string.emergency_hold), onHeld = { choosing = true })
            }
            TextButton(onClick = onHome, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.overlay_home)) }
        }
    }
}

/** Press and hold for 3 s (FR-LCK-5). A fill shows the progress; letting go early resets it. TalkBack: long-press action. */
@Composable
private fun HoldButton(label: String, onHeld: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).e2eBounds("emergency_hold").clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            // D-90: one node for TalkBack; double-tap or double-tap-and-hold opens it (assistive tech can't time a 3 s hold)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { onHeld(); true }
                onLongClick(label) { onHeld(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.snapTo(0f)
                        // the hold always takes 3 s: with "Remove animations" on, Compose would otherwise shrink the tween to
                        // nothing and a tap would open emergency access (FR-LCK-5)
                        withContext(RealTime) { progress.animateTo(1f, tween(3000, easing = LinearEasing)) }
                        onHeld()
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) { job.cancel(); scope.launch { progress.animateTo(0f, tween(150)) } }
                })
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(MaterialTheme.colorScheme.secondaryContainer))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_lock_open), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Debug builds only (D-55): logs a control's centre in screen coordinates. uiautomator suspends accessibility
 * services (and with them this overlay) while it reads the screen, so tools/e2e taps the overlay by these positions.
 */
private fun Modifier.e2eBounds(tag: String): Modifier =
    if (!de.kronhardt.vorsatz.BuildConfig.DEBUG) this
    else onGloballyPositioned { c ->
        val p = c.positionOnScreen()
        android.util.Log.d("VorsatzE2E", "$tag ${(p.x + c.size.width / 2).toInt()} ${(p.y + c.size.height / 2).toInt()}")
    }

/** Animation timing that ignores the system animator scale (the emergency hold must always take 3 s). */
private object RealTime : androidx.compose.ui.MotionDurationScale {
    override val scaleFactor: Float get() = 1f
}
