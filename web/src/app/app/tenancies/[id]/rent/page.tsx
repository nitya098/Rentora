"use client";

import { RentView } from "@/components/rent/rent-view";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { PageSpinner } from "@/components/ui/spinner";
import type { RentOverview } from "@/lib/rent/types";
import { useApiResource } from "@/lib/use-api";

export default function RentPage() {
  const { tenancy } = useTenancy();
  // Fetched each time the tab opens: charges that became due since are created on the way.
  const { data, error, loading, setData } = useApiResource<RentOverview>(`/api/v1/tenancies/${tenancy.id}/rent`);

  if (loading && !data) return <PageSpinner label="Loading rent" />;
  if (error || !data) return <Alert tone="danger" title="Couldn't load rent">{error}</Alert>;
  return <RentView tenancyId={tenancy.id} rent={data} setRent={setData} />;
}
