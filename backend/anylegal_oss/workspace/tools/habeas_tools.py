"""
Habeas corpus and criminal appeal tools.

Offline arithmetic and a gate checklist for a pro se petitioner. No model call,
no network, so the numbers are reproducible and cost nothing.

Authorities: 28 U.S.C. § 2244(d), § 2244(b), § 2253(c), § 2254(b), (d), (e),
§ 2255(f), (h); Fed. R. App. P. 4(b); Sup. Ct. R. 13.1.
"""

import logging
from datetime import date, datetime, timedelta
from typing import Any, Dict, List, Optional

logger = logging.getLogger(__name__)

CERT_PETITION_DAYS = 90
AEDPA_LIMIT_DAYS = 365
CRIMINAL_NOTICE_OF_APPEAL_DAYS = 14
APPEAL_EXTENSION_DAYS = 30

DISCLAIMER = (
    "Arithmetic only. Not legal advice. Check the current statute, the local rules "
    "and the court docket before filing."
)


def _parse_date(value: Any) -> Optional[date]:
    if not value:
        return None
    if isinstance(value, date):
        return value
    text = str(value).strip()
    for fmt in ("%Y-%m-%d", "%m/%d/%Y", "%d %B %Y", "%B %d, %Y"):
        try:
            return datetime.strptime(text, fmt).date()
        except ValueError:
            continue
    return None


def legal_deadline(
    path: str = "2254",
    trigger: str = "A",
    judgment_date: Optional[str] = None,
    impediment_removed_date: Optional[str] = None,
    right_recognized_date: Optional[str] = None,
    facts_discovered_date: Optional[str] = None,
    cert_days: int = CERT_PETITION_DAYS,
    tolling_days: int = 0,
    **kwargs,
) -> Dict[str, Any]:
    """AEDPA one-year limitation date under § 2244(d)(1) or § 2255(f)."""
    trigger = (trigger or "A").upper()
    statute = "28 U.S.C. § 2255" if str(path) == "2255" else "28 U.S.C. § 2254"

    if trigger == "A":
        start = _parse_date(judgment_date)
        if start is None:
            return {"success": False, "error": "judgment_date is required for trigger A (YYYY-MM-DD)"}
        base = start + timedelta(days=int(cert_days))
        explanation = (
            f"Judgment became final on {base.isoformat()}: {start.isoformat()} plus "
            f"{cert_days} days to seek certiorari (Sup. Ct. R. 13.1)."
        )
    elif trigger == "B":
        base = _parse_date(impediment_removed_date)
        if base is None:
            return {"success": False, "error": "impediment_removed_date is required for trigger B"}
        explanation = f"The unconstitutional state-created impediment was removed on {base.isoformat()}."
    elif trigger == "C":
        base = _parse_date(right_recognized_date)
        if base is None:
            return {"success": False, "error": "right_recognized_date is required for trigger C"}
        explanation = (
            f"The asserted right was first recognized on {base.isoformat()} and must be "
            f"retroactively applicable on collateral review."
        )
    elif trigger == "D":
        base = _parse_date(facts_discovered_date)
        if base is None:
            return {"success": False, "error": "facts_discovered_date is required for trigger D"}
        explanation = (
            f"The factual predicate could have been discovered with due diligence on {base.isoformat()}."
        )
    else:
        return {"success": False, "error": "trigger must be A, B, C or D"}

    one_year = base + timedelta(days=AEDPA_LIMIT_DAYS)
    deadline = one_year + timedelta(days=int(tolling_days or 0))
    today = date.today()

    return {
        "success": True,
        "path": statute,
        "trigger": trigger,
        "start_date": base.isoformat(),
        "one_year_date": one_year.isoformat(),
        "tolled_days": int(tolling_days or 0),
        "filing_deadline": deadline.isoformat(),
        "days_remaining": (deadline - today).days,
        "expired": today > deadline,
        "trigger_explanation": explanation,
        "tolling_note": (
            "§ 2244(d)(2) tolls the year while a properly filed state post-conviction "
            "application is pending. Improperly filed or untimely state motions do not toll."
        ),
        "mailbox_rule": (
            "A pro se prisoner's petition is filed when it is given to prison officials for "
            "mailing. Houston v. Lack, 487 U.S. 266 (1988). Keep the receipt."
        ),
        "equitable_tolling": (
            "Equitable tolling needs extraordinary circumstances and reasonable diligence. "
            "Holland v. Florida, 560 U.S. 631 (2010)."
        ),
        "disclaimer": DISCLAIMER,
    }


def appeal_deadline(judgment_date: Optional[str] = None, **kwargs) -> Dict[str, Any]:
    """Notice of appeal deadline for a federal criminal judgment. Fed. R. App. P. 4(b)."""
    start = _parse_date(judgment_date)
    if start is None:
        return {"success": False, "error": "judgment_date is required (YYYY-MM-DD)"}
    deadline = start + timedelta(days=CRIMINAL_NOTICE_OF_APPEAL_DAYS)
    extension = deadline + timedelta(days=APPEAL_EXTENSION_DAYS)
    return {
        "success": True,
        "judgment_date": start.isoformat(),
        "notice_of_appeal_deadline": deadline.isoformat(),
        "extension_motion_deadline": extension.isoformat(),
        "cite": (
            "Fed. R. App. P. 4(b)(1)(A): 14 days after entry of judgment. Rule 4(b)(4): "
            "the district court may extend up to 30 more days for good cause on a motion "
            "filed within 14 days after the 14-day period expires."
        ),
        "reminder": (
            "File the notice of appeal even if the deadline looks blown. The government "
            "must move to dismiss; do not dismiss your own appeal."
        ),
        "disclaimer": DISCLAIMER,
    }


