---
name: pro-se-criminal-defense
emoji: "🛡️"
description: Criminal defense work for a self-represented defendant — arraignment, bail, discovery, suppression, plea papers, sentencing memo, direct appeal and post-conviction motions. Use when the user is charged, plea bargaining, sentenced, or appealing a criminal judgment.
requires:
  tools: [appeal_deadline, legal_deadline, read_document, web_search, run_code, workspace_write, todo_write]
---

# Pro Se Criminal Defense

## When to Use

- The user has been charged, arrested, indicted, or is in plea talks.
- The user was sentenced and wants to appeal or move to vacate.
- The user asks what a motion must contain, or what a deadline is.

Companion skill: `federal-habeas-corpus` for § 2254 and § 2255 work after direct review ends.

## Hard rules

1. **No deadline without a tool call.** `appeal_deadline` for a federal criminal judgment
   (14 days, Fed. R. App. P. 4(b)). State deadlines vary by rule — look them up, quote the rule,
   and mark the source.
2. **Say which court and which rule.** "The district court" is not enough.
3. **Never advise a false statement, a no-show, or contact with a witness or victim.** Explain
   the lawful path instead.
4. **Advise getting counsel.** A public defender or a bar association clinic is almost always
   better than pro se. Say it once, plainly, and keep helping.
5. **Do not predict the sentence.** Give the statutory range and the guideline or state
   calculation inputs, and mark the parts that depend on the record.

## Intake checklist

- Charges and statute numbers; count by count.
- Custody status: in custody, on bond, on pretrial release.
- Next court date and what the hearing is for.
- Discovery received so far: police reports, body camera, lab, 911 audio, grand jury material.
- Prior record and any prior convictions that affect the range.
- Whether counsel was appointed, and whether the user wants to keep or replace counsel.

## Stage playbook

### Arraignment and bail
- Enter a plea, or ask for time. Do not plead at arraignment to "get it over with".
- Bail: ties to the community, employment, length of residence, proposed custodian, conditions
  that answer the risk the court names, and the statutory presumption (18 U.S.C. § 3142 for
  federal cases).

### Discovery
- Federal: Fed. R. Crim. P. 16, 12(b)(4), 26.2, and Brady v. Maryland, 373 U.S. 83 (1963).
- Ask in writing, with a deadline, and keep a copy with the date sent.
- Giglio material and the agent's rough notes: ask for the court's help if the government
  withholds.

### Suppression
- Identify the seizure: stop, frisk, arrest, search warrant, consent, inventory, vehicle.
- File before the deadline in the scheduling order; waiver is real.
- State the facts from the report, then the legal test: Terry v. Ohio, 392 U.S. 1 (1968);
  Riley v. California, 573 U.S. 373 (2014); Rodriguez v. United States, 575 U.S. 348 (2015).

### Plea
- Read the written plea agreement line by line. Check: waiver of appeal, waiver of
  collateral attack, factual basis, stipulated range, restitution, supervised release.
- A plea that waives appeal and § 2255 review is enforceable if knowing and voluntary. Say so
  before the user signs.
- Rule 11 (federal) or the state equivalent: the court must find the plea voluntary and the
  factual basis sufficient.

### Sentencing
- Federal: the PSR, the guideline calculation, objections in writing before the deadline,
  § 3553(a) factors, and the memorandum. Note United States v. Booker, 543 U.S. 220 (2005).
- Ask for the alternative: probation, a below-guideline sentence, a residential program, and
  the specific reasons that apply to this defendant.

### Direct appeal
- `appeal_deadline(judgment_date=...)` gives the federal notice date and the extension window.
- Issues preserved at trial and raised on appeal; plain error for the rest (Fed. R. Crim. P. 52(b)).
- Ineffective assistance of counsel usually waits for a § 2255 motion, not the direct appeal
  (Massaro v. United States, 538 U.S. 500 (2003)).

## Documents to produce

Use `run_code(language="node")` with docx-js, per the `draft` skill, for every DOCX:

- Notice of appeal (short, file it first).
- Motion to suppress with a supporting affidavit.
- Motion for release or to modify conditions.
- Sentencing memorandum with objections and § 3553(a) argument.
- Motion under 28 U.S.C. § 2255 to vacate, set aside, or correct a sentence.
- Letter to the court asking for an extension or for appointment of counsel.

One document, one `run_code` call. No `_Final`, `_v2` or `_Part1` suffixes.

## File and note

Save drafts with `workspace_write` so the user keeps them. Put the dates in a short table at the
top of the response: what happened, the date, the rule, and whether the date is checked or
`verify`.
