import type { Metadata } from "next";
import { DemoStart } from "@/components/demo/demo-start";
import { Logo } from "@/components/ui/logo";
import { MAIN_ID } from "@/components/ui/skip-link";

export const metadata: Metadata = {
  title: "Try the demo",
  description: "Explore Rentora with a sample tenancy: fictional people, real features, deleted after two hours.",
};

export default function DemoPage() {
  return (
    <div className="flex flex-1 flex-col">
      <header className="border-b border-line">
        <div className="mx-auto flex w-full max-w-5xl items-center px-5 py-5 sm:px-8">
          <Logo />
        </div>
      </header>
      <main id={MAIN_ID} tabIndex={-1} className="mx-auto w-full max-w-5xl flex-1 px-5 py-12 sm:px-8">
        <DemoStart />
      </main>
    </div>
  );
}