def habeas_screen(
    path: str = "2254",
    in_custody: bool = True,
    deadline_ok: bool = True,
    state_remedy_available: bool = True,
    claim_presented_state: bool = True,
    cause_and_prejudice: bool = False,
    prior_petition: bool = False,
    new_evidence: bool = False,
    new_rule_retroactive: bool = False,
    district_court_denied: bool = False,
    claims: Optional[List[Dict[str, Any]]] = None,
    **kwargs,
) -> Dict[str, Any]:
    """Gate checklist for a § 2254 or § 2255 petition."""
    state = str(path) != "2255"
    gates: List[Dict[str, str]] = []

    def gate(name: str, ok: bool, cite: str, action: str) -> None:
        gates.append(
            {
                "gate": name,
                "status": "PASS" if ok else "FAIL",
                "cite": cite,
                "action": action,
            }
        )

    gate(
        "Custody",
        bool(in_custody),
        "28 U.S.C. § 2254(a)" if state else "28 U.S.C. § 2255(a)",
        "The petitioner must be in custody under the challenged judgment when the petition is filed.",
    )

    claims_list = claims or []
    unexhausted = sum(1 for claim in claims_list if not claim.get("exhausted", False))
    gate(
        "Exhaustion",
        (not state) or unexhausted == 0 or not state_remedy_available,
        "28 U.S.C. § 2254(b)(1)(A)-(B)",
        (
            "§ 2255 has no exhaustion requirement. Raise the claim in the § 2255 motion."
            if not state
            else (
                f"{unexhausted} claim(s) not exhausted. Present each claim to the state appellate "
                "court once, then exhaust or ask for a stay and abeyance under Rhines v. Weber, "
                "544 U.S. 269 (2005)."
                if unexhausted and state_remedy_available
                else "Every claim was presented to the state courts in one complete round."
            )
        ),
    )

    gate(
        "Timeliness",
        bool(deadline_ok),
        "28 U.S.C. § 2244(d)(1)",
        (
            "Deadline met. Record the trigger date in the petition."
            if deadline_ok
            else "Deadline passed. Plead actual innocence (McQuiggin v. Perkins, 569 U.S. 383 "
            "(2013)) or equitable tolling (Holland v. Florida). Attach the new evidence."
        ),
    )

    gate(
        "Procedural default",
        bool(claim_presented_state) or bool(cause_and_prejudice),
        "Coleman v. Thompson, 501 U.S. 722 (1991); Martinez v. Ryan, 566 U.S. 1 (2012)",
        "A claim not raised in state court is defaulted unless the petitioner shows cause and "
        "prejudice or a fundamental miscarriage of justice. Martinez can supply cause for "
        "ineffective assistance of trial counsel when state law requires that claim in a "
        "collateral proceeding.",
    )

    gate(
        "Second or successive",
        (not prior_petition) or bool(new_evidence) or bool(new_rule_retroactive),
        "28 U.S.C. § 2244(b)(2), (3)" if state else "28 U.S.C. § 2255(h)",
        (
            "First petition. No authorization needed."
            if not prior_petition
            else "A second petition needs authorization from the court of appeals. A panel must "
            "find a prima facie showing of a new retroactive rule of constitutional law, or new "
            "evidence that no reasonable factfinder would have found the petitioner guilty. "
            "Move in the circuit first, under § 2244(b)(3)."
        ),
    )

    gate(
        "Certificate of appealability",
        bool(district_court_denied),
        "28 U.S.C. § 2253(c)(2)",
        "No appeal runs until a COA issues. The request is a substantial showing of the denial of "
        "a constitutional right. Ask for the COA in the notice of appeal. Fed. R. App. P. 22(b).",
    )

    gate(
        "Standard of review",
        True,
        "28 U.S.C. § 2254(d)",
        "For a state judgment, relief needs the state court's decision to be contrary to, or an "
        "unreasonable application of, clearly established federal law, or based on an "
        "unreasonable determination of the facts.",
    )

    gate(
        "Evidentiary hearing",
        bool(new_evidence),
        "28 U.S.C. § 2254(e)(2); Shinn v. Ramirez, 596 U.S. 366 (2022)",
        "A hearing needs diligence in state court, or § 2254(e)(2)(B): a new retroactive rule "
        "plus clear and convincing evidence of actual innocence. Review is limited to the state "
        "record.",
    )

    next_step = next(
        (f"Fix {gate_['gate']} first. {gate_['action']}" for gate_ in gates if gate_["status"] == "FAIL"),
        "All gates pass on the facts you entered. Build the petition: caption, jurisdictional "
        "statement, procedural history, claims with record cites, and a prayer for relief.",
    )

    return {
        "success": True,
        "path": "28 U.S.C. § 2254" if state else "28 U.S.C. § 2255",
        "gates": gates,
        "claims_total": len(claims_list),
        "claims_unexhausted": unexhausted,
        "next_step": next_step,
        "disclaimer": DISCLAIMER,
    }


HABEAS_TOOLS = {
    "legal_deadline": legal_deadline,
    "appeal_deadline": appeal_deadline,
    "habeas_screen": habeas_screen,
}
