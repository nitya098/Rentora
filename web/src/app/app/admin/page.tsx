"use client";

import { AdminDashboard } from "@/components/admin/admin-dashboard";
import { Alert } from "@/components/ui/alert";
import { useAuth } from "@/lib/auth/auth-context";

export default function AdminPage() {
  const { user } = useAuth();
  // The API decides; this only avoids flashing an empty dashboard at non-administrators.
  if (!user?.admin) return <Alert tone="info" title="Nothing here">This page is for Rentora administrators.</Alert>;
  return <AdminDashboard />;
}
