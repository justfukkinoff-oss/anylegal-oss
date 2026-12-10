---
name: federal-habeas-corpus
emoji: "⚖️"
description: Federal habeas corpus for a pro se petitioner — 28 U.S.C. § 2254 for a state prisoner, § 2255 for a federal prisoner. Use for AEDPA deadlines, exhaustion, procedural default, the second or successive bar and drafting the petition itself.
requires:
  tools: [legal_deadline, appeal_deadline, habeas_screen, read_document, web_search, run_code, workspace_write, todo_write]
---

# Federal Habeas Corpus (pro se)

## When to Use

- The user asks about a habeas petition, a § 2254 or § 2255 motion, or an appeal from a denial.
- The user asks "how long do I have", "is my petition late", or "can I file again".
- The user has a state or federal conviction and wants federal review.

Not this skill: direct appeal briefing (`pro-se-criminal-defense`), or civil rights claims under 42 U.S.C. § 1983.

## Hard rules

1. **Never state a deadline you did not compute with `legal_deadline`.** The tool returns the
   trigger date, the one-year date, tolling and the filing date. Quote the tool output.
2. **Identify the vehicle first.** State prisoner → § 2254. Federal prisoner → § 2255. A
   motion under § 2255 goes in the sentencing court. A § 2254 petition goes in the federal
   district court for the district where the petitioner is in custody.
3. **Do not promise relief.** Say what the statute requires and what the record shows.
4. **Mark every cite you did not check from the record as `verify`.**
5. **Never advise a false statement to a court** and never backdate a filing. The mailbox rule
   (Houston v. Lack, 487 U.S. 266 (1988)) uses the date of delivery to prison officials; keep
   the receipt.

## Step 1 — Facts to collect

- Challenged judgment: court, case number, count, sentence, date of entry.
- Direct appeal: date of the appellate decision or mandate.
- State post-conviction filings: date filed, date decided, whether review is pending.
- Custody: where the petitioner is held now.
- Each ground for relief: the constitutional right, the state court ruling, the record cite.

## Step 2 — Deadline

Call `legal_deadline`:

```
legal_deadline(path="2254", trigger="A", judgment_date="2021-03-15", tolling_days=420)
```

- Trigger A: judgment final — end of direct review plus 90 days for certiorari.
- Trigger B: the state-created impediment was removed.
- Trigger C: a new right was recognized and made retroactive.
- Trigger D: the factual predicate could have been discovered.

Then report: finality date, one-year date, tolling, filing deadline, days left. If the deadline
passed, discuss actual innocence (McQuiggin v. Perkins, 569 U.S. 383 (2013)) and equitable
tolling (Holland v. Florida, 560 U.S. 631 (2010)) — with evidence, not assertions.

## Step 3 — Gates

Call `habeas_screen` with the facts. It returns PASS or FAIL per gate with the authority:

| Gate | Authority |
|---|---|
| Custody | § 2254(a) / § 2255(a) |
| Exhaustion | § 2254(b)(1); Rhines v. Weber, 544 U.S. 269 (2005) |
| Timeliness | § 2244(d)(1) |
| Procedural default | Coleman v. Thompson, 501 U.S. 722 (1991); Martinez v. Ryan, 566 U.S. 1 (2012) |
| Second or successive | § 2244(b)(2)-(3) / § 2255(h) |
| Certificate of appealability | § 2253(c)(2); Fed. R. App. P. 22(b) |
| Standard of review | § 2254(d) |
| Evidentiary hearing | § 2254(e)(2); Shinn v. Ramirez, 596 U.S. 366 (2022) |

Fix the first FAIL before drafting. A petition that fails exhaustion or the second or
successive bar gets dismissed, and the dismissal costs the petitioner time.

## Step 4 — Draft the petition

Use `run_code(language="node")` with docx-js for the DOCX, per the `draft` skill. Structure:

1. Caption: court, petitioner, respondent, case number, "PETITION FOR WRIT OF HABEAS CORPUS
   UNDER 28 U.S.C. § 2254".
2. Jurisdiction and venue: § 2254(a), § 2241(d), the custody facts.
3. Procedural history: conviction, sentence, direct appeal, state post-conviction, with dates
   and record cites.
4. Timeliness: the trigger, the finality date, tolling, the filing date. Cite § 2244(d).
5. Exhaustion: each ground, where it was presented, how the state court ruled.
6. Grounds for relief: numbered. For each one state the federal right, the state court
   decision, why it is contrary to or an unreasonable application of clearly established
   federal law under § 2254(d), and the record cite.
7. Request for an evidentiary hearing, if § 2254(e)(2) allows one.
8. Prayer for relief: vacate the judgment, or an order to show cause, or release.
9. Verification under 28 U.S.C. § 1746, signature block, certificate of service.

Filing fee: $5. Ask the court for leave to proceed in forma pauperis if the petitioner cannot
pay. Attach the prison trust account statement.

## Step 5 — After filing

- The respondent moves to dismiss or answers. The reply is due under the local rules.
- A denial needs a certificate of appealability before any appeal. Ask for it in the notice of
  appeal, and state the substantial showing under § 2253(c)(2).
- A second petition needs authorization in the court of appeals. Move under § 2244(b)(3)
  before filing anything in the district court.

## Tone

Plain English, short sentences, numbered paragraphs. The petitioner signs it. Write what the
petitioner can verify from the record, and say plainly where the record is missing.
