/** Base URL of the Rentora API. Set NEXT_PUBLIC_API_URL in web/.env.local; defaults to the local API. */
export const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

export type ApiMeta = {
  name: string;
  version: string;
  environment: string;
};

export async function fetchMeta(signal?: AbortSignal): Promise<ApiMeta> {
  const response = await fetch(`${API_URL}/api/v1/meta`, { signal });
  if (!response.ok) {
    throw new Error(`API responded with ${response.status}`);
  }
  return (await response.json()) as ApiMeta;
}
