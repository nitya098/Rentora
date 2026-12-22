# 12. Agreement explainer: built-in reader first, AI verified against the text

Date: 2026-12-22

## Status

Accepted

## Context

Tenants and landlords sign 11-month agreements they rarely read closely. Those agreements decide the deposit
fights Rentora exists to prevent: lock-in penalties, painting deductions, non-refundable portions. An LLM can
explain them well, but it can also invent a clause, misread a number or follow instructions planted in the
document. People may act on what it says about money. The project also runs on free tiers, has no budget for a
paid model, and must work, and pass CI, with no API key at all.

## Decision

- **Two readers.** A deterministic built-in reader (pattern rules for Indian agreements) always runs and is the
  fallback. An AI reader is optional, behind a provider-neutral `ChatModel` interface.
- **Provider: OpenAI-compatible chat API, Gemini by default.** One small HTTP client covers Google Gemini (its
  OpenAI-compatible endpoint has a free tier), OpenAI, Groq and local Ollama. No SDK dependency. The model is
  configuration, not code, because model names change often. The feature is off by default.
- **Citations are required and checked.** The model must cite numbered clauses and quote its evidence. Code (not
  the model) checks that the quote and any number appear in the cited clause. Unconfirmed items are labelled, not
  hidden, and never replace a confirmed built-in value. Disagreeing confirmed readings are shown to the user.
- **Privacy.** Identity numbers and contact details are removed before sending. The UI names the provider before
  anything is sent. Questions are private to the asker. Nothing is sent when no provider is configured.
- **Prompt injection.** The prompt marks the agreement as data. Clauses that address AI tools are detected and
  nothing citing them counts as verified.
- **Evaluation in the repository.** A labelled set (development and held-out) is scored in CI for the built-in
  reader, with scripted-model tests for the AI path, and on demand against a live model.
- **Synchronous calls outside transactions.** An explanation takes seconds to a minute. It runs in the request
  (virtual threads) without holding a database transaction, and is checked against the current document before
  saving. Calls are rate-limited per tenancy (explanations) and per user (questions).
- **Each explanation is stored** with engine, model, prompt version, latency and token counts, so a re-run never
  silently changes what someone saw.

## Consequences

- Works fully offline, with the built-in reader's known gaps (see docs/agreement-explainer.md).
- Verification is strict on wording, so a model that paraphrases its quotes loses the "confirmed" label. This
  is deliberate.
- Free AI tiers have rate limits and may use data under their own terms. Operators must choose a provider
  knowingly; the deploy guide says so.
- Scanned agreements need pasting; OCR is out of scope.
- Synchronous requests depend on proxy timeouts (raised to 120 s in the Next.js proxy). A job queue would
  remove that dependency if explanations grow slower.
