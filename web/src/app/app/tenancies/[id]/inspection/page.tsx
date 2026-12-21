"use client";

import { useCallback, useEffect, useState } from "react";
import { InspectionWorkspace } from "@/components/inspection/inspection-workspace";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { Button, ButtonLink } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { PageSpinner } from "@/components/ui/spinner";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { InspectionDetail, InspectionSummary } from "@/lib/inspection/types";

export default function InspectionPage() {
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const [detail, setDetail] = useState<InspectionDetail | null>(null);
  const [state, setState] = useState<"loading" | "none" | "ready" | "error">("loading");
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);
  const base = `/api/v1/tenancies/${tenancy.id}/inspections`;

  const load = useCallback(async () => {
    try {
      const list = await api<InspectionSummary[]>(base);
      const moveIn = list.find((i) => i.type === "MOVE_IN");
      if (!moveIn) {
        setState("none");
        return;
      }
      setDetail(await api<InspectionDetail>(`${base}/${moveIn.id}`));
      setState("ready");
    } catch (e) {
      setError(errorMessage(e));
      setState("error");
    }
  }, [api, base]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- initial fetch
    void load();
  }, [load]);

  async function start() {
    setStarting(true);
    setError(null);
    try {
      setDetail(await api<InspectionDetail>(base, { method: "POST", json: { type: "MOVE_IN" } }));
      setState("ready");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setStarting(false);
    }
  }

  if (state === "loading") return <PageSpinner label="Loading inspection" />;
  if (state === "error") return <Alert tone="danger" title="Couldn't load the inspection">{error}</Alert>;

  if (state === "none" || !detail) {
    const itemCount = tenancy.rooms.reduce((n, r) => n + r.items.length, 0);
    return (
      <Card className="max-w-3xl p-6 sm:p-8">
        <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">Move-in inspection</p>
        <h2 className="mt-2 text-3xl text-ink">Record the flat as it is today</h2>
        <p className="mt-3 text-ink-soft">
          Walk through each room, ideally together, and record the condition of every item with photos. Rentora
          fingerprints each photo and stamps the time it arrived, so neither side can swap it later.
        </p>
        <ul className="mt-5 space-y-2 text-sm text-ink-soft">
          <li>• {tenancy.rooms.length} rooms and {itemCount} items from your checklist will be copied in.</li>
          <li>• Both of you can record items and add photos from your phones at the same time.</li>
          <li>• Photo tips: daylight, one wide shot per wall, then close-ups of any marks.</li>
        </ul>
        {tenancy.status === "CANCELLED" ? (
          <Alert tone="info" className="mt-6">This tenancy was cancelled.</Alert>
        ) : itemCount === 0 ? (
          <div className="mt-6 flex flex-wrap items-center gap-3">
            <Alert tone="warning">Add rooms and items to the checklist first.</Alert>
            <ButtonLink href={`/app/tenancies/${tenancy.id}/rooms`} variant="secondary">
              Edit rooms
            </ButtonLink>
          </div>
        ) : (
          <div className="mt-6 flex flex-wrap items-center gap-3">
            <Button size="lg" loading={starting} onClick={() => void start()}>
              Start move-in inspection
            </Button>
            <ButtonLink href={`/app/tenancies/${tenancy.id}/rooms`} variant="ghost">
              Review the checklist first
            </ButtonLink>
          </div>
        )}
        {error && <Alert tone="danger" className="mt-4">{error}</Alert>}
      </Card>
    );
  }

  return <InspectionWorkspace detail={detail} update={(fn) => setDetail((d) => (d ? fn(d) : d))} />;
}
