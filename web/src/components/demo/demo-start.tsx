"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody } from "@/components/ui/card";
import { Spinner } from "@/components/ui/spinner";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { demoInfo, startDemo, type DemoInfo, type DemoRole } from "@/lib/demo/demo";

const SIDES: { role: DemoRole; name: string; title: string; points: string[] }[] = [
  {
    role: "TENANT",
    name: "Asha",
    title: "Explore as Asha, the tenant",
    points: [
      "See the move-in record both of you signed, photo by photo",
      "Report a repair, pay rent and download receipts",
      "Read what the rental agreement really says",
    ],
  },
  {
    role: "LANDLORD",
    name: "Ravi",
    title: "Explore as Ravi, the landlord",
    points: [
      "Confirm the rent payment Asha just reported",
      "Reply to the open repair and keep the books balanced",
      "Check a receipt or report is genuine with its code",
    ],
  },
];

/** The demo's front door: pick a side, get a seeded sandbox, land in the tenancy. */
export function DemoStart() {
  return (
    <Suspense fallback={<Spinner />}>
      <DemoStartInner />
    </Suspense>
  );
}

function DemoStartInner() {
  const { user, signIn, signOut, api } = useAuth();
  const router = useRouter();
  const params = useSearchParams();
  const [info, setInfo] = useState<DemoInfo | null>(null);
  const [unavailable, setUnavailable] = useState(false);
  const [pending, setPending] = useState<DemoRole | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    demoInfo().then(setInfo).catch(() => setUnavailable(true));
  }, []);

  async function start(role: DemoRole) {
    setPending(role);
    setError(null);
    try {
      if (user && !user.demo) await signOut().catch(() => undefined);
      signIn(await startDemo(role));
      const tenancies = await api<{ id: string }[]>("/api/v1/tenancies");
      router.replace(tenancies[0] ? `/app/tenancies/${tenancies[0].id}` : "/app");
    } catch (e) {
      setError(errorMessage(e));
      setPending(null);
    }
  }

  const hours = info ? Math.round(info.lifetimeMinutes / 6) / 10 : 2;
  const ended = params.get("ended");
  const realAccount = user && !user.demo;

  return (
    <div className="space-y-10">
      <div className="max-w-2xl">
        <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">Try Rentora</p>
        <h1 className="mt-2 text-[38px] leading-tight text-ink sm:text-5xl">A sample tenancy, ready to explore</h1>
        <p className="mt-4 text-lg leading-relaxed text-ink-soft">
          Asha rents a 2BHK in Indiranagar from Ravi. Four months in, they have a signed move-in record, rent paid
          with receipts, a repair in progress and their agreement explained. Step into either side, then switch.
        </p>
      </div>

      {ended === "expired" && <Alert tone="info">Your demo ended and everything in it was deleted. Start a new one any time.</Alert>}
      {ended === "1" && <Alert tone="success">Your demo was deleted. Thanks for trying Rentora.</Alert>}
      {error && <Alert tone="danger">{error}</Alert>}
      {realAccount && (
        <Alert tone="warning">
          You&apos;re signed in as {user.displayName || user.email}. Starting the demo signs you out of that account first.
        </Alert>
      )}

      {unavailable || (info && !info.enabled) ? (
        <Alert tone="info">
          The demo isn&apos;t switched on for this server. <Link href="/login" className="underline underline-offset-2">Sign up</Link>{" "}
          instead: it&apos;s free.
        </Alert>
      ) : (
        <div className="grid gap-5 md:grid-cols-2">
          {SIDES.map((side) => (
            <Card key={side.role}>
              <CardBody className="flex h-full flex-col gap-5">
                <h2 className="text-2xl text-ink">{side.title}</h2>
                <ul className="flex-1 space-y-2 text-ink-soft">
                  {side.points.map((p) => (
                    <li key={p} className="flex gap-2.5">
                      <span aria-hidden="true" className="mt-2.5 size-1.5 shrink-0 rounded-full bg-sage-600" />
                      {p}
                    </li>
                  ))}
                </ul>
                <Button
                  size="lg"
                  onClick={() => void start(side.role)}
                  loading={pending === side.role}
                  disabled={pending !== null || !info}
                  variant={side.role === "TENANT" ? "primary" : "secondary"}
                >
                  Start as {side.name}
                </Button>
              </CardBody>
            </Card>
          ))}
        </div>
      )}

      <div className="max-w-2xl space-y-2 text-sm leading-relaxed text-ink-faint">
        <p>
          Everything in the demo is fictional and private to you. It is deleted after {hours} hours, or when you end it.
          No emails are sent, and nothing reaches payment providers or AI services. Please don&apos;t enter real personal
          information.
        </p>
        <p>
          The rent history goes back four months, but Rentora stamps every record with the moment it was really made, so
          inspections, photos and repairs show today&apos;s date.
        </p>
        <p>
          By starting the demo you agree to the <Link href="/terms" className="underline underline-offset-2">terms</Link> and{" "}
          <Link href="/privacy" className="underline underline-offset-2">privacy notice</Link>.
        </p>
      </div>
    </div>
  );
}
