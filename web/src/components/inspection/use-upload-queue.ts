"use client";

import { useEffect, useState } from "react";
import { useAuth } from "@/lib/auth/auth-context";
import type { Photo } from "@/lib/inspection/types";
import { uploadQueue, type QueuedUpload } from "@/lib/inspection/upload-queue";

const RETRY_EVERY_MS = 15_000;

/**
 * Connects the photo queue to the signed-in account and keeps it moving: on mount, when the device comes back
 * online, and every few seconds while photos are waiting. Returns this account's queued photos and whether the
 * browser thinks it's online.
 */
export function useUploadQueue(onUploaded: (itemId: string, photo: Photo) => void) {
  const { api, user } = useAuth();
  const [uploads, setUploads] = useState<QueuedUpload[]>([]);
  const [online, setOnline] = useState(() => (typeof navigator === "undefined" ? true : navigator.onLine));
  const owner = user?.id ?? null;

  useEffect(() => uploadQueue.subscribe(setUploads), []);

  useEffect(() => {
    if (!owner) return;
    return uploadQueue.attach(
      owner,
      (upload) => {
        const form = new FormData();
        form.append("file", upload.blob, upload.fileName);
        return api<Photo>(upload.path, { method: "POST", form });
      },
      (upload, photo) => onUploaded(upload.itemId, photo),
    );
    // onUploaded is a fresh closure each render; the queue only needs the latest owner and client.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [owner, api]);

  useEffect(() => {
    const up = () => {
      setOnline(true);
      void uploadQueue.kick();
    };
    const down = () => setOnline(false);
    window.addEventListener("online", up);
    window.addEventListener("offline", down);
    return () => {
      window.removeEventListener("online", up);
      window.removeEventListener("offline", down);
    };
  }, []);

  const mine = uploads.filter((u) => u.owner === owner);
  const waiting = mine.some((u) => u.state === "waiting");
  useEffect(() => {
    if (!waiting) return;
    const timer = window.setInterval(() => void uploadQueue.kick(), RETRY_EVERY_MS);
    return () => window.clearInterval(timer);
  }, [waiting]);

  return { uploads: mine, online, owner };
}
