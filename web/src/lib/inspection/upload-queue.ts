import { ApiError } from "@/lib/api";
import type { Photo } from "@/lib/inspection/types";

/**
 * Inspection photos waiting to reach Rentora. Inspections happen in empty flats with weak signal, so a photo is
 * saved on the device first (IndexedDB) and uploaded in order when there's a connection. It survives a reload or
 * a closed tab, and is retried on reconnect and every few seconds while anything is waiting.
 *
 * Each entry belongs to the account that took it, so another person signing in on the same phone never uploads
 * someone else's photos under their name.
 */
export type QueuedUpload = {
  id: string;
  owner: string;
  /** API path to POST the photo to. */
  path: string;
  itemId: string;
  fileName: string;
  blob: Blob;
  createdAt: number;
  state: "waiting" | "uploading" | "failed";
  error?: string;
};

export interface UploadStore {
  all(): Promise<QueuedUpload[]>;
  put(upload: QueuedUpload): Promise<void>;
  delete(id: string): Promise<void>;
}

export type Sender = (upload: QueuedUpload) => Promise<Photo>;
type Listener = (uploads: QueuedUpload[]) => void;

/** Network trouble or a busy server: keep the photo and try again later. Anything else needs the person. */
export function isRetryable(error: unknown): boolean {
  if (error instanceof ApiError) return error.status === 0 || error.status === 401 || error.status === 408 || error.status === 429 || error.status >= 500;
  return true; // fetch throws TypeError when offline
}

export class UploadQueue {
  private uploads: QueuedUpload[] = [];
  private loaded: Promise<void> | null = null;
  private listeners = new Set<Listener>();
  private running: Promise<void> | null = null;
  private sender: { owner: string; send: Sender; onUploaded: (upload: QueuedUpload, photo: Photo) => void } | null = null;

  constructor(private readonly store: UploadStore) {}

  subscribe(listener: Listener): () => void {
    this.listeners.add(listener);
    void this.load().then(() => listener(this.uploads));
    return () => this.listeners.delete(listener);
  }

  /** Connects the queue to the signed-in account's API client; uploads start straight away. */
  attach(owner: string, send: Sender, onUploaded: (upload: QueuedUpload, photo: Photo) => void): () => void {
    this.sender = { owner, send, onUploaded };
    void this.kick();
    return () => {
      if (this.sender?.send === send) this.sender = null;
    };
  }

  async enqueue(entry: Omit<QueuedUpload, "id" | "createdAt" | "state">): Promise<QueuedUpload> {
    await this.load();
    const upload: QueuedUpload = { ...entry, id: crypto.randomUUID(), createdAt: Date.now(), state: "waiting" };
    await this.store.put(upload);
    this.uploads = [...this.uploads, upload];
    this.emit();
    void this.kick();
    return upload;
  }

  async retry(id: string): Promise<void> {
    await this.update(id, { state: "waiting", error: undefined });
    await this.kick();
  }

  async discard(id: string): Promise<void> {
    await this.store.delete(id);
    this.uploads = this.uploads.filter((u) => u.id !== id);
    this.emit();
  }

  waiting(owner: string): number {
    return this.uploads.filter((u) => u.owner === owner && u.state !== "failed").length;
  }

  /** Uploads waiting photos one at a time, oldest first. Stops at the first network failure. */
  kick(): Promise<void> {
    if (!this.running) {
      this.running = this.run().finally(() => {
        this.running = null;
      });
    }
    return this.running;
  }

  private async run(): Promise<void> {
    await this.load();
    for (;;) {
      const sender = this.sender;
      if (!sender) return;
      const next = this.uploads.find((u) => u.owner === sender.owner && u.state === "waiting");
      if (!next) return;
      await this.update(next.id, { state: "uploading" });
      try {
        const photo = await sender.send(next);
        await this.store.delete(next.id);
        this.uploads = this.uploads.filter((u) => u.id !== next.id);
        this.emit();
        sender.onUploaded(next, photo);
      } catch (error) {
        if (isRetryable(error)) {
          await this.update(next.id, { state: "waiting", error: undefined });
          return;
        }
        await this.update(next.id, { state: "failed", error: error instanceof Error ? error.message : "Upload failed" });
      }
    }
  }

  private async update(id: string, patch: Partial<QueuedUpload>): Promise<void> {
    const current = this.uploads.find((u) => u.id === id);
    if (!current) return;
    const next = { ...current, ...patch };
    this.uploads = this.uploads.map((u) => (u.id === id ? next : u));
    this.emit();
    // "uploading" is never stored: after a reload, an interrupted upload is simply waiting again.
    await this.store.put(next.state === "uploading" ? { ...next, state: "waiting" } : next);
  }

  private load(): Promise<void> {
    this.loaded ??= this.store.all().then(
      (all) => {
        this.uploads = all.map((u): QueuedUpload => (u.state === "uploading" ? { ...u, state: "waiting" } : u)).sort((a, b) => a.createdAt - b.createdAt);
      },
      () => {
        this.uploads = [];
      },
    );
    return this.loaded;
  }

  private emit() {
    for (const listener of this.listeners) listener(this.uploads);
  }
}

/** Keeps uploads in memory only: for browsers without IndexedDB (some private modes) and for tests. */
export class MemoryStore implements UploadStore {
  private readonly items = new Map<string, QueuedUpload>();
  async all() {
    return [...this.items.values()];
  }
  async put(upload: QueuedUpload) {
    this.items.set(upload.id, upload);
  }
  async delete(id: string) {
    this.items.delete(id);
  }
}

class IndexedDbStore implements UploadStore {
  private db: Promise<IDBDatabase> | null = null;

  private open(): Promise<IDBDatabase> {
    this.db ??= new Promise((resolve, reject) => {
      const request = indexedDB.open("rentora", 1);
      request.onupgradeneeded = () => request.result.createObjectStore("photo-uploads", { keyPath: "id" });
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
    return this.db;
  }

  private async tx<T>(mode: IDBTransactionMode, run: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
    const db = await this.open();
    return new Promise((resolve, reject) => {
      const request = run(db.transaction("photo-uploads", mode).objectStore("photo-uploads"));
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  all() {
    return this.tx("readonly", (s) => s.getAll() as IDBRequest<QueuedUpload[]>);
  }
  async put(upload: QueuedUpload) {
    await this.tx("readwrite", (s) => s.put(upload));
  }
  async delete(id: string) {
    await this.tx("readwrite", (s) => s.delete(id));
  }
}

/** Falls back to memory if IndexedDB is missing or refuses to open. */
class ResilientStore implements UploadStore {
  private delegate: UploadStore = typeof indexedDB === "undefined" ? new MemoryStore() : new IndexedDbStore();

  private async call<T>(f: (s: UploadStore) => Promise<T>): Promise<T> {
    try {
      return await f(this.delegate);
    } catch {
      if (this.delegate instanceof MemoryStore) throw new Error("Upload storage failed");
      this.delegate = new MemoryStore();
      return f(this.delegate);
    }
  }
  all() {
    return this.call((s) => s.all());
  }
  put(u: QueuedUpload) {
    return this.call((s) => s.put(u));
  }
  delete(id: string) {
    return this.call((s) => s.delete(id));
  }
}

export const uploadQueue = new UploadQueue(new ResilientStore());
