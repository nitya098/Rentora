"use client";

import { useEffect, useRef, useState } from "react";
import { Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/field";
import { Spinner } from "@/components/ui/spinner";
import { apiUrl, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime } from "@/lib/format";
import { compressPhoto } from "@/lib/inspection/compress";
import { CONDITIONS, CONDITION_LABEL, needsNote, type InspectionItem, type ItemCondition, type Photo } from "@/lib/inspection/types";
import { uploadQueue, type QueuedUpload } from "@/lib/inspection/upload-queue";
import { ITEM_CATEGORY_LABEL } from "@/lib/tenancy/labels";
import { BaselineStrip } from "./baseline";


const toneClasses = {
  good: "data-[on=true]:border-sage-600 data-[on=true]:bg-sage-600 data-[on=true]:text-white",
  warn: "data-[on=true]:border-warning data-[on=true]:bg-warning data-[on=true]:text-white",
  bad: "data-[on=true]:border-danger data-[on=true]:bg-danger data-[on=true]:text-white",
  muted: "data-[on=true]:border-ink-soft data-[on=true]:bg-ink-soft data-[on=true]:text-white",
};

/**
 * One checklist item: tap a condition, optionally write a note, and add photos from the camera.
 * Conditions save immediately; notes save when the field loses focus.
 */
export function ItemCard({
  item,
  base,
  editable,
  onItem,
  queued = [],
  owner,
  online = true,
  onPhotoRemoved,
  onOpenPhoto,
}: {
  item: InspectionItem;
  base: string;
  editable: boolean;
  onItem: (item: InspectionItem) => void;
  /** This item's photos still on the device (see upload-queue.ts). */
  queued?: QueuedUpload[];
  /** The signed-in user's ID; photos are queued under it. */
  owner?: string | null;
  online?: boolean;
  onPhotoRemoved: (photoId: string) => void;
  onOpenPhoto: (photo: Photo, item: InspectionItem) => void;
}) {
  const { api } = useAuth();
  const [note, setNote] = useState(item.note ?? "");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [preparing, setPreparing] = useState(0);
  const [noteOpen, setNoteOpen] = useState(false);
  const fileInput = useRef<HTMLInputElement>(null);
  const noteRequired = needsNote(item.condition) && !note.trim();

  async function save(condition: ItemCondition, nextNote: string) {
    setSaving(true);
    setError(null);
    try {
      onItem(
        await api<InspectionItem>(`${base}/items/${item.id}`, {
          method: "PATCH",
          json: { condition, note: nextNote.trim() || null },
        }),
      );
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  }

  /** Shrinks each photo and saves it on the device; the queue uploads it as soon as there's a connection. */
  async function addFiles(files: FileList | null) {
    if (!files || !owner) return;
    const list = Array.from(files);
    setPreparing((n) => n + list.length);
    // One at a time keeps memory low on phones and keeps photos in the order they were picked.
    for (const file of list) {
      try {
        const blob = await compressPhoto(file);
        await uploadQueue.enqueue({
          owner,
          path: `${base}/items/${item.id}/photos`,
          itemId: item.id,
          fileName: file.name.replace(/\.\w+$/, "") + (blob.type === "image/jpeg" ? ".jpg" : ""),
          blob,
        });
      } catch (e) {
        setError(errorMessage(e));
      } finally {
        setPreparing((n) => n - 1);
      }
    }
  }

  async function deletePhoto(photo: Photo) {
    try {
      await api<void>(`${base}/items/${item.id}/photos/${photo.id}`, { method: "DELETE" });
      onPhotoRemoved(photo.id);
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <article
      className={cn(
        "rounded-xl border bg-paper p-4 sm:p-5",
        item.condition === "NOT_CHECKED" ? "border-line" : "border-line-strong",
      )}
      aria-labelledby={`item-${item.id}`}
    >
      <header className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 id={`item-${item.id}`} className="font-sans text-base font-medium text-ink">
            {item.name}
            {item.quantity > 1 && <span className="font-normal text-ink-faint"> × {item.quantity}</span>}
          </h3>
          <p className="text-xs text-ink-faint">
            {ITEM_CATEGORY_LABEL[item.category]}
            {item.updatedByName && item.updatedAt && (
              <> · recorded by {item.updatedByName}, {formatDateTime(item.updatedAt)}</>
            )}
          </p>
        </div>
        {saving ? <Spinner className="size-4 text-sage-600" label="Saving" /> : !editable && <ConditionBadge condition={item.condition} />}
      </header>

      {item.baseline && <BaselineStrip baseline={item.baseline} onOpenPhoto={(photo) => onOpenPhoto(photo, item)} />}

      {editable && (
        <div className="mt-3 flex flex-wrap gap-1.5" role="radiogroup" aria-label={`Condition of ${item.name}`}>
          {CONDITIONS.map((c) => (
            <button
              key={c.value}
              type="button"
              role="radio"
              aria-checked={item.condition === c.value}
              data-on={item.condition === c.value}
              onClick={() => void save(c.value, note)}
              className={cn(
                "h-9 rounded-full border border-line-strong bg-paper px-3.5 text-sm text-ink transition-colors hover:border-ink-faint",
                toneClasses[c.tone],
              )}
            >
              {c.label}
            </button>
          ))}
        </div>
      )}

      {editable && !(noteOpen || note || needsNote(item.condition)) ? (
        <button
          type="button"
          onClick={() => setNoteOpen(true)}
          className="mt-3 text-sm text-ink-soft underline-offset-4 hover:text-ink hover:underline"
        >
          + Add a note
        </button>
      ) : editable ? (
        <div className="mt-3">
          <label htmlFor={`note-${item.id}`} className="sr-only">
            Note for {item.name}
          </label>
          <Textarea
            id={`note-${item.id}`}
            rows={2}
            maxLength={1000}
            autoFocus={noteOpen && !note}
            placeholder={needsNote(item.condition) ? "Describe the problem (required): where, how big, since when" : "Add a note (optional)"}
            value={note}
            aria-invalid={noteRequired || undefined}
            onChange={(e) => setNote(e.target.value)}
            onBlur={() => {
              if ((item.note ?? "") !== note.trim()) void save(item.condition, note);
            }}
            className="text-sm"
          />
          {noteRequired && <p className="mt-1 text-xs text-danger">A short note is needed for this condition.</p>}
        </div>
      ) : (
        item.note && <p className="mt-2 text-sm text-ink-soft">{item.note}</p>
      )}

      {(item.photos.length > 0 || queued.length > 0 || preparing > 0 || editable) && (
        <div className="mt-3 flex flex-wrap gap-2">
          {item.photos.map((photo) => (
            <div key={photo.id} className="group relative">
              <button
                type="button"
                onClick={() => onOpenPhoto(photo, item)}
                className="block size-20 overflow-hidden rounded-lg border border-line bg-parchment"
                aria-label={`Open photo of ${item.name} taken ${formatDateTime(photo.receivedAt)}`}
              >
                {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
                <img src={apiUrl(photo.url)} alt="" loading="lazy" className="size-full object-cover" />
              </button>
              {photo.canDelete && editable && (
                <button
                  type="button"
                  onClick={() => void deletePhoto(photo)}
                  className="absolute -top-1.5 -right-1.5 flex size-6 items-center justify-center rounded-full border border-line bg-paper text-xs text-ink-soft shadow-sm hover:text-danger"
                  aria-label="Remove photo"
                >
                  ×
                </button>
              )}
            </div>
          ))}
          {Array.from({ length: preparing }, (_, i) => (
            <div key={`preparing-${i}`} className="flex size-20 flex-col items-center justify-center gap-1 rounded-lg border border-line bg-parchment text-center text-[11px] text-ink-faint">
              <Spinner className="size-4" />
              Preparing
            </div>
          ))}
          {queued.map((u) => (
            <QueuedTile key={u.id} upload={u} online={online} />
          ))}
          {editable && (
            <>
              <button
                type="button"
                onClick={() => fileInput.current?.click()}
                className="flex size-20 flex-col items-center justify-center gap-1 rounded-lg border border-dashed border-line-strong text-xs text-ink-soft hover:border-sage-600 hover:text-sage-700"
              >
                <CameraIcon />
                Add photo
              </button>
              <input
                ref={fileInput}
                type="file"
                accept="image/*"
                capture="environment"
                multiple
                className="hidden"
                onChange={(e) => {
                  void addFiles(e.target.files);
                  e.target.value = "";
                }}
              />
            </>
          )}
        </div>
      )}
      {error && (
        <p className="mt-2 text-sm text-danger" role="alert">
          {error}
        </p>
      )}
    </article>
  );
}

function QueuedTile({ upload, online }: { upload: QueuedUpload; online: boolean }) {
  const [preview] = useState(() => (typeof URL.createObjectURL === "function" ? URL.createObjectURL(upload.blob) : null));
  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview);
  }, [preview]);
  const label =
    upload.state === "failed" ? "Couldn't upload" : upload.state === "uploading" ? "Uploading" : online ? "Waiting to upload" : "Saved on this device";
  return (
    <div
      className={cn(
        "relative size-20 overflow-hidden rounded-lg border text-center text-[11px]",
        upload.state === "failed" ? "border-danger/40" : "border-line",
      )}
      title={upload.error}
    >
      {preview && (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={preview} alt="" className="absolute inset-0 size-full object-cover opacity-50" />
      )}
      <div className={cn("relative flex size-full flex-col items-center justify-center gap-1 px-1", upload.state === "failed" ? "bg-danger-soft/80 text-danger" : "bg-paper/60 text-ink")}>
        {upload.state === "uploading" && <Spinner className="size-4" />}
        <span>{label}</span>
        {upload.state === "failed" && (
          <span className="flex gap-1.5">
            <button type="button" className="underline" onClick={() => void uploadQueue.retry(upload.id)}>
              Retry
            </button>
            <button type="button" className="underline" onClick={() => void uploadQueue.discard(upload.id)}>
              Discard
            </button>
          </span>
        )}
      </div>
    </div>
  );
}

export function ConditionBadge({ condition }: { condition: ItemCondition }) {
  const tone =
    condition === "GOOD"
      ? "success"
      : condition === "WORN"
        ? "warning"
        : condition === "NOT_CHECKED" || condition === "NOT_APPLICABLE"
          ? "neutral"
          : "danger";
  return <Badge tone={tone}>{CONDITION_LABEL[condition]}</Badge>;
}

function CameraIcon() {
  return (
    <svg viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="1.6" aria-hidden="true">
      <path d="M4 8h3l1.5-2h7L17 8h3v11H4z" strokeLinejoin="round" />
      <circle cx="12" cy="13.5" r="3.5" />
    </svg>
  );
}

export function PhotoViewer({ photo, item, onClose }: { photo: Photo; item: InspectionItem; onClose: () => void }) {
  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Photo of ${item.name}`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/80 p-4"
      onClick={onClose}
      onKeyDown={(e) => e.key === "Escape" && onClose()}
    >
      <div className="flex max-h-full w-full max-w-3xl flex-col overflow-hidden rounded-2xl bg-paper" onClick={(e) => e.stopPropagation()}>
        {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
        <img src={apiUrl(photo.url)} alt={`${item.name}`} className="max-h-[65vh] w-full bg-ink object-contain" />
        <div className="space-y-1.5 px-5 py-4 text-sm">
          <p className="font-medium text-ink">{item.name}</p>
          <p className="text-ink-soft">
            Received by Rentora {formatDateTime(photo.receivedAt)} · uploaded by {photo.uploadedByName}
            {photo.width && photo.height && <> · {photo.width}×{photo.height}</>}
          </p>
          <p className="font-mono text-xs break-all text-ink-faint" title="SHA-256 of the stored file">
            Fingerprint {photo.sha256}
          </p>
          <div className="flex justify-end pt-2">
            <Button variant="secondary" size="sm" onClick={onClose} autoFocus>
              Close
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
