"use client";

import { useParams } from "next/navigation";
import { TicketView } from "@/components/repair/ticket-view";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { PageSpinner } from "@/components/ui/spinner";
import type { TicketDetail } from "@/lib/repair/types";
import { useApiResource } from "@/lib/use-api";

export default function TicketPage() {
  const { tenancy } = useTenancy();
  const { ticketId } = useParams<{ ticketId: string }>();
  const { data, error, loading, setData } = useApiResource<TicketDetail>(`/api/v1/tenancies/${tenancy.id}/repairs/${ticketId}`);
  if (loading && !data) return <PageSpinner label="Loading repair" />;
  if (error || !data) return <Alert tone="danger" title="Couldn't load this repair">{error}</Alert>;
  return <TicketView tenancyId={tenancy.id} ticket={data} onChange={setData} />;
}
