"use client";

import { useState, type FormEvent } from "react";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Select } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { comparisonOf, type InspectionDetail, type InspectionItem, type Photo } from "@/lib/inspection/types";
import type { QueuedUpload } from "@/lib/inspection/upload-queue";
import { ITEM_CATEGORIES } from "@/lib/tenancy/labels";
import type { ItemCategory } from "@/lib/tenancy/types";
import { addPhoto, removePhoto, replaceItem } from "./inspection-state";
import { AfterCompletion } from "./after-completion";
import { ItemCard, PhotoViewer } from "./item-card";
import { useUploadQueue } from "./use-upload-queue";
import { ComparisonCard } from "./baseline";

/** The room-by-room walkthrough, designed to be used on a phone while standing in each room. */
function QueueBanner({ online, uploads }: { online: boolean; uploads: QueuedUpload[] }) {
  const failed = uploads.filter((u) => u.state === "failed").length;
  const waiting = uploads.length - failed;
  const photos = (n: number) => `${n} ${n === 1 ? "photo" : "photos"}`;
  if (failed > 0) {
    return (
      <Alert tone="danger" title={`${photos(failed)} couldn't be uploaded`}>
        Rentora refused {failed === 1 ? "it" : "them"}. Retry or discard {failed === 1 ? "it" : "each one"} on the item.
      </Alert>
    );
  }
  return (
    <Alert tone={online ? "info" : "warning"} title={online ? `Uploading ${photos(waiting)}` : "You're offline"}>
      {online
        ? "Photos are saved on this device until they reach Rentora. Keep this page open."
        : `Keep taking photos: they're saved on this device${waiting ? ` (${photos(waiting)} so far)` : ""} and upload when you're back online. Conditions and notes need a connection.`}
    </Alert>
  );
}

