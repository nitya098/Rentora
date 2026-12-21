import { ApiStatus } from "./api-status";

export default function Home() {
  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col justify-center gap-4 p-8">
      <h1 className="text-3xl font-semibold">Rentora</h1>
      <p>
        A shared record of your rental&apos;s condition, rent and deposit, so move-out
        deductions are settled with evidence.
      </p>
      <ApiStatus />
    </main>
  );
}
