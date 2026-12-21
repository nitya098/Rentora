"use client";

import { useState, type FormEvent } from "react";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Field, Input, Select, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { ITEM_CATEGORIES, ITEM_CATEGORY_LABEL, ROOM_TYPES, ROOM_TYPE_LABEL } from "@/lib/tenancy/labels";
import type { Item, ItemCategory, Room, RoomType } from "@/lib/tenancy/types";

/** Rooms and items form the checklist for the move-in inspection. */
export default function RoomsPage() {
  const { tenancy, setTenancy } = useTenancy();
  const editable = tenancy.status !== "CANCELLED";
  const itemCount = tenancy.rooms.reduce((sum, r) => sum + r.items.length, 0);

  const replaceRoom = (room: Room) =>
    setTenancy({ ...tenancy, rooms: tenancy.rooms.map((r) => (r.id === room.id ? room : r)) });
  const removeRoom = (roomId: string) => setTenancy({ ...tenancy, rooms: tenancy.rooms.filter((r) => r.id !== roomId) });
  const addRoom = (room: Room) => setTenancy({ ...tenancy, rooms: [...tenancy.rooms, room] });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h2 className="text-2xl text-ink">Inspection checklist</h2>
          <p className="mt-1 max-w-2xl text-ink-soft">
            {tenancy.rooms.length} rooms, {itemCount} items. At move-in you&apos;ll record the condition of each item with
            photos. Add anything specific to this home, like an AC or a sofa. Once the inspection has started,
            changes here no longer affect it.
          </p>
        </div>
      </div>
      {tenancy.rooms.length === 0 && (
        <Alert tone="info">No rooms yet. Add the rooms of this home below.</Alert>
      )}
      <div className="grid grid-cols-1 items-start gap-5 lg:grid-cols-2">
        {tenancy.rooms.map((room) => (
          <RoomCard key={room.id} room={room} editable={editable} onChange={replaceRoom} onRemoved={() => removeRoom(room.id)} />
        ))}
      </div>
      {editable && <AddRoomForm onAdded={addRoom} />}
    </div>
  );
}

function RoomCard({
  room,
  editable,
  onChange,
  onRemoved,
}: {
  room: Room;
  editable: boolean;
  onChange: (room: Room) => void;
  onRemoved: () => void;
}) {
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const base = `/api/v1/tenancies/${tenancy.id}/rooms/${room.id}`;
  const [renaming, setRenaming] = useState(false);
  const [name, setName] = useState(room.name);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run<T>(action: () => Promise<T>) {
    setError(null);
    try {
      return await action();
    } catch (e) {
      setError(errorMessage(e));
      return undefined;
    }
  }

  return (
    <Card className="overflow-hidden">
      <div className="flex items-start justify-between gap-3 border-b border-line px-5 py-4">
        {renaming ? (
          <form
            className="flex flex-1 gap-2"
            onSubmit={async (e) => {
              e.preventDefault();
              if (!name.trim()) return;
              const updated = await run(() => api<Room>(base, { method: "PATCH", json: { name: name.trim() } }));
              if (updated) {
                onChange(updated);
                setRenaming(false);
              }
            }}
          >
            <Input aria-label="Room name" maxLength={60} value={name} onChange={(e) => setName(e.target.value)} autoFocus className="h-9" />
            <Button type="submit" size="sm">
              Save
            </Button>
          </form>
        ) : (
          <div className="min-w-0">
            <h3 className="truncate text-xl text-ink">{room.name}</h3>
            <p className="text-sm text-ink-faint">
              {ROOM_TYPE_LABEL[room.roomType] !== room.name && <>{ROOM_TYPE_LABEL[room.roomType]} · </>}
              {room.items.length} {room.items.length === 1 ? "item" : "items"}
            </p>
          </div>
        )}
        {editable && !renaming && (
          <div className="flex shrink-0 gap-1">
            <Button variant="ghost" size="sm" onClick={() => setRenaming(true)}>
              Rename
            </Button>
            {confirmDelete ? (
              <Button
                variant="danger"
                size="sm"
                onClick={async () => {
                  setError(null);
                  try {
                    await api<void>(base, { method: "DELETE" });
                    onRemoved();
                  } catch (e) {
                    setError(errorMessage(e));
                  }
                }}
              >
                Remove room?
              </Button>
            ) : (
              <Button variant="ghost" size="sm" onClick={() => setConfirmDelete(true)}>
                Remove
              </Button>
            )}
          </div>
        )}
      </div>
      <ul className="divide-y divide-line">
        {room.items.map((item) => (
          <ItemRow key={item.id} item={item} editable={editable} base={base} onChange={onChange} onError={setError} />
        ))}
        {room.items.length === 0 && <li className="px-5 py-4 text-sm text-ink-faint">No items yet.</li>}
      </ul>
      {error && (
        <div className="px-5 pb-4">
          <Alert tone="danger">{error}</Alert>
        </div>
      )}
      {editable && <AddItemForm base={base} onAdded={onChange} />}
    </Card>
  );
}

