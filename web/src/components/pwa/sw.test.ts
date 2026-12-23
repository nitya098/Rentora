// Runs public/sw.js against fake service-worker globals, to pin down what it may and may not cache.
import fs from "node:fs";
import path from "node:path";
import { beforeEach, describe, expect, it, type Mock, vi } from "vitest";

type Handler = (event: FakeEvent) => void;
type FakeEvent = { request?: Request; respondWith: (r: Promise<Response> | Response) => void; waitUntil: (p: Promise<unknown>) => void };

const ORIGIN = "https://rentora.example";
const source = fs.readFileSync(path.join(__dirname, "../../../public/sw.js"), "utf8");

function harness(network: (req: Request | string) => Promise<Response>) {
  const stores = new Map<string, Map<string, Response>>();
  const open = async (name: string) => {
    if (!stores.has(name)) stores.set(name, new Map());
    const store = stores.get(name)!;
    const key = (r: Request | string) => new URL(typeof r === "string" ? r : r.url, ORIGIN).href;
    return {
      put: async (r: Request | string, res: Response) => void store.set(key(r), res),
      addAll: async (urls: string[]) => {
        for (const u of urls) store.set(key(u), await network(u));
      },
      keys: async () => [...store.keys()].map((u) => new Request(u)),
      delete: async (r: Request) => store.delete(r.url),
      match: async (r: Request | string) => store.get(key(r)),
    };
  };
  const caches = {
    open,
    keys: async () => [...stores.keys()],
    delete: async (n: string) => stores.delete(n),
    match: async (r: Request | string, opts?: { cacheName?: string }) => {
      for (const [name] of stores) {
        if (opts?.cacheName && opts.cacheName !== name) continue;
        const hit = await (await open(name)).match(r);
        if (hit) return hit;
      }
      return undefined;
    },
  };
  const handlers: Record<string, Handler> = {};
  const self = {
    location: { origin: ORIGIN },
    addEventListener: (type: string, h: Handler) => (handlers[type] = h),
    skipWaiting: vi.fn(async () => undefined),
    clients: { claim: vi.fn(async () => undefined) },
  };
  new Function("self", "caches", "fetch", source)(self, caches, (r: Request | string) => network(r));

  async function dispatch(type: string, request?: Request) {
    let responded: Promise<Response> | Response | undefined;
    const waits: Promise<unknown>[] = [];
    handlers[type]({ request, respondWith: (r) => (responded = r), waitUntil: (p) => void waits.push(p) });
    const response = responded ? await responded : undefined;
    await Promise.all(waits);
    return response;
  }
  const cachedUrls = () => [...stores.values()].flatMap((s) => [...s.keys()]);
  return { dispatch, cachedUrls, stores };
}

const page = (mode: RequestMode | "navigate", url: string, method = "GET") => {
  const r = new Request(new URL(url, ORIGIN), { method });
  Object.defineProperty(r, "mode", { value: mode });
  return r;
};

let network: Mock<(r: Request | string) => Promise<Response>>;
beforeEach(() => {
  network = vi.fn(async (r: Request | string) => {
    const url = typeof r === "string" ? r : new URL(r.url).pathname;
    if (url === "/offline") return new Response('<link href="/_next/static/css/app.css"><script src="/_next/static/chunks/a.js?dpl=1&amp;v=2"><script>self.__next_f.push([1,"\\/_next\\/static\\/chunks\\/c.js\\"])</script>', { status: 200 });
    const res = new Response(`body of ${url}`, { status: 200 });
    Object.defineProperty(res, "type", { value: "basic" });
    return res;
  });
});

describe("service worker", () => {
  it("installs the offline page with the files it needs", async () => {
    const sw = harness(network);
    await sw.dispatch("install");
    expect(sw.cachedUrls()).toEqual(
      expect.arrayContaining([`${ORIGIN}/offline`, `${ORIGIN}/_next/static/css/app.css`, `${ORIGIN}/_next/static/chunks/a.js?dpl=1&v=2`, `${ORIGIN}/icons/icon-192.png`]),
    );
  });

  it("never touches the API, other methods or other sites", async () => {
    const sw = harness(network);
    for (const r of [
      page("cors", "/api/v1/tenancies"),
      page("cors", "/api/v1/tenancies/1/photos/2"),
      page("cors", "/api/v1/demo", "POST"),
      page("cors", "/_next/static/chunks/a.js", "POST"),
      new Request("https://checkout.razorpay.com/v1/checkout.js"),
    ]) {
      expect(await sw.dispatch("fetch", r)).toBeUndefined();
    }
    expect(sw.cachedUrls()).toEqual([]);
  });

  it("leaves page data requests (React Server Components) to the network", async () => {
    const sw = harness(network);
    expect(await sw.dispatch("fetch", page("cors", "/app/tenancies/1?_rsc=abc"))).toBeUndefined();
  });

  it("loads pages from the network and never stores them", async () => {
    const sw = harness(network);
    const res = await sw.dispatch("fetch", page("navigate", "/app/tenancies/1"));
    expect(await res!.text()).toBe("body of /app/tenancies/1");
    expect(sw.cachedUrls()).toEqual([]);
  });

  it("shows the offline page when a page can't be loaded", async () => {
    const sw = harness(network);
    await sw.dispatch("install");
    network.mockRejectedValue(new TypeError("offline"));
    const res = await sw.dispatch("fetch", page("navigate", "/app"));
    expect(await res!.text()).toContain("/_next/static/css/app.css");
  });

  it("serves build files from the cache once fetched", async () => {
    const sw = harness(network);
    await sw.dispatch("fetch", page("no-cors", "/_next/static/chunks/b.js"));
    network.mockRejectedValue(new TypeError("offline"));
    const res = await sw.dispatch("fetch", page("no-cors", "/_next/static/chunks/b.js"));
    expect(await res!.text()).toBe("body of /_next/static/chunks/b.js");
  });

  it("drops caches from older versions when it takes over", async () => {
    const sw = harness(network);
    await sw.stores.set("rentora-static-v0", new Map());
    sw.stores.set("someone-else", new Map());
    await sw.dispatch("activate");
    expect([...sw.stores.keys()]).toEqual(["someone-else"]);
  });
});
