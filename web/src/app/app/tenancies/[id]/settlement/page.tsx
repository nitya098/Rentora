"use client";

import { SettlementView } from "@/components/settlement/settlement-view";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { PageSpinner } from "@/components/ui/spinner";
import type { Settlement } from "@/lib/settlement/types";
import { useApiResource } from "@/lib/use-api";

export default function SettlementPage() {
  const { tenancy, reload } = useTenancy();
  const { data, error, loading, setData } = useApiResource<Settlement>(`/api/v1/tenancies/${tenancy.id}/settlement`);
  if (loading && !data) return <PageSpinner label="Loading the deposit settlement" />;
  if (error || !data) return <Alert tone="danger" title="Couldn't load the deposit settlement">{error}</Alert>;
  return (
    <SettlementView
      tenancyId={tenancy.id}
      settlement={data}
      onChange={(next) => {
        setData(next);
        // Settling ends the tenancy: refresh the header's status badge.
        if (next.status === "SETTLED" && tenancy.status !== "ENDED") void reload();
      }}
    />
  );
}
