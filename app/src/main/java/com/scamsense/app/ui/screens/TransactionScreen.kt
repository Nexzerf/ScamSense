package com.scamsense.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import com.scamsense.app.ui.components.GlowHeader
import com.scamsense.app.ui.components.enterUp
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.scamsense.core.engine.TransactionInput
import com.scamsense.core.engine.TransactionSituation
import com.scamsense.app.ui.components.AnalyzingIndicator
import com.scamsense.app.ui.components.BigButton
import com.scamsense.app.ui.components.SectionTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionScreen(
    analyzing: Boolean,
    onAnalyze: (TransactionInput) -> Unit,
    onBack: () -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var knows by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var note by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            GlowHeader(
                "ตรวจก่อนโอนเงิน", onBack,
                subtitle = "ตอบ 3 ข้อ รู้ทันทีว่าเสี่ยงไหม",
                icon = Icons.Rounded.Payments,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        AnimatedContent(analyzing, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tx", modifier = Modifier.padding(padding)) { busy ->
            if (busy) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AnalyzingIndicator(label = "กำลังประเมินการโอน…") }
                return@AnimatedContent
            }
            // One question per page: easier to follow than a long form.
            var page by rememberSaveable { mutableIntStateOf(0) }
            val pages = 4
            fun analyze() = onAnalyze(
                TransactionInput(
                    amount = amount.toDoubleOrNull(),
                    knowsRecipientPersonally = knows,
                    situations = TransactionSituation.entries.filter { it.name in selected }.toSet(),
                    note = note,
                ),
            )
            Column(Modifier.fillMaxSize().imePadding()) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(pages) { k ->
                            val fill by androidx.compose.animation.core.animateFloatAsState(if (k <= page) 1f else 0f, label = "seg")
                            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth(fill).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
                            }
                        }
                    }
                    Text("ขั้นที่ ${page + 1} จาก $pages", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (androidx.compose.animation.slideInHorizontally { it / 6 * dir } + fadeIn()) togetherWith
                            (androidx.compose.animation.slideOutHorizontally { -it / 6 * dir } + fadeOut())
                    },
                    label = "txPage",
                    modifier = Modifier.weight(1f),
                ) { p ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (p) {
                            0 -> {
                                PageTitle("จะโอนเงินเท่าไร", "ไม่ใส่ก็ได้")
                OutlinedTextField(
                    value = amount,
                    onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(12) },
                    label = { Text("จำนวนเงิน (บาท)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall,
                    prefix = { Text("฿ ", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                            }
                            1 -> {
                                PageTitle("รู้จักผู้รับเงินไหม", "เคยเจอตัวจริง หรือเป็นญาติ/เพื่อนที่ติดต่อได้")
                                ChoiceCard(Icons.Rounded.Person, "รู้จัก", "เคยเจอตัว หรือเป็นญาติ/เพื่อน", knows) { knows = true }
                                ChoiceCard(Icons.Rounded.PersonSearch, "ไม่รู้จัก", "รู้จักแค่ทางโทรศัพท์หรือออนไลน์", !knows) { knows = false }
                            }
                            2 -> {
                                PageTitle("มีเหตุการณ์เหล่านี้ไหม", if (selected.isEmpty()) "เลือกได้หลายข้อ ไม่มีก็ข้ามได้" else "เลือกแล้ว ${selected.size} ข้อ")
                TransactionSituation.entries.forEachIndexed { idx, s ->
                    val checked = s.name in selected
                    val border by androidx.compose.animation.animateColorAsState(
                        if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "b",
                    )
                    val fill by androidx.compose.animation.animateColorAsState(
                        if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface, label = "f",
                    )
                    Card(
                        modifier = Modifier.enterUp(idx),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = fill),
                        border = BorderStroke(if (checked) 2.dp else 1.dp, border),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                                .toggleable(value = checked, role = Role.Checkbox, onValueChange = {
                                    selected = if (checked) selected - s.name else selected + s.name
                                })
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckDot(checked)
                            Spacer(Modifier.width(10.dp))
                            Text(s.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        }
                    }
                }

                            }
                            else -> {
                                PageTitle("เขาบอกว่าอะไร", "ไม่บังคับ ใส่แล้วช่วยให้ตรวจแม่นขึ้น")
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(1000) },
                    label = { Text("เขาบอกว่าอะไร (ไม่บังคับ)") },
                    minLines = 2,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(24.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                            }
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (page > 0) {
                        androidx.compose.material3.TextButton(onClick = { page-- }, modifier = Modifier.heightIn(min = 56.dp)) {
                            Text("ย้อนกลับ", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    BigButton(
                        if (page < pages - 1) "ถัดไป" else "ประเมินความเสี่ยง",
                        icon = if (page < pages - 1) null else Icons.Rounded.Search,
                        onClick = { if (page < pages - 1) page++ else analyze() },
                        modifier = Modifier.weight(1.6f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Big single-choice card with a round check. */
@Composable
private fun ChoiceCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val border by androidx.compose.animation.animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "cb",
    )
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp)
                .toggleable(value = selected, role = Role.RadioButton, onValueChange = { onClick() })
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.scamsense.app.ui.components.IconChip(icon, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CheckDot(selected)
        }
    }
}

/** Round check that fills and pops when ticked (bigger and clearer than a checkbox). */
@Composable
private fun CheckDot(checked: Boolean) {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (checked) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f), label = "dot",
    )
    Box(
        Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .border(2.dp, if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp)) }
    }
}
