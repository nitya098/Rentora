import { Badge } from "@/components/ui/alert";
import { apiUrl } from "@/lib/api";
import { formatDateTime } from "@/lib/format";
import { CONDITION_LABEL, type Baseline, type ComparisonSummary, type ItemChange, type Photo } from "@/lib/inspection/types";

const CHANGE: Record<ItemChange, { label: string; tone: "danger" | "success" | "neutral" | "info" | "warning" } | null> = {
  WORSE: { label: "Worse than move-in", tone: "danger" },
  BETTER: { label: "Better than move-in", tone: "success" },
  CHANGED: { label: "Changed", tone: "warning" },
  NEW: { label: "New at move-out", tone: "info" },
  SAME: { label: "Same as move-in", tone: "neutral" },
  PENDING: null,
};

export function ChangeBadge({ change }: { change: ItemChange }) {
  const meta = CHANGE[change];
  return meta ? <Badge tone={meta.tone}>{meta.label}</Badge> : null;
}

/** On a move-out item: how it was recorded at move-in, with the move-in photos to compare against. */
export function BaselineStrip({ baseline, onOpenPhoto }: { baseline: Baseline; onOpenPhoto: (photo: Photo) => void }) {
  if (baseline.change === "NEW") {
    return (
      <div className="mt-3 flex flex-wrap items-center gap-2 text-sm text-ink-soft">
        <ChangeBadge change="NEW" /> Not on the move-in record.
      </div>
    );
  }
  return (
    <div className="mt-3 rounded-lg bg-parchment/70 px-3 py-2.5 text-sm">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span className="text-ink-faint">At move-in:</span>
        <span className="font-medium text-ink">{baseline.condition ? CONDITION_LABEL[baseline.condition] : "Not recorded"}</span>
        {baseline.note && <span className="text-ink-soft">· {baseline.note}</span>}
        <span className="ml-auto">
          <ChangeBadge change={baseline.change} />
        </span>
      </div>
      {baseline.photos.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-1.5">
          {baseline.photos.map((photo) => (
            <button
              key={photo.id}
              type="button"
              onClick={() => onOpenPhoto(photo)}
              className="block size-12 overflow-hidden rounded-md border border-line bg-paper"
              aria-label={`Open move-in photo taken ${formatDateTime(photo.receivedAt)}`}
            >
              {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
              <img src={apiUrl(photo.url)} alt="" loading="lazy" className="size-full object-cover" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

/** Counts of what changed since move-in. */
export function ComparisonCard({ comparison }: { comparison: ComparisonSummary }) {
  const stats: Array<[string, number, string]> = [
    ["Worse", comparison.worse, "text-danger"],
    ["Better", comparison.better, "text-sage-700"],
    ["Same", comparison.same, "text-ink"],
    ["Changed", comparison.changed, "text-warning"],
    ["New", comparison.added, "text-ink"],
  ];
  return (
    <section aria-label="Compared with move-in" className="rounded-xl border border-line bg-paper px-5 py-4 shadow-[var(--shadow-card)]">
      <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">Compared with move-in</p>
      <dl className="mt-2 flex flex-wrap gap-x-6 gap-y-2">
        {stats.map(([label, value, color]) => (
          <div key={label}>
            <dt className="text-xs text-ink-faint">{label}</dt>
            <dd className={`font-serif text-2xl tabular-nums ${value > 0 ? color : "text-ink-faint"}`}>{value}</dd>
          </div>
        ))}
        {comparison.pending > 0 && (
          <div>
            <dt className="text-xs text-ink-faint">Not checked yet</dt>
            <dd className="font-serif text-2xl text-ink-faint tabular-nums">{comparison.pending}</dd>
          </div>
        )}
      </dl>
    </section>
  );
}
