"use client";

import { useEffect } from "react";
import { Button } from "@/components/ui/button";

export function OfflineNotice() {
  // Come back by themselves as soon as the connection does.
  useEffect(() => {
    const back = () => window.location.reload();
    window.addEventListener("online", back);
    return () => window.removeEventListener("online", back);
  }, []);

  return (
    <div>
      <h1 className="font-display text-3xl tracking-tight text-ink">You&apos;re offline</h1>
      <p className="mt-3 text-ink-soft">
        Rentora needs a connection to show your tenancies: your records are kept on the server, not on this device.
        This page reloads by itself when you&apos;re back online.
      </p>
      <p className="mt-3 text-sm text-ink-soft">
        In the middle of an inspection? If it was already open, keep going there: photos you take are saved on this
        device and upload when you&apos;re back online.
      </p>
      <Button className="mt-6" onClick={() => window.location.reload()}>
        Try again
      </Button>
    </div>
  );
}
