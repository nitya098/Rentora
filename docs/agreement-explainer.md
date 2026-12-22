# Agreement explainer: how it works and how well

Rentora explains a tenancy's rental agreement in plain English. This page describes the pipeline, what is
checked, and how it scores on a labelled evaluation set. Design reasoning: [ADR 0012](adr/0012-agreement-explainer.md).

## Pipeline

1. **Text.** A PDF's text is extracted page by page with PDFBox. Scanned (image-only), password-protected, damaged,
   over-10 MB and over-60-page files are refused with a message suggesting pasting the text instead.
2. **Clauses.** The text is split at numbered clauses ("1.", "3.2", "Clause 4") and blank lines. Lines broken
   mid-word are rejoined. Each clause gets a citation number: `[C1]`, `[C2]`…
3. **Built-in reader** (always runs, no network). Pattern rules for Indian rental agreements read 12 terms
   (rent, deposit, maintenance, due day, start, duration, lock-in, notice, escalation, refund, utilities, late
   fees) and 8 kinds of watch-out. Amounts may be written as "Rs. 25,000/-", "₹1.5 lakh", "Rupees Fifteen
   Thousand Only" or "three months' rent", and dates as "1st February 2027", "01.03.2027" or "March 1, 2027". Each
   value cites the sentence it came from.
4. **AI reader** (only when configured). Before anything is sent, Aadhaar and PAN numbers, phone numbers and email
   addresses are replaced with `[ID NUMBER]`, `[PAN]`, `[PHONE]` and `[EMAIL]`. The model gets the numbered clauses
   and must reply with JSON in which every item cites clauses and quotes its evidence word for word. The prompt
   treats the agreement as untrusted data.
5. **Verification.** Every item is checked against the agreement:
   - the quote must appear (ignoring case, spacing and quote styles) in one of the cited clauses;
   - for numbers, the number must actually be stated in that clause (₹, days, months, %, dates, due day);
   - citations to clauses that don't exist are dropped;
   - anything resting on a clause that addresses AI tools (a prompt-injection attempt) is never treated as
     verified, and that clause is pointed out to the user.
6. **Merge.** For each term, a verified AI value wins; otherwise the built-in value is used. An unverified AI value
   is shown only when nothing else was found, labelled "couldn't be confirmed". If both readings are verified but
   disagree, the built-in value is shown and both clauses are named in a note.
7. **Comparison.** Rent, deposit, due day, start date, duration and notice are compared with what both parties
   confirmed in Rentora; differences are flagged at the top.
8. **Questions.** The four most relevant clauses are found with BM25 over word stems and rental-agreement synonyms
   ("advance" means deposit, "vacate" means leave). The model answers only from those clauses, with a verified
   quote. Without AI, the relevant clauses are shown.

If the AI provider fails, times out or replies with something unreadable, the user gets the built-in reading with
a note. Verification proves that the quoted words are in the agreement; it cannot prove that the model read them
correctly. That is why points stay linked to their clauses and the page says it isn't legal advice.

## Evaluation set

`api/src/test/resources/agreement-eval/` holds 18 hand-written agreements in common Indian styles (numbered and
paragraph styles; leave-and-licence, lease deed, company lease; amounts in figures, words and lakhs; deposits as
months of rent; agreements with personal details; one with a prompt-injection clause). Each is labelled with the
expected value of every term it states, a phrase from the clause a citation should point at, and the expected
watch-outs. Terms not listed are expected to be absent, so anything reported for them counts as invented.

- **Development set** (12 agreements): used while writing the built-in reader's rules.
- **Held-out set** (6 agreements): written after the rules were finished, to measure how they generalise.

Measures: term accuracy (right value), wrong values, missed terms, invented terms, citation accuracy (the
citation points at the right clause), verified rate, and watch-out precision and recall.

## Results

Built-in reader, measured by `RuleReaderEvalTest` on every build:

| Measure | Development (12) | Held-out (6) |
|---|---|---|
| Term accuracy | 100% (102/102) | 94.3% (50/53) |
| Wrong values | 0 | 0 |
| Invented terms | 0 | 0 |
| Citation accuracy | 100% | 100% |
| Verified against the text | 100% | 100% |
| Watch-out precision | 100% | 100% |
| Watch-out recall | 100% | 85.7% |

The first held-out run scored 92.5% (49/53). The only change since then was to the shared date parser
(day-month-year with hyphens, such as "1-Jan-2028"), found when the AI pipeline test failed to verify that
date. The remaining misses are honest gaps of a rule-based reader:

- notice written as "month's *prior* notice" or as a heading ("Notice Period: 3 months");
- a deposit refund described in the next sentence with "It will be returned…";
- a forfeit-if-you-leave-early clause that never uses the words "lock-in".

The build fails if the development scores drop or if the held-out set ever shows a wrong or invented value.

`AiPipelineTest` scripts the AI's replies. A model that answers perfectly scores 100% on both sets, which shows
that parsing, verification and merging lose nothing. A model that invents values, misquotes, cites the wrong
clause or follows the injected instruction gets none of it shown as verified.

### Scoring a real model

No live model has been scored yet: the build environment has no AI key or network access. To score one:

```bash
cd api
RENTORA_EVAL_AI_API_KEY=... RENTORA_EVAL_AI_MODEL=<model> mvn test -Dtest=LiveAiEvalTest
# optional: RENTORA_EVAL_AI_BASE_URL (defaults to Gemini's OpenAI-compatible endpoint), RENTORA_EVAL_AI_REASONING_EFFORT
```

This makes about 18 API calls and writes the merged AI-plus-built-in scores to `target/agreement-eval/ai-*.md`.
Record the results here with the model name and date.
