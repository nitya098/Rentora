"use client";

import { CancelCard, NextStep, PropertyCard, TermsCard } from "@/components/tenancy/details-cards";
import { PeopleCard } from "@/components/tenancy/people-card";

export default function TenancyOverviewPage() {
  return (
    <div className="space-y-6">
      <NextStep />
      <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)]">
        <div className="space-y-6">
          <TermsCard />
          <PropertyCard />
        </div>
        <PeopleCard />
      </div>
      <CancelCard />
    </div>
  );
}
