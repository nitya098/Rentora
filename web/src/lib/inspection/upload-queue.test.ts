import { describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api";
import type { Photo } from "@/lib/inspection/types";
import { MemoryStore, UploadQueue, isRetryable, type QueuedUpload } from "./upload-queue";

const photo = (id: string) => ({ id }) as unknown as Photo;
const entry = (owner: string, itemId: string) => ({ owner, path: `/api/items/${itemId}/photos`, itemId, fileName: `${itemId}.jpg`, blob: new Blob(["x"]) });
const offline = () => Promise.reject(new TypeError("Failed to fetch"));

describe("UploadQueue", () => {
  it("keeps photos while offline and uploads them in order once back online", async () => {
    const store = new MemoryStore();
    const queue = new UploadQueue(store);
    const sent: string[] = [];
    let online = false;
    const uploaded = vi.fn();
    queue.attach("asha", async (u) => {
      if (!online) return offline();
      sent.push(u.itemId);
      return photo(`p-${u.itemId}`);
    }, uploaded);

    await queue.enqueue(entry("asha", "a"));
    await queue.enqueue(entry("asha", "b"));
    await queue.kick();
    expect(queue.waiting("asha")).toBe(2);
    expect((await store.all()).map((u) => u.state)).toEqual(["waiting", "waiting"]);

    online = true;
    await queue.kick();
    expect(sent).toEqual(["a", "b"]);
    expect(uploaded).toHaveBeenCalledWith(expect.objectContaining({ itemId: "a" }), photo("p-a"));
    expect(await store.all()).toEqual([]);
  });

  it("survives a reload: a stored queue is picked up by a new instance, interrupted uploads included", async () => {
    const store = new MemoryStore();
    await store.put({ ...entry("asha", "a"), id: "1", createdAt: 2, state: "uploading" } as QueuedUpload);
    await store.put({ ...entry("asha", "b"), id: "2", createdAt: 1, state: "waiting" } as QueuedUpload);
    const queue = new UploadQueue(store);
    const sent: string[] = [];
    queue.attach("asha", async (u) => {
      sent.push(u.itemId);
      return photo(u.id);
    }, () => undefined);
    await queue.kick();
    expect(sent).toEqual(["b", "a"]);
  });

  it("stops on a refusal it can't fix, and lets the person retry or discard", async () => {
    const queue = new UploadQueue(new MemoryStore());
    let refuse = true;
    queue.attach("asha", async () => {
      if (refuse) throw new ApiError({ status: 409, detail: "The inspection is locked." });
      return photo("p");
    }, () => undefined);
    const added = await queue.enqueue(entry("asha", "a"));
    await queue.kick();
    let snapshot: QueuedUpload[] = [];
    queue.subscribe((u) => (snapshot = u));
    await Promise.resolve();
    expect(snapshot[0]).toMatchObject({ state: "failed", error: "The inspection is locked." });
    expect(queue.waiting("asha")).toBe(0);

    refuse = false;
    await queue.retry(added.id);
    expect(snapshot).toEqual([]);

    await queue.enqueue(entry("asha", "b"));
    refuse = true;
    await queue.kick();
    await queue.discard(snapshot[0].id);
    expect(snapshot).toEqual([]);
  });

  it("only uploads the signed-in person's photos", async () => {
    const queue = new UploadQueue(new MemoryStore());
    const sent: string[] = [];
    queue.attach("ravi", async (u) => {
      sent.push(u.owner);
      return photo("p");
    }, () => undefined);
    await queue.enqueue(entry("asha", "a"));
    await queue.kick();
    expect(sent).toEqual([]);
    expect(queue.waiting("asha")).toBe(1);
  });

  it("treats network trouble, expired sessions and server errors as temporary", () => {
    expect(isRetryable(new TypeError("Failed to fetch"))).toBe(true);
    expect(isRetryable(new ApiError({ status: 503 }))).toBe(true);
    expect(isRetryable(new ApiError({ status: 401 }))).toBe(true);
    expect(isRetryable(new ApiError({ status: 429 }))).toBe(true);
    expect(isRetryable(new ApiError({ status: 400 }))).toBe(false);
    expect(isRetryable(new ApiError({ status: 413 }))).toBe(false);
  });
});
