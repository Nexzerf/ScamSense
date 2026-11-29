package com.scamsense.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One screen of a guided procedure. */
class WizardStep(
    val icon: ImageVector,
    val title: String,
    val body: String,
    /** Optional helper button, e.g. "open Wi-Fi settings". */
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    /** Live status for this step (e.g. "connected ✓"). */
    val extra: (@Composable () -> Unit)? = null,
    /** False keeps "Next" disabled until the step is really done. */
    val canProceed: Boolean = true,
    /** Label for the Next button while [canProceed] is false. */
    val waitingLabel: String = "ถัดไป",
)

/**
 * Full-screen, one-step-at-a-time guide for older users: progress bar, a big icon, one
 * instruction, one helper button, then Back / Next. Long procedures never appear as a
 * wall of numbered text.
 *
 * [step]/[onStep] can be supplied to drive the wizard from outside (auto-advance).
 */
@Composable
fun StepWizard(
    title: String,
    steps: List<WizardStep>,
    onClose: () -> Unit,
    onFinish: () -> Unit = onClose,
    step: Int? = null,
    onStep: ((Int) -> Unit)? = null,
) {
    var local by rememberSaveable { mutableIntStateOf(0) }
    val current = (step ?: local).coerceIn(0, steps.lastIndex)
    fun go(i: Int) { if (onStep != null) onStep(i) else local = i }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                // ---- top: close + title + "step x of n"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Rounded.Close, "ปิด", onClose)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text("ขั้นที่ ${current + 1} จาก ${steps.size}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.indices.forEach { i ->
                        val fill by animateFloatAsState(if (i <= current) 1f else 0f, tween(300), label = "seg")
                        Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(fill).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
                        }
                    }
                }

                // ---- the step
                AnimatedContent(
                    targetState = current,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(320, easing = EmphasizedEasing)) { it / 6 * dir } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(320, easing = EmphasizedEasing)) { -it / 6 * dir } + fadeOut(tween(160)))
                    },
                    label = "wizard",
                    modifier = Modifier.weight(1f),
                ) { i ->
                    val s = steps[i]
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(104.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Icon(s.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) }
                        Spacer(Modifier.height(24.dp))
                        Text(s.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
                        Spacer(Modifier.height(10.dp))
                        Text(s.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (s.actionLabel != null && s.onAction != null) {
                            Spacer(Modifier.height(20.dp))
                            OutlinedButton(
                                onClick = s.onAction,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                shape = RoundedCornerShape(28.dp),
                            ) { Text(s.actionLabel, style = MaterialTheme.typography.titleSmall) }
                        }
                        s.extra?.let {
                            Spacer(Modifier.height(16.dp))
                            it()
                        }
                    }
                }

                // ---- bottom: back / next
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (current > 0) {
                        TextButton(onClick = { go(current - 1) }, modifier = Modifier.heightIn(min = 56.dp)) {
                            Text("ย้อนกลับ", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val last = current == steps.lastIndex
                    Button(
                        onClick = { if (last) onFinish() else go(current + 1) },
                        enabled = steps[current].canProceed,
                        modifier = Modifier.heightIn(min = 56.dp).weight(1.4f),
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Text(
                            when {
                                !steps[current].canProceed -> steps[current].waitingLabel
                                last -> "เสร็จแล้ว"
                                else -> "ถัดไป"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
}
