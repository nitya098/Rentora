"use client";

import { RepairList } from "@/components/repair/repair-list";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { PageSpinner } from "@/components/ui/spinner";
import type { TicketList } from "@/lib/repair/types";
import { useApiResource } from "@/lib/use-api";

export default function RepairsPage() {
  const { tenancy } = useTenancy();
  const { data, error, loading } = useApiResource<TicketList>(`/api/v1/tenancies/${tenancy.id}/repairs`);
  if (loading && !data) return <PageSpinner label="Loading repairs" />;
  if (error || !data) return <Alert tone="danger" title="Couldn't load repairs">{error}</Alert>;
  return <RepairList tenancyId={tenancy.id} list={data} />;
}
