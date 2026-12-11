package de.kronhardt.vorsatz.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.ui.a11yHeading

private enum class MissStep { MAIN, ABILITY, MOTIVATION, PROMPT, PREP, WHY, WITH }

/**
 * D-122: "What's missing?" Asked once after the third "Not today" within 14 days ([afterNotToday]), or opened from a
 * task's actions. One question per screen (D-26): what's missing (Fogg, 2009: motivation, ability, prompt), then what
 * helps with that. "Nothing – just not today" closes it; nothing is required.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsMissingSheet(t: TaskEntity, afterNotToday: Boolean, onDismiss: () -> Unit, onHelp: (Help) -> Unit, onBreakdown: () -> Unit) {
    var step by rememberSaveable(t.id) { mutableStateOf(MissStep.MAIN) }
    var text by rememberSaveable(t.id) { mutableStateOf("") }
    val hasHelps = t.whyNote != null || t.withNote != null || t.startMin != null || t.nudgeFree
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
            val back = when (step) {
                MissStep.MAIN -> null
                MissStep.PREP -> MissStep.ABILITY
                MissStep.WHY, MissStep.WITH -> MissStep.MOTIVATION
                else -> MissStep.MAIN
            }
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (back != null) IconButton(onClick = { step = back }) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) }
                Text(
                    stringResource(when (step) {
                        MissStep.MAIN -> R.string.miss_title
                        MissStep.ABILITY -> R.string.miss_ability_title
                        MissStep.MOTIVATION -> R.string.miss_motivation_title
                        MissStep.PROMPT -> R.string.miss_prompt_title
                        MissStep.PREP -> R.string.miss_prep_q
                        MissStep.WHY -> R.string.miss_why_q
                        MissStep.WITH -> R.string.miss_with_q
                    }),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = if (back == null) 12.dp else 4.dp, top = 8.dp, bottom = 8.dp).a11yHeading(),
                )
            }
            Text(t.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp))
            when (step) {
                MissStep.MAIN -> {
                    Text(stringResource(if (afterNotToday) R.string.miss_body_after else R.string.miss_body_manual),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                    Option(stringResource(R.string.miss_motivation), stringResource(R.string.miss_motivation_sub)) { step = MissStep.MOTIVATION }
                    Option(stringResource(R.string.miss_ability), stringResource(R.string.miss_ability_sub)) { step = MissStep.ABILITY }
                    Option(stringResource(R.string.miss_prompt), stringResource(R.string.miss_prompt_sub)) { step = MissStep.PROMPT }
                    Option(stringResource(R.string.miss_nothing), null, onClick = onDismiss)
                    if (hasHelps) Option(stringResource(R.string.miss_clear), null) { onHelp(Help.Clear) }
                }
                MissStep.ABILITY -> {
                    // a recurring task comes back as a whole; breaking it down is for one-off tasks (as in the task actions)
                    if (t.recurrence() == Recurrence.None) Option(stringResource(R.string.miss_split), stringResource(R.string.miss_split_sub), onClick = onBreakdown)
                    Option(stringResource(R.string.miss_start), stringResource(R.string.miss_start_sub)) { onHelp(Help.JustStart) }
                    Option(stringResource(R.string.miss_prep), stringResource(R.string.miss_prep_sub)) { text = ""; step = MissStep.PREP }
                }
                MissStep.MOTIVATION -> {
                    Option(stringResource(R.string.miss_why), stringResource(R.string.miss_why_sub)) { text = t.whyNote.orEmpty(); step = MissStep.WHY }
                    Option(stringResource(R.string.miss_with), stringResource(R.string.miss_with_sub)) { text = t.withNote.orEmpty(); step = MissStep.WITH }
                }
                MissStep.PROMPT -> {
                    Text(stringResource(R.string.miss_prompt_body), modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                    Button(onClick = { onHelp(Help.NudgeFree) }, modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
                        Text(stringResource(R.string.miss_prompt_ok))
                    }
                }
                MissStep.PREP, MissStep.WHY, MissStep.WITH -> {
                    val hint = when (step) { MissStep.PREP -> R.string.miss_prep_hint; MissStep.WHY -> R.string.miss_why_hint; else -> R.string.miss_with_hint }
                    Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(text, { text = it }, placeholder = { Text(stringResource(hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = { onHelp(when (step) { MissStep.PREP -> Help.Prep(text); MissStep.WHY -> Help.Why(text); else -> Help.With(text) }) },
                            enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.save)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Option(title: String, sub: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
    )
}

/** D-122: the helps as short lines (suggestion card, task tags). */
object Helps {
    fun lines(c: android.content.Context, t: TaskEntity): List<String> = listOfNotNull(
        t.whyNote?.let { c.getString(R.string.help_why, it) },
        t.withNote?.let { c.getString(R.string.help_with, it) },
        c.getString(R.string.help_start).takeIf { t.startMin != null },
        c.getString(R.string.help_nudge).takeIf { t.nudgeFree },
    )

    fun doneText(c: android.content.Context, help: Help, title: String): String = when (help) {
        Help.JustStart -> c.getString(R.string.miss_done_start, title)
        is Help.Prep -> c.getString(R.string.miss_done_prep, help.title.trim())
        is Help.Why, is Help.With -> c.getString(R.string.miss_done_note, title)
        Help.NudgeFree -> c.getString(R.string.miss_done_nudge, title)
        Help.Clear -> c.getString(R.string.miss_done_clear, title)
    }
}
