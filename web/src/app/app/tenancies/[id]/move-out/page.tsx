"use client";

import { useCallback, useEffect, useState } from "react";
import { InspectionWorkspace } from "@/components/inspection/inspection-workspace";
import { NoticeCard } from "@/components/moveout/notice-card";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { PageSpinner } from "@/components/ui/spinner";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate } from "@/lib/format";
import type { InspectionDetail } from "@/lib/inspection/types";
import type { MoveOutOverview } from "@/lib/moveout/types";

export default function MoveOutPage() {
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const [overview, setOverview] = useState<MoveOutOverview | null>(null);
  const [detail, setDetail] = useState<InspectionDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);
  const base = `/api/v1/tenancies/${tenancy.id}`;

  const load = useCallback(async () => {
    try {
      const next = await api<MoveOutOverview>(`${base}/move-out`);
      setOverview(next);
      if (next.moveOut) setDetail(await api<InspectionDetail>(`${base}/inspections/${next.moveOut.id}`));
    } catch (e) {
      setError(errorMessage(e));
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
      setDetail(await api<InspectionDetail>(`${base}/inspections`, { method: "POST", json: { type: "MOVE_OUT" } }));
      setOverview(await api<MoveOutOverview>(`${base}/move-out`));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setStarting(false);
    }
  }

  if (!overview) {
    return error ? <Alert tone="danger" title="Couldn't load move-out">{error}</Alert> : <PageSpinner label="Loading move-out" />;
  }

  return (
    <div className="space-y-8">
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)]">
        <NoticeCard tenancyId={tenancy.id} overview={overview} onChange={setOverview} />
        {!detail && (
          <Card className="p-6">
            <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Move-out inspection</p>
            <h2 className="mt-2 text-2xl text-ink">Check every item against move-in</h2>
            <p className="mt-2 text-sm text-ink-soft">
              The same rooms and items as the signed move-in record, side by side with what was recorded then. Anything
              worse is flagged automatically, and the report shows before and after photos.
            </p>
            <div className="mt-5">
              {overview.canStartInspection ? (
                <Button size="lg" loading={starting} onClick={() => void start()}>
                  Start move-out inspection
                </Button>
              ) : (
                <Alert tone="info">
                  {overview.inspectionBlockedReason}
                  {overview.inspectionOpensOn && !overview.inspectionBlockedReason?.includes("opens") && (
                    <> It opens on {formatDate(overview.inspectionOpensOn)}.</>
                  )}
                </Alert>
              )}
            </div>
            {error && <Alert tone="danger" className="mt-4">{error}</Alert>}
          </Card>
        )}
      </div>
      {detail && (
        <section aria-label="Move-out inspection">
          <InspectionWorkspace detail={detail} update={(fn) => setDetail((d) => (d ? fn(d) : d))} />
        </section>
      )}
    </div>
  );
}
