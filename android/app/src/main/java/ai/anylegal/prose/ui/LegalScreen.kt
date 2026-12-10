package ai.anylegal.prose.ui

import ai.anylegal.prose.legal.LegalTools
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun LegalScreen() {
    var path by remember { mutableStateOf("2254") }
    var judgmentDate by remember { mutableStateOf("") }
    var tollingDays by remember { mutableStateOf("0") }
    var deadlineResult by remember { mutableStateOf("") }

    var inCustody by remember { mutableStateOf(true) }
    var deadlineOk by remember { mutableStateOf(true) }
    var remedyAvailable by remember { mutableStateOf(true) }
    var presentedInState by remember { mutableStateOf(true) }
    var causeAndPrejudice by remember { mutableStateOf(false) }
    var priorPetition by remember { mutableStateOf(false) }
    var newEvidence by remember { mutableStateOf(false) }
    var newRule by remember { mutableStateOf(false) }
    var districtDenied by remember { mutableStateOf(false) }
    var gateResult by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Habeas desk", style = MaterialTheme.typography.titleMedium)
        Text(
            "Offline arithmetic and a gate checklist for § 2254 and § 2255. Works with no network and no API key.",
            style = MaterialTheme.typography.bodySmall,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AEDPA one-year deadline", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { path = "2254" },
                        enabled = path != "2254",
                    ) { Text("§ 2254 state") }
                    OutlinedButton(
                        onClick = { path = "2255" },
                        enabled = path != "2255",
                    ) { Text("§ 2255 federal") }
                }
                OutlinedTextField(
                    value = judgmentDate,
                    onValueChange = { judgmentDate = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("End of direct review (yyyy-MM-dd)") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = tollingDays,
                    onValueChange = { tollingDays = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Days a state post-conviction motion was pending") },
                    singleLine = true,
                )
                Button(onClick = {
                    val input = JSONObject()
                        .put("path", path)
                        .put("trigger", "A")
                        .put("judgment_date", judgmentDate.trim())
                        .put("tolling_days", tollingDays.trim().toLongOrNull() ?: 0L)
                    deadlineResult = LegalTools.aedpaDeadline(input).toString(2)
                }) { Text("Compute") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Pre-filing gates", style = MaterialTheme.typography.titleSmall)
                CheckRow("In custody under the judgment", inCustody) { inCustody = it }
                CheckRow("Filing deadline met", deadlineOk) { deadlineOk = it }
                CheckRow("State remedy still available", remedyAvailable) { remedyAvailable = it }
                CheckRow("Each ground presented in state court", presentedInState) { presentedInState = it }
                CheckRow("Cause and prejudice shown", causeAndPrejudice) { causeAndPrejudice = it }
                CheckRow("Prior petition filed", priorPetition) { priorPetition = it }
                CheckRow("New evidence of actual innocence", newEvidence) { newEvidence = it }
                CheckRow("New retroactive rule of constitutional law", newRule) { newRule = it }
                CheckRow("District court already denied the petition", districtDenied) { districtDenied = it }
                Button(onClick = {
                    val claims = JSONArray()
                    claims.put(JSONObject().put("exhausted", presentedInState))
                    val input = JSONObject()
                        .put("path", path)
                        .put("in_custody", inCustody)
                        .put("deadline_ok", deadlineOk)
                        .put("state_remedy_available", remedyAvailable)
                        .put("claim_presented_state", presentedInState)
                        .put("cause_and_prejudice", causeAndPrejudice)
                        .put("prior_petition", priorPetition)
                        .put("new_evidence", newEvidence)
                        .put("new_rule_retroactive", newRule)
                        .put("district_court_denied", districtDenied)
                        .put("claims", claims)
                    gateResult = LegalTools.habeasScreen(input).toString(2)
                }) { Text("Screen the case") }
            }
        }

        if (deadlineResult.isNotBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    deadlineResult,
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        if (gateResult.isNotBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    gateResult,
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        Text(
            "Arithmetic and checklists only. Not legal advice. Confirm the current statute, the local " +
                "rules and the docket before you file.",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
