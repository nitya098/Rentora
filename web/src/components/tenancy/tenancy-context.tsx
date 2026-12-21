"use client";

import { createContext, useContext, type ReactNode } from "react";
import type { TenancyDetail } from "@/lib/tenancy/types";

type TenancyContextValue = {
  tenancy: TenancyDetail;
  /** Replace the cached tenancy with a fresh copy returned by a mutation. */
  setTenancy: (t: TenancyDetail) => void;
  reload: () => Promise<void>;
};

const TenancyContext = createContext<TenancyContextValue | null>(null);

export function TenancyProvider({ value, children }: { value: TenancyContextValue; children: ReactNode }) {
  return <TenancyContext.Provider value={value}>{children}</TenancyContext.Provider>;
}

export function useTenancy(): TenancyContextValue {
  const context = useContext(TenancyContext);
  if (!context) throw new Error("useTenancy must be used inside a tenancy page");
  return context;
}
