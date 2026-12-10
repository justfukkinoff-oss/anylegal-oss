package ai.anylegal.prose.legal

import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline statutory deadline and gate arithmetic for federal habeas corpus and
 * direct criminal appeals.
 *
 * Sources: 28 U.S.C. § 2244(d), § 2244(b), § 2253(c), § 2254(b), (d), (e),
 * § 2255(f), (h); Fed. R. App. P. 4(b); Sup. Ct. R. 13.1.
 *
 * This is arithmetic and a checklist. It is not legal advice, and statutes
 * change. Every result carries that warning.
 */
object LegalTools {

    const val CERT_PETITION_DAYS = 90L
    const val AEDPA_LIMIT_DAYS = 365L
    const val CRIMINAL_NOTICE_OF_APPEAL_DAYS = 14L
    const val APPEAL_EXTENSION_DAYS = 30L

    private const val DISCLAIMER =
        "Arithmetic only. Not legal advice. Check the current statute, the local rules, " +
            "and the court's docket before you rely on any date."

    /**
     * AEDPA one-year limitation date.
     *
     * Trigger A: the date the judgment became final. For a state prisoner that
     * is the end of direct review plus 90 days to petition for certiorari
     * (Sup. Ct. R. 13.1). For a federal prisoner it is the same rule after the
     * court of appeals mandate.
     * Trigger B: removal of the unconstitutional state-created impediment.
     * Trigger C: the date a new retroactive right was first recognized.
     * Trigger D: the date the factual predicate could have been discovered.
     */
    fun aedpaDeadline(input: JSONObject): JSONObject {
        val path = input.optString("path", "2254")
        val trigger = input.optString("trigger", "A").uppercase()
        val certDays = input.optLong("cert_days", CERT_PETITION_DAYS)
        val tollingDays = input.optLong("tolling_days", 0L)

        val result = JSONObject()
        result.put("path", "28 U.S.C. " + (if (path == "2255") "§ 2255" else "§ 2254"))
        result.put("trigger", trigger)
        result.put("disclaimer", DISCLAIMER)

        val baseDate: LocalDate
        val triggerText: String
        when (trigger) {
            "A" -> {
                val judgment = parseDate(input.optString("judgment_date", ""))
                    ?: return error("judgment_date is required for trigger A (ISO yyyy-MM-dd)")
                baseDate = judgment.plusDays(certDays)
                triggerText = "Judgment became final on $baseDate, that is $judgment plus $certDays " +
                    "days to seek certiorari (Sup. Ct. R. 13.1)."
            }
            "B" -> {
                baseDate = parseDate(input.optString("impediment_removed_date", ""))
                    ?: return error("impediment_removed_date is required for trigger B")
                triggerText = "The state-created impediment was removed on $baseDate."
            }
            "C" -> {
                baseDate = parseDate(input.optString("right_recognized_date", ""))
                    ?: return error("right_recognized_date is required for trigger C")
                triggerText = "The asserted right was first recognized on $baseDate and must be " +
                    "retroactively applicable on collateral review."
            }
            "D" -> {
                baseDate = parseDate(input.optString("facts_discovered_date", ""))
                    ?: return error("facts_discovered_date is required for trigger D")
                triggerText = "The factual predicate could have been discovered with due diligence on $baseDate."
            }
            else -> return error("trigger must be A, B, C or D")
        }

        val limit = baseDate.plusDays(AEDPA_LIMIT_DAYS)
        val withTolling = limit.plusDays(tollingDays)
        val today = LocalDate.now()

        result.put("start_date", baseDate.toString())
        result.put("one_year_date", limit.toString())
        result.put("tolled_days", tollingDays)
        result.put("filing_deadline", withTolling.toString())
        result.put("days_remaining", java.time.temporal.ChronoUnit.DAYS.between(today, withTolling))
        result.put("expired", today.isAfter(withTolling))
        result.put("trigger_explanation", triggerText)
        result.put(
            "tolling_note",
            "§ 2244(d)(2) tolls the year while a properly filed state post-conviction application is " +
                "pending. Count only the days the state court had the application under review. " +
                "Untimely or improperly filed state motions do not toll."
        )
        result.put(
            "mailbox_rule",
            "A pro se prisoner's petition is filed when it is handed to prison officials for mailing " +
                "(Houston v. Lack, 487 U.S. 266 (1988)). Keep the receipt."
        )
        result.put(
            "equitable_tolling",
            "Equitable tolling needs (1) extraordinary circumstances and (2) reasonable diligence " +
                "by the petitioner. Holland v. Florida, 560 U.S. 631 (2010)."
        )
        return result
    }