export function InspectionWorkspace({
  detail,
  update,
}: {
  detail: InspectionDetail;
  /** Functional update, so several saves in flight (e.g. a photo batch) never overwrite each other. */
  update: (fn: (d: InspectionDetail) => InspectionDetail) => void;
}) {
  const onChange = (next: InspectionDetail) => update(() => next);
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const [roomIndex, setRoomIndex] = useState(() => {
    const firstOpen = detail.rooms.findIndex((r) => r.checkedItems < r.items.length);
    return firstOpen === -1 ? 0 : firstOpen;
  });
  const [viewing, setViewing] = useState<{ photo: Photo; item: InspectionItem } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const base = `/api/v1/tenancies/${tenancy.id}/inspections/${detail.summary.id}`;
  const queue = useUploadQueue((itemId, photo) => update((d) => addPhoto(d, itemId, photo)));
  const queuedHere = queue.uploads.filter((u) => u.path.startsWith(`${base}/`));
  const { summary } = detail;
  const room = detail.rooms[Math.min(roomIndex, detail.rooms.length - 1)];
  const percent = summary.totalItems ? Math.round((summary.checkedItems / summary.totalItems) * 100) : 0;

  async function finish(action: "complete" | "reopen") {
    setPending(true);
    setError(null);
    try {
      onChange(await api<InspectionDetail>(`${base}/${action}`, { method: "POST" }));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  if (!detail.editable) {
    return <AfterCompletion detail={detail} update={update} />;
  }

  const comparison = comparisonOf(detail);

  return (
    <div className="space-y-5">
      {comparison && <ComparisonCard comparison={comparison} />}
      {(!queue.online || queuedHere.length > 0) && <QueueBanner online={queue.online} uploads={queuedHere} />}
      <div className="sticky top-16 z-10 -mx-5 border-b border-line bg-ivory/95 px-5 py-3 backdrop-blur sm:mx-0 sm:rounded-xl sm:border sm:px-5">
        <div className="flex items-center justify-between gap-4 text-sm">
          <p className="text-ink">
            <span className="font-medium">{summary.checkedItems}</span> of {summary.totalItems} items checked ·{" "}
            {summary.photoCount} {summary.photoCount === 1 ? "photo" : "photos"}
          </p>
          <span className="font-display text-lg text-sage-700">{percent}%</span>
        </div>
        <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-parchment" role="progressbar" aria-valuenow={percent} aria-valuemin={0} aria-valuemax={100} aria-label="Inspection progress">
          <div className="h-full rounded-full bg-sage-600 transition-[width]" style={{ width: `${percent}%` }} />
        </div>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-[15rem_minmax(0,1fr)]">
        <nav aria-label="Rooms" className="-mx-5 overflow-x-auto px-5 lg:mx-0 lg:overflow-visible lg:px-0">
          <ol className="flex gap-2 lg:sticky lg:top-36 lg:flex-col lg:gap-1">
            {detail.rooms.map((r, i) => {
              const done = r.checkedItems === r.items.length;
              return (
                <li key={r.name} className="shrink-0">
                  <button
                    type="button"
                    onClick={() => setRoomIndex(i)}
                    aria-current={i === roomIndex ? "step" : undefined}
                    className={cn(
                      "flex w-full items-center justify-between gap-3 rounded-lg border px-3.5 py-2 text-left text-sm transition-colors lg:border-transparent",
                      i === roomIndex ? "border-sage-600 bg-sage-50 text-ink lg:border-sage-300" : "border-line bg-paper text-ink-soft hover:text-ink lg:bg-transparent",
                    )}
                  >
                    <span className="whitespace-nowrap">{r.name}</span>
                    <span className={cn("text-xs tabular-nums", done ? "text-sage-700" : "text-ink-faint")}>
                      {done ? "✓" : `${r.checkedItems}/${r.items.length}`}
                    </span>
                  </button>
                </li>
              );
            })}
          </ol>
        </nav>

        <section aria-labelledby="room-heading" className="space-y-3">
          <div className="flex items-end justify-between gap-3">
            <h2 id="room-heading" className="text-2xl text-ink">
              {room.name}
            </h2>
            <MarkRestGood base={base} items={room.items} onItem={(item) => update((d) => replaceItem(d, item))} />
          </div>
          {room.items.map((item) => (
            <ItemCard
              key={item.id}
              item={item}
              base={base}
              editable
              onItem={(updated) => update((d) => replaceItem(d, updated))}
              queued={queuedHere.filter((u) => u.itemId === item.id)}
              owner={queue.owner}
              online={queue.online}
              onPhotoRemoved={(photoId) => update((d) => removePhoto(d, item.id, photoId))}
              onOpenPhoto={(photo, it) => setViewing({ photo, item: it })}
            />
          ))}
          <AddItem base={base} roomName={room.name} onAdded={onChange} />
          <div className="flex justify-between gap-3 pt-2">
            <Button variant="secondary" disabled={roomIndex === 0} onClick={() => setRoomIndex((i) => i - 1)}>
              ← Previous room
            </Button>
            {roomIndex < detail.rooms.length - 1 && (
              <Button variant="secondary" onClick={() => { setRoomIndex((i) => i + 1); window.scrollTo({ top: 0, behavior: "smooth" }); }}>
                Next room →
              </Button>
            )}
          </div>
        </section>
      </div>

      <Card className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-medium text-ink">Finished the walkthrough?</p>
          <p className="text-sm text-ink-soft">
            Every item needs a condition, and damaged, broken or missing items need a note. Completing makes the record read-only.
          </p>
          {error && <p className="mt-2 text-sm text-danger" role="alert">{error}</p>}
        </div>
        <Button size="lg" className="shrink-0" loading={pending} onClick={() => void finish("complete")}>
          Complete inspection
        </Button>
      </Card>

      {viewing && <PhotoViewer photo={viewing.photo} item={viewing.item} onClose={() => setViewing(null)} />}
    </div>
  );
}

/** Speeds up rooms in good shape: one tap records "Good" for every item not yet checked. */
export function MarkRestGood({ base, items, onItem }: { base: string; items: InspectionItem[]; onItem: (i: InspectionItem) => void }) {
  const { api } = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const unchecked = items.filter((i) => i.condition === "NOT_CHECKED");
  if (unchecked.length === 0 && !error) return null;
  return (
    <div className="flex flex-col items-end gap-1">
      {unchecked.length > 0 && (
        <Button
          variant="ghost"
          size="sm"
          loading={pending}
          onClick={async () => {
            setPending(true);
            setError(null);
            for (const item of unchecked) {
              try {
                onItem(await api<InspectionItem>(`${base}/items/${item.id}`, { method: "PATCH", json: { condition: "GOOD", note: item.note } }));
              } catch (e) {
                // Say so: the items already done stay done, and the button offers the rest again.
                setError(errorMessage(e));
                break;
              }
            }
            setPending(false);
          }}
        >
          Mark {unchecked.length} unchecked as good
        </Button>
      )}
      {error && (
        <p role="alert" className="text-sm text-danger">
          {error}
        </p>
      )}
    </div>
  );
}

function AddItem({ base, roomName, onAdded }: { base: string; roomName: string; onAdded: (d: InspectionDetail) => void }) {
  const { api } = useAuth();
  const [open, setOpen] = useState(false);
  const [name, setName] = useState("");
  const [category, setCategory] = useState<ItemCategory>("APPLIANCE");
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim()) return;
    try {
      onAdded(await api<InspectionDetail>(`${base}/items`, { method: "POST", json: { roomName, name: name.trim(), category } }));
      setName("");
      setOpen(false);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  if (!open) {
    return (
      <button type="button" onClick={() => setOpen(true)} className="text-sm font-medium text-sage-700 underline-offset-4 hover:underline">
        + Something else in this room
      </button>
    );
  }
  return (
    <form onSubmit={submit} className="flex flex-col gap-2 rounded-xl border border-line bg-paper p-4 sm:flex-row">
      <Input aria-label="Item name" placeholder="e.g. Split AC" maxLength={80} value={name} onChange={(e) => setName(e.target.value)} autoFocus className="h-10" />
      <Select aria-label="Category" value={category} onChange={(e) => setCategory(e.target.value as ItemCategory)} className="h-10 sm:w-40">
        {ITEM_CATEGORIES.map(([v, label]) => (
          <option key={v} value={v}>
            {label}
          </option>
        ))}
      </Select>
      <Button type="submit" className="h-10">Add</Button>
      {error && <p className="text-sm text-danger">{error}</p>}
    </form>
  );
}
