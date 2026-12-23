import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { readerLabel, type Agreement, type Question } from "@/lib/agreement/types";
import { AgreementView } from "./agreement-view";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api, download: vi.fn() }) }));

const empty = (overrides: Partial<Agreement> = {}): Agreement => ({
  document: null, clauses: [], analysis: null, comparison: [], questions: [],
  ai: { enabled: false, providerName: null }, actions: { upload: true, delete: false, analyze: false, ask: false }, ...overrides,
});

const explained = (overrides: Partial<Agreement> = {}): Agreement => ({
  ...empty(),
  document: { id: "d1", source: "PDF", fileName: "Signed agreement.pdf", pageCount: 2, uploadedBy: "Asha Rao", uploadedByMe: true,
    uploadedAt: "2027-01-20T06:30:00Z", hasFile: true },
  clauses: [
    { number: 1, label: "Paragraph 1", page: 1, text: "RENTAL AGREEMENT between the Owner and the Tenant." },
    { number: 2, label: "Clause 1", page: 1, text: "1. Monthly rent of Rs. 18,000/- on or before the 1st of every month." },
    { number: 3, label: "Clause 2", page: 1, text: "2. Security deposit of Rs. 72,000/-." },
  ],
  analysis: {
    id: "a1", engine: "ai", model: "gemini-test", createdAt: "2027-01-20T07:00:00Z", requestedBy: "Asha Rao",
    summary: [{ text: "You pay ₹18,000 a month.", evidence: "Monthly rent of Rs. 18,000/-", citations: [2], verified: true }],
    terms: [
      { key: "MONTHLY_RENT", label: "Monthly rent", unit: "PAISE", amount: 1_800_000, date: null, value: "₹18,000", summary: "Rent is ₹18,000 a month.",
        evidence: "Monthly rent of Rs. 18,000/-", citations: [2], verified: true },
      { key: "LOCK_IN", label: "Lock-in period", unit: "MONTHS", amount: 6, date: null, value: "6 months", summary: "Six month lock-in.",
        evidence: "lock-in of six months", citations: [3], verified: false },
    ],
    watchOuts: [{ code: "HIGH_DEPOSIT", title: "Deposit is many months of rent", explanation: "About 4 months' rent.", severity: "INFO",
      evidence: "Security deposit of Rs. 72,000/-", citations: [3], verified: true }],
    notes: ["The agreement doesn't say how much notice either side must give to end it."],
    verifiedCount: 3, itemCount: 4,
  },
  comparison: [
    { key: "MONTHLY_RENT", label: "Monthly rent", agreement: "₹18,000", rentora: "₹18,000", status: "MATCH", citations: [2], verified: true },
    { key: "SECURITY_DEPOSIT", label: "Security deposit", agreement: "₹72,000", rentora: "₹54,000", status: "DIFFERS", citations: [3], verified: true },
  ],
  ai: { enabled: true, providerName: "Google Gemini" },
  actions: { upload: true, delete: true, analyze: true, ask: true },
  ...overrides,
});

describe("AgreementView", () => {
  beforeEach(() => {
    api.mockReset();
  });

  it("says where the text goes before anything is uploaded", async () => {
    const { rerender } = render(<AgreementView tenancyId="t1" agreement={empty()} onChange={vi.fn()} />);
    expect(screen.getByText(/nothing is sent to an AI service/)).toBeInTheDocument();
    rerender(<AgreementView tenancyId="t1" agreement={empty({ ai: { enabled: true, providerName: "Google Gemini" } })} onChange={vi.fn()} />);
    expect(screen.getByText(/sent to Google Gemini with ID numbers, phone numbers and email addresses removed/)).toBeInTheDocument();
  });

  it("pastes text, refusing a fragment", async () => {
    const onChange = vi.fn();
    api.mockResolvedValue(explained());
    render(<AgreementView tenancyId="t1" agreement={empty()} onChange={onChange} />);
    await userEvent.click(screen.getByRole("tab", { name: "Paste the text" }));
    await userEvent.type(screen.getByLabelText(/Agreement text/), "Rent is Rs. 5,000.");
    await userEvent.click(screen.getByRole("button", { name: "Add the agreement" }));
    expect(screen.getByText(/at least 200 characters/)).toBeInTheDocument();
    expect(api).not.toHaveBeenCalled();
    // Pasted, as people do with an agreement: typing 300 characters key by key took seconds under parallel test
    // load, timed out, and the abandoned keystrokes then landed in the next test's input.
    await userEvent.click(screen.getByLabelText(/Agreement text/));
    await userEvent.paste(" The tenancy runs for eleven months.".repeat(8));
    await userEvent.click(screen.getByRole("button", { name: "Add the agreement" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/agreement/text", expect.objectContaining({ method: "POST" }));
    expect(onChange).toHaveBeenCalled();
  });

  it("shows terms with their clauses, flags differences and unconfirmed points", async () => {
    render(<AgreementView tenancyId="t1" agreement={explained()} onChange={vi.fn()} />);
    expect(screen.getByText("One term differs from Rentora")).toBeInTheDocument();
    const table = screen.getByRole("table", { name: "The agreement compared with Rentora" });
    const deposit = within(table).getByRole("row", { name: /Security deposit/ });
    expect(within(deposit).getByText("Differs")).toBeInTheDocument();
    expect(within(deposit).getByText("₹54,000")).toBeInTheDocument();
    expect(screen.getAllByText(readerLabel({ engine: "ai", model: "gemini-test" }), { exact: false }).length).toBeGreaterThan(0);
    // The invented lock-in is shown with a warning, not as fact.
    const lockIn = screen.getByText("Lock-in period").closest("div")!;
    expect(within(lockIn).getByText(/Couldn't be confirmed/)).toBeInTheDocument();

    await userEvent.click(screen.getAllByRole("button", { name: "Show clause C3" })[0]);
    expect(document.getElementById("clause-3")).toHaveAttribute("aria-current", "true");
    expect(screen.getByRole("button", { name: "Hide clauses" })).toHaveAttribute("aria-expanded", "true");
  });

  it("asks a question and shows the cited answer first", async () => {
    const answer: Question = { id: "q1", question: "When is rent due?", askedAt: "2027-01-20T07:05:00Z", answered: true,
      answer: "By the 1st of every month.", evidence: "on or before the 1st of every month", citations: [2], verified: true,
      relevant: [2], engine: "ai" };
    api.mockResolvedValue(answer);
    const onChange = vi.fn();
    render(<AgreementView tenancyId="t1" agreement={explained()} onChange={onChange} />);
    await userEvent.type(screen.getByLabelText("Your question"), "When is rent due?");
    await userEvent.click(screen.getByRole("button", { name: "Ask" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/agreement/questions", { method: "POST", json: { question: "When is rent due?" } });
    expect(onChange.mock.calls[0][0].questions[0]).toEqual(answer);
  });

  it("confirms before removing", async () => {
    api.mockResolvedValue(empty());
    render(<AgreementView tenancyId="t1" agreement={explained()} onChange={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Remove" }));
    expect(api).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole("button", { name: "Remove the agreement" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/agreement", { method: "DELETE" });
  });
});