    /** Notice of appeal arithmetic for a federal criminal judgment. */
    fun appealDeadline(input: JSONObject): JSONObject {
        val judgment = parseDate(input.optString("judgment_date", ""))
            ?: return error("judgment_date is required (ISO yyyy-MM-dd)")
        val deadline = judgment.plusDays(CRIMINAL_NOTICE_OF_APPEAL_DAYS)
        val extension = deadline.plusDays(APPEAL_EXTENSION_DAYS)
        return JSONObject().apply {
            put("judgment_date", judgment.toString())
            put("notice_of_appeal_deadline", deadline.toString())
            put("extension_motion_deadline", extension.toString())
            put(
                "cite",
                "Fed. R. App. P. 4(b)(1)(A): 14 days after entry of judgment. " +
                    "Rule 4(b)(4): the district court may extend up to 30 more days with good cause " +
                    "on a motion filed within 14 days after the 14-day period."
            )
            put("reminder", "A late notice of appeal does not divest the court of appeals, but the " +
                "government can move to dismiss. File the notice first, argue later.")
            put("disclaimer", DISCLAIMER)
        }
    }

    /**
     * Pre-filing screen: custody, exhaustion, procedural default, second or
     * successive bar, timeliness, certificate of appealability.
     */
    fun habeasScreen(input: JSONObject): JSONObject {
        val path = input.optString("path", "2254")
        val state = path != "2255"
        val gates = JSONArray()

        fun gate(name: String, ok: Boolean, cite: String, action: String) {
            gates.put(
                JSONObject()
                    .put("gate", name)
                    .put("status", if (ok) "PASS" else "FAIL")
                    .put("cite", cite)
                    .put("action", action)
            )
        }

        gate(
            "Custody",
            input.optBoolean("in_custody", true),
            if (state) "28 U.S.C. § 2254(a)" else "28 U.S.C. § 2255(a)",
            "The petitioner must be in custody under the challenged judgment when the petition is filed.",
        )

        val claims = input.optJSONArray("claims") ?: JSONArray()
        var exhaustedClaims = 0
        var unexhausted = 0
        for (i in 0 until claims.length()) {
            val claim = claims.optJSONObject(i) ?: continue
            if (claim.optBoolean("exhausted", false)) exhaustedClaims++ else unexhausted++
        }
        val stateRemedyAvailable = input.optBoolean("state_remedy_available", true)
        gate(
            "Exhaustion",
            !state || unexhausted == 0 || !stateRemedyAvailable,
            "28 U.S.C. § 2254(b)(1)(A)-(B)",
            if (!state) "§ 2255 has no exhaustion requirement. Raise the claim in the § 2255 motion."
            else if (unexhausted > 0 && stateRemedyAvailable)
                "$unexhausted claim(s) not exhausted. Present each claim to the state appellate court once, " +
                    "then either exhaust or ask the federal court to stay and abey under Rhines v. Weber, 544 U.S. 269 (2005)."
            else "Every claim was presented to the state courts in one complete round."
        )

        gate(
            "Timeliness",
            input.optBoolean("deadline_ok", true),
            "28 U.S.C. § 2244(d)(1)",
            if (input.optBoolean("deadline_ok", true)) "Deadline met. Record the trigger date in the petition."
            else "Deadline passed. Plead actual innocence under McQuiggin v. Perkins, 569 U.S. 383 (2013) " +
                "or equitable tolling under Holland v. Florida. Attach new evidence.",
        )

        gate(
            "Procedural default",
            input.optBoolean("claim_presented_state", true) || input.optBoolean("cause_and_prejudice", false),
            "Coleman v. Thompson, 501 U.S. 722 (1991); Martinez v. Ryan, 566 U.S. 1 (2012)",
            "A claim not raised in state court is defaulted unless the petitioner shows cause and prejudice " +
                "or a fundamental miscarriage of justice. Martinez can supply cause for ineffective " +
                "assistance of trial counsel when state law requires that claim in a collateral proceeding.",
        )

        val priorPetition = input.optBoolean("prior_petition", false)
        val newEvidence = input.optBoolean("new_evidence", false)
        val newRule = input.optBoolean("new_rule_retroactive", false)
        gate(
            "Second or successive",
            !priorPetition || newEvidence || newRule,
            if (state) "28 U.S.C. § 2244(b)(2), (3)" else "28 U.S.C. § 2255(h)",
            if (!priorPetition) "First petition. No authorization needed."
            else "A second petition needs authorization from the court of appeals: a panel must find a prima facie " +
                "showing of a new retroactive rule of constitutional law, or new evidence that no reasonable " +
                "factfinder would have found the petitioner guilty. Move in the circuit first, under § 2244(b)(3).",
        )

        gate(
            "Certificate of appealability",
            input.optBoolean("has_coa", false) || input.optBoolean("district_court_denied", false),
            "28 U.S.C. § 2253(c)(2)",
            "If the district court denies the petition, no appeal runs until a COA issues. The request is a " +
                "substantial showing of the denial of a constitutional right. Ask for a COA in the same notice " +
                "of appeal (Fed. R. App. P. 22(b)).",
        )

        gate(
            "Standard of review",
            true,
            "28 U.S.C. § 2254(d)",
            "For a state judgment, relief needs the state court's decision to be contrary to, or an " +
                "unreasonable application of, clearly established federal law, or based on an unreasonable " +
                "determination of the facts. That is a high bar. State it in the petition.",
        )

        gate(
            "Evidentiary hearing",
            input.optBoolean("new_evidence", false),
            "28 U.S.C. § 2254(e)(2); Shinn v. Ramirez, 596 U.S. 366 (2022)",
            "A hearing is available only if the petitioner was diligent in state court, or § 2254(e)(2)(B) " +
                "applies: a new retroactive rule plus clear and convincing evidence of actual innocence. " +
                "Review is limited to the state record.",
        )

        return JSONObject().apply {
            put("path", if (state) "28 U.S.C. § 2254" else "28 U.S.C. § 2255")
            put("gates", gates)
            put("claims_total", claims.length())
            put("claims_exhausted", exhaustedClaims)
            put("claims_unexhausted", unexhausted)
            put("next_step", nextStep(gates))
            put("disclaimer", DISCLAIMER)
        }
    }

    private fun nextStep(gates: JSONArray): String {
        for (i in 0 until gates.length()) {
            val gate = gates.getJSONObject(i)
            if (gate.getString("status") == "FAIL") {
                return "Fix ${gate.getString("gate")} first. ${gate.getString("action")}"
            }
        }
        return "All gates pass on the facts you entered. Build the petition: caption, " +
            "jurisdictional statement, procedural history, claims with record cites, " +
            "and a prayer for relief."
    }

    private fun parseDate(text: String): LocalDate? {
        if (text.isBlank()) return null
        return try {
            LocalDate.parse(text.trim())
        } catch (e: DateTimeParseException) {
            null
        }
    }

    private fun error(message: String): JSONObject =
        JSONObject().put("error", message).put("disclaimer", DISCLAIMER)
}
