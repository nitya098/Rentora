import type { Metadata } from "next";
import Link from "next/link";
import { LegalPage, Section } from "@/components/legal/legal-page";
import { PRIVACY_CONTACT } from "@/lib/legal";

export const metadata: Metadata = { title: "Terms of use" };

export default function TermsPage() {
  return (
    <LegalPage
      eyebrow="Terms of use"
      title="Using Rentora"
      intro={
        <p>
          These terms apply when you use Rentora. They are short on purpose. Please read them with the{" "}
          <Link href="/privacy" className="text-sage-700 underline underline-offset-2">privacy notice</Link>.
        </p>
      }
    >
      <Section id="what" title="What Rentora is">
        <p>
          Rentora is a record-keeping tool for landlords and tenants. It keeps a shared, tamper-evident record of a
          rental and helps both sides agree on the deposit. It is not a party to your rental agreement, not a legal or
          financial advisor, and it never holds your money. Explanations of agreements, including any produced by AI,
          are information, not legal advice.
        </p>
      </Section>
      <Section id="account" title="Your account">
        <p>
          You need an email address you control: sign-in codes are sent to it. Keep it secure, and use your real name,
          because the other party relies on it. You must be 18 or older.
        </p>
      </Section>
      <Section id="records" title="What you record">
        <p>
          You are responsible for what you record: it should be true, and photos should be of the rented home. Once
          both parties lock an inspection or confirm a record, it can&rsquo;t be changed, only added to. Do not upload
          anything unlawful or anyone else&rsquo;s private information beyond what the record needs.
        </p>
      </Section>
      <Section id="payments" title="Payments">
        <p>
          Online rent payments are processed by a licensed payment provider under its own terms. Rentora records the
          payment and issues a receipt. Disputes about money owed are between landlord and tenant.
        </p>
      </Section>
      <Section id="service" title="The service">
        <p>
          We work to keep Rentora available and your records safe, but we can&rsquo;t promise it will never be
          interrupted. Keep copies of the reports and receipts that matter to you; you can download them, and all of
          your data, at any time. We may suspend accounts that misuse the service.
        </p>
      </Section>
      <Section id="ending" title="Ending">
        <p>
          You can delete your account at any time when you are not in an active tenancy. Shared tenancy records stay
          for the other party, as the privacy notice explains.
        </p>
      </Section>
      <Section id="contact" title="Contact and law">
        <p>
          Questions: <a className="text-sage-700 underline underline-offset-2" href={`mailto:${PRIVACY_CONTACT}`}>{PRIVACY_CONTACT}</a>.
          These terms are governed by the laws of India.
        </p>
        <p className="text-sm text-ink-faint">
          This is template wording for a portfolio project. Have it reviewed by a lawyer before a real launch.
        </p>
      </Section>
    </LegalPage>
  );
}
