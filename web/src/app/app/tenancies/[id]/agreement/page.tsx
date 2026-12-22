"use client";

import { AgreementView } from "@/components/agreement/agreement-view";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { PageSpinner } from "@/components/ui/spinner";
import type { Agreement } from "@/lib/agreement/types";
import { useApiResource } from "@/lib/use-api";

export default function AgreementPage() {
  const { tenancy } = useTenancy();
  const { data, error, loading, setData } = useApiResource<Agreement>(`/api/v1/tenancies/${tenancy.id}/agreement`);
  if (loading && !data) return <PageSpinner label="Loading the agreement" />;
  if (error || !data) return <Alert tone="danger" title="Couldn't load the agreement">{error}</Alert>;
  return <AgreementView tenancyId={tenancy.id} agreement={data} onChange={setData} />;
}
