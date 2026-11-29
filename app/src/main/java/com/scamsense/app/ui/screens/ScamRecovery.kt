package com.scamsense.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AppShortcut
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.scamsense.app.data.AppSettings
import com.scamsense.app.ui.components.StepWizard
import com.scamsense.app.ui.components.WizardStep
import com.scamsense.app.util.Intents

/** Thai banks' 24-hour call centres (to freeze an account / card). Also on the back of the card. */
val BANK_HOTLINES: List<Pair<String, String>> = listOf(
    "กสิกรไทย (K PLUS)" to "02-888-8888",
    "ไทยพาณิชย์ (SCB)" to "02-777-7777",
    "กรุงไทย" to "02-111-1111",
    "กรุงเทพ (บัวหลวง)" to "1333",
    "กรุงศรี" to "1572",
    "ทีทีบี (ttb)" to "1428",
    "ออมสิน" to "1115",
    "ธ.ก.ส." to "02-555-0555",
    "อาคารสงเคราะห์ (ธอส.)" to "02-645-9000",
    "ยูโอบี (UOB)" to "02-285-1555",
    "ซีไอเอ็มบี ไทย" to "02-626-7777",
    "เกียรตินาคินภัทร (KKP)" to "02-165-5555",
    "แลนด์ แอนด์ เฮ้าส์ (LH Bank)" to "1327",
    "ทรูมันนี่ (TrueMoney)" to "1240",
)

const val POLICE_ONLINE_URL = "https://thaipoliceonline.go.th"

/** Message to the caregiver: plain, no link. */
fun scammedMessage(name: String): String =
    "ScamSense: เจ้าของเครื่องนี้อาจโดนมิจฉาชีพหลอกให้โอนเงิน กรุณาโทรกลับด่วน " +
        "แล้วช่วยกันแจ้งธนาคารและโทร 1441 ให้ระงับบัญชีคนร้าย${if (name.isNotBlank()) " ($name)" else ""}"

/**
 * "I've been scammed — what now?" One step at a time, in the order that gives the best
 * chance of getting money back: stop, freeze the scammer's account (1441), call the bank,
 * report to the police online, keep evidence, tell family, clean the phone.
 */
@Composable
fun ScamRecoveryWizard(
    settings: AppSettings,
    onClose: () -> Unit,
    onOpenAppScan: () -> Unit,
    onSetupCaregiver: () -> Unit,
) {
    val context = LocalContext.current
    val name = settings.caregiverName.ifBlank { "ลูกหลาน" }
    val steps = listOf(
        WizardStep(
            Icons.Rounded.PanTool, "หยุดคุยกับคนร้ายก่อน",
            "วางสาย เลิกตอบแชท และไม่โอนเพิ่ม แม้เขาจะขู่ หรือบอกว่าโอนอีกนิดจะได้เงินคืน\n\n" +
                "ระวังคนที่อ้างว่า \"ช่วยตามเงินคืนได้\" แต่ขอค่าธรรมเนียม นั่นคือการหลอกซ้ำ",
        ),
        WizardStep(
            Icons.Rounded.SupportAgent, "โทร 1441 ให้ระงับบัญชีคนร้าย",
            "ศูนย์ AOC 1441 รับเรื่องตลอด 24 ชั่วโมง และสั่งระงับบัญชีที่รับเงินได้ทันที\n\n" +
                "ยิ่งโทรเร็ว ยิ่งมีโอกาสได้เงินคืน เตรียมเลขบัญชีที่โอนไป จำนวนเงิน และเวลา",
            actionLabel = "โทร 1441 เดี๋ยวนี้",
            onAction = { Intents.dial(context, Intents.AOC_HOTLINE) },
        ),
        WizardStep(
            Icons.Rounded.AccountBalance, "โทรหาธนาคารของคุณ",
            "แจ้งว่าโดนหลอกโอนเงิน ขอระงับบัญชีหรือบัตร และเปลี่ยนรหัสแอปธนาคาร\n" +
                "(เบอร์ที่ถูกต้องดูได้ที่หลังบัตร ATM หรือในแอปธนาคาร)",
            extra = { BankList { Intents.dial(context, it) } },
        ),
        WizardStep(
            Icons.Rounded.LocalPolice, "แจ้งความออนไลน์",
            "แจ้งความได้ที่เว็บ thaipoliceonline.go.th ตลอด 24 ชั่วโมง ไม่ต้องไปโรงพัก\n\n" +
                "หรือไปสถานีตำรวจใกล้บ้าน ใบแจ้งความใช้ประกอบการขอเงินคืนจากธนาคาร",
            actionLabel = "เปิดเว็บแจ้งความออนไลน์",
            onAction = { Intents.openUrl(context, POLICE_ONLINE_URL) },
        ),
        WizardStep(
            Icons.Rounded.PhotoCamera, "เก็บหลักฐานไว้",
            "อย่าลบแชทหรือ SMS ให้แคปหน้าจอเก็บไว้:\n" +
                "• เบอร์โทรหรือ LINE ของคนร้าย\n• เลขบัญชีและชื่อบัญชีที่โอนไป\n• สลิปการโอน วันที่ และเวลา\n• ลิงก์หรือแอปที่ถูกให้กด/ติดตั้ง",
        ),
        if (settings.hasCaregiver) WizardStep(
            Icons.Rounded.FamilyRestroom, "บอก$name",
            "ไม่ต้องอาย ใคร ๆ ก็โดนหลอกได้ ให้$name ช่วยโทรหาธนาคารและติดตามเรื่อง",
            actionLabel = "ส่งข้อความหา$name",
            onAction = { Intents.smsCaregiver(context, settings.caregiverPhone, scammedMessage(settings.caregiverName)) },
            extra = {
                TextLink("หรือโทรหา$name") { Intents.dial(context, settings.caregiverPhone) }
            },
        ) else WizardStep(
            Icons.Rounded.FamilyRestroom, "บอกลูกหลานหรือคนที่ไว้ใจ",
            "ไม่ต้องอาย ใคร ๆ ก็โดนหลอกได้ ให้คนที่ไว้ใจช่วยโทรหาธนาคารและติดตามเรื่อง\n\n" +
                "บันทึกเบอร์ผู้ดูแลไว้ ScamSense จะส่ง SMS เตือนให้เองครั้งต่อไป",
            actionLabel = "เพิ่มผู้ดูแล",
            onAction = onSetupCaregiver,
        ),
        WizardStep(
            Icons.Rounded.AppShortcut, "ตรวจเครื่องและเปลี่ยนรหัส",
            "ถ้าเคยติดตั้งแอปตามที่คนร้ายบอก ให้ลบทิ้ง แล้วเปลี่ยนรหัสแอปธนาคาร อีเมล และ LINE\n\n" +
                "ScamSense ตรวจหาแอปควบคุมเครื่องและแอปปลอมให้ได้",
            actionLabel = "ตรวจแอปในเครื่อง",
            onAction = onOpenAppScan,
        ),
    )
    StepWizard(title = "โดนหลอกแล้ว ทำอย่างไร", steps = steps, onClose = onClose)
}

@Composable
private fun BankList(onDial: (String) -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            BANK_HOTLINES.forEach { (bank, number) ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onDial(number) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(bank, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(number, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.Call, "โทร", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun TextLink(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 52.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}