function ItemRow({
  item,
  editable,
  base,
  onChange,
  onError,
}: {
  item: Item;
  editable: boolean;
  base: string;
  onChange: (room: Room) => void;
  onError: (message: string | null) => void;
}) {
  const { api } = useAuth();
  const [editing, setEditing] = useState(false);
  const [name, setName] = useState(item.name);
  const [category, setCategory] = useState<ItemCategory>(item.category);
  const [quantity, setQuantity] = useState(String(item.quantity));

  async function save(event: FormEvent) {
    event.preventDefault();
    const qty = Number(quantity);
    if (!name.trim() || !Number.isInteger(qty) || qty < 1 || qty > 99) {
      onError("Give the item a name and a quantity from 1 to 99.");
      return;
    }
    try {
      onChange(await api<Room>(`${base}/items/${item.id}`, { method: "PUT", json: { name: name.trim(), category, quantity: qty } }));
      setEditing(false);
      onError(null);
    } catch (e) {
      onError(errorMessage(e));
    }
  }

  if (editing) {
    return (
      <li className="px-5 py-3">
        <form onSubmit={save} className="grid grid-cols-1 gap-2 sm:grid-cols-[minmax(0,1fr)_8rem_4rem]">
          <Input aria-label="Item name" maxLength={80} value={name} onChange={(e) => setName(e.target.value)} className="h-9" autoFocus />
          <Select aria-label="Category" value={category} onChange={(e) => setCategory(e.target.value as ItemCategory)} className="h-9">
            {ITEM_CATEGORIES.map(([v, label]) => (
              <option key={v} value={v}>
                {label}
              </option>
            ))}
          </Select>
          <Input aria-label="Quantity" inputMode="numeric" value={quantity} onChange={(e) => setQuantity(e.target.value.replace(/\D/g, ""))} className="h-9" />
          <div className="flex justify-end gap-1 sm:col-span-3">
            <Button type="submit" size="sm">
              Save
            </Button>
            <Button variant="ghost" size="sm" onClick={() => setEditing(false)}>
              Cancel
            </Button>
            <Button
              variant="ghost"
              size="sm"
              className="text-danger hover:bg-danger-soft hover:text-danger"
              onClick={async () => {
                try {
                  onChange(await api<Room>(`${base}/items/${item.id}`, { method: "DELETE" }));
                } catch (e) {
                  onError(errorMessage(e));
                }
              }}
            >
              Remove
            </Button>
          </div>
        </form>
      </li>
    );
  }

  return (
    <li className="flex items-center justify-between gap-3 px-5 py-2.5">
      <div className="min-w-0">
        <p className="truncate text-ink">
          {item.name}
          {item.quantity > 1 && <span className="text-ink-faint"> × {item.quantity}</span>}
        </p>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        <Badge tone="neutral">{ITEM_CATEGORY_LABEL[item.category]}</Badge>
        {editable && (
          <Button variant="ghost" size="sm" onClick={() => setEditing(true)} aria-label={`Edit ${item.name}`}>
            Edit
          </Button>
        )}
      </div>
    </li>
  );
}

function AddItemForm({ base, onAdded }: { base: string; onAdded: (room: Room) => void }) {
  const { api } = useAuth();
  const [name, setName] = useState("");
  const [category, setCategory] = useState<ItemCategory>("FURNITURE");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim()) return;
    setPending(true);
    setError(null);
    try {
      onAdded(await api<Room>(`${base}/items`, { method: "POST", json: { name: name.trim(), category, quantity: 1 } }));
      setName("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <form onSubmit={submit} className="border-t border-line bg-ivory/50 px-5 py-3">
      <div className="flex flex-col gap-2 sm:flex-row">
        <Input aria-label="New item" placeholder="Add an item, e.g. Split AC" maxLength={80} value={name} onChange={(e) => setName(e.target.value)} className="h-9" />
        <Select aria-label="Category" value={category} onChange={(e) => setCategory(e.target.value as ItemCategory)} className="h-9 sm:w-40">
          {ITEM_CATEGORIES.map(([v, label]) => (
            <option key={v} value={v}>
              {label}
            </option>
          ))}
        </Select>
        <Button type="submit" size="sm" variant="secondary" loading={pending} className="h-9">
          Add
        </Button>
      </div>
      {error && <p className="mt-2 text-sm text-danger" role="alert">{error}</p>}
    </form>
  );
}

function AddRoomForm({ onAdded }: { onAdded: (room: Room) => void }) {
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const [name, setName] = useState("");
  const [roomType, setRoomType] = useState<RoomType>("BEDROOM");
  const [withDefaults, setWithDefaults] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim()) {
      setError("Give the room a name.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      onAdded(
        await api<Room>(`/api/v1/tenancies/${tenancy.id}/rooms`, {
          method: "POST",
          json: { name: name.trim(), roomType, withDefaultItems: withDefaults },
        }),
      );
      setName("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card className="p-6">
      <form onSubmit={submit} noValidate className="space-y-4">
        <h3 className="text-xl text-ink">Add a room</h3>
        <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_14rem]">
          <Field id="room-name" label="Name" error={error}>
            <Input {...fieldAria("room-name", error)} maxLength={60} placeholder="e.g. Guest bedroom" value={name} onChange={(e) => setName(e.target.value)} />
          </Field>
          <Field id="room-type" label="Type">
            <Select {...fieldAria("room-type")} value={roomType} onChange={(e) => setRoomType(e.target.value as RoomType)}>
              {ROOM_TYPES.map(([v, label]) => (
                <option key={v} value={v}>
                  {label}
                </option>
              ))}
            </Select>
          </Field>
        </div>
        <label className="flex items-center gap-2.5 text-sm text-ink-soft">
          <input
            type="checkbox"
            checked={withDefaults}
            onChange={(e) => setWithDefaults(e.target.checked)}
            className="size-4 rounded border-line-strong accent-sage-600"
          />
          Start with the usual items for this type of room
        </label>
        <div className="flex justify-end">
          <Button type="submit" loading={pending}>
            Add room
          </Button>
        </div>
      </form>
    </Card>
  );
}
