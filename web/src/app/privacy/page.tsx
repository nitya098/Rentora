import type { Metadata } from "next";
import Link from "next/link";
import { LegalPage, Section } from "@/components/legal/legal-page";
import { PRIVACY_CONTACT } from "@/lib/legal";

export const metadata: Metadata = { title: "Privacy notice" };

const retention: [string, string][] = [
  ["Tenancy records: inspections, photos, payments, receipts, repairs, settlement", "Kept as the shared evidence they were made to be, also after an account is deleted. Deleting your account removes your name and email from them."],
  ["Login code requests (your email and IP address)", "1 day"],
  ["Sessions (device and IP address that signed in)", "30 days after the session expires"],
  ["Emails waiting to be sent, and sent emails", "30 days; login codes and invite links are erased as soon as they are sent"],
  ["In-app notifications", "1 year"],
  ["Your account (email, name, consent record)", "Until you delete it"],
  ["The demo: its fictional accounts and records, and the session's device and IP address", "Deleted with the demo, after 2 hours or when you end it"],
  ["The demo: your IP address, to limit how often one address can start it", "1 hour"],
];

export default function PrivacyPage() {
  return (
    <LegalPage
      eyebrow="Privacy notice"
      title="Your data in Rentora"
      intro={
        <p>
          Rentora keeps a shared record of a rental: the condition of the home, the rent paid and how the deposit was
          settled. This notice says what personal data that takes, why, who sees it, how long it is kept and what you
          can do about it. It is written to meet India&rsquo;s Digital Personal Data Protection Act, 2023.
        </p>
      }
    >
      <Section id="collect" title="What we collect">
        <ul className="list-disc space-y-2 pl-5">
          <li><strong className="text-ink">Account:</strong> your email address and the name you give.</li>
          <li><strong className="text-ink">Tenancies:</strong> the property address, rent, deposit, dates, and what you and the other party record: inspections, photos, payments, repairs, notices and the settlement.</li>
          <li><strong className="text-ink">Photos:</strong> the pictures you upload. We remove location, camera and other hidden information from them before they are stored.</li>
          <li><strong className="text-ink">Security:</strong> the IP address and browser used to sign in, so we can protect your account and stop abuse.</li>
          <li><strong className="text-ink">The demo:</strong> trying the demo creates fictional accounts, not one for you. We keep the IP address and browser of the demo session, and count demo starts per IP address for an hour, to stop abuse.</li>
          <li><strong className="text-ink">Agreements:</strong> if you upload a rental agreement, its text, and the questions you ask about it.</li>
        </ul>
        <p>We do not collect payment card or bank details: online payments are handled by the payment provider.</p>
      </Section>

      <Section id="why" title="Why, and on what basis">
        <p>
          We use your data only to run the service you signed up for: to keep the shared record, send the emails and
          notifications it needs (login codes, rent reminders, repair updates), produce reports and receipts that can be
          verified, and keep the service secure. You consent to this when you create an account. We do not sell your
          data, show advertising or use it to train AI models.
        </p>
        <p>
          If you ask a question about an agreement and the deployment uses an AI model, the agreement text and your
          question are sent to that model provider to produce the answer, and nothing else.
        </p>
      </Section>

      <Section id="who" title="Who sees it">
        <p>
          The other members of a tenancy see what is recorded in it, including your name and email. That is the point
          of a shared record. Anyone you give a report or receipt to can check it is genuine by its verification code;
          that check shows only the document&rsquo;s title, date and fingerprint. Rentora&rsquo;s operators can see
          account details to run and secure the service. Our hosting, email and payment providers process data for us
          under contract.
        </p>
      </Section>

      <Section id="retention" title="How long we keep it">
        <div className="overflow-x-auto rounded-xl border border-line">
          <table className="w-full text-left text-sm">
            <thead className="bg-parchment text-ink">
              <tr>
                <th scope="col" className="px-4 py-3 font-medium">Data</th>
                <th scope="col" className="px-4 py-3 font-medium">Kept for</th>
              </tr>
            </thead>
            <tbody>
              {retention.map(([what, how]) => (
                <tr key={what} className="border-t border-line align-top">
                  <td className="px-4 py-3">{what}</td>
                  <td className="px-4 py-3">{how}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Section>

      <Section id="rights" title="Your rights">
        <ul className="list-disc space-y-2 pl-5">
          <li><strong className="text-ink">See and download your data:</strong> on <Link className="text-sage-700 underline underline-offset-2" href="/app/profile">your profile</Link>, &ldquo;Download my data&rdquo; gives you everything Rentora holds about you, with your photos.</li>
          <li><strong className="text-ink">Correct it:</strong> change your name on your profile. Records in a tenancy are corrected the way they were made, with the other party.</li>
          <li><strong className="text-ink">Delete your account:</strong> on your profile, once you are not in an active tenancy. Your email and name are erased; shared tenancy records stay for the other party, shown as &ldquo;Deleted user&rdquo;.</li>
          <li><strong className="text-ink">Withdraw consent:</strong> deleting your account withdraws it. You can also turn off optional emails on your profile.</li>
          <li><strong className="text-ink">Complain:</strong> write to <a className="text-sage-700 underline underline-offset-2" href={`mailto:${PRIVACY_CONTACT}`}>{PRIVACY_CONTACT}</a>. We reply within 30 days. If you are not satisfied, you can complain to the Data Protection Board of India.</li>
        </ul>
      </Section>

      <Section id="security" title="How we protect it">
        <p>
          Sign-in uses one-time codes, so there is no password to steal. Connections are encrypted, sessions expire and
          can be revoked, photos are served only through short-lived signed links, and every access is checked against
          tenancy membership. If a breach affects your data, we will tell you and the Data Protection Board as the law
          requires.
        </p>
      </Section>

      <Section id="changes" title="Changes">
        <p>
          If this notice changes, the version above changes and you are asked to read and accept it the next time you
          open Rentora.
        </p>
      </Section>
    </LegalPage>
  );
}
