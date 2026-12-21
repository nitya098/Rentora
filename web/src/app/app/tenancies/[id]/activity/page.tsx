"use client";

import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { Card } from "@/components/ui/card";
import { PageSpinner } from "@/components/ui/spinner";
import { formatDateTime } from "@/lib/format";
import type { Activity } from "@/lib/tenancy/types";
import { useApiResource } from "@/lib/use-api";

/** The append-only audit trail: every change, who made it and when. Nobody can edit or delete entries. */
export default function ActivityPage() {
  const { tenancy } = useTenancy();
  // Fetched each time the tab opens, so it always shows the latest entries.
  const { data, error, loading } = useApiResource<Activity[]>(`/api/v1/tenancies/${tenancy.id}/activity`);

  if (loading && !data) return <PageSpinner label="Loading activity" />;
  if (error) return <Alert tone="danger">{error}</Alert>;

  return (
    <div className="max-w-3xl space-y-4">
      <div>
        <h2 className="text-2xl text-ink">Activity</h2>
        <p className="mt-1 text-ink-soft">A permanent record of every change. Entries can&apos;t be edited or deleted by anyone.</p>
      </div>
      <Card className="px-6 py-2">
        <ol className="relative">
          {data?.map((event, i) => (
            <li key={event.id} className="relative flex gap-4 py-4">
              <div className="relative flex w-3 shrink-0 justify-center">
                <span className="mt-1.5 size-2.5 rounded-full border-2 border-sage-500 bg-paper" />
                {i < data.length - 1 && <span className="absolute top-5 -bottom-4 w-px bg-line" aria-hidden="true" />}
              </div>
              <div className="min-w-0">
                <p className="text-ink">{event.summary}</p>
                <p className="mt-0.5 text-sm text-ink-faint">
                  <time dateTime={event.createdAt}>{formatDateTime(event.createdAt)}</time>
                </p>
              </div>
            </li>
          ))}
          {data?.length === 0 && <li className="py-6 text-ink-faint">Nothing yet.</li>}
        </ol>
      </Card>
    </div>
  );
}
