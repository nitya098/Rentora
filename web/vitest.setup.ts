import "@testing-library/jest-dom/vitest";
import { cleanup, configure } from "@testing-library/react";
import { afterEach } from "vitest";

// findBy* and waitFor give up after 1 s by default, which a busy machine running every file in parallel can miss.
configure({ asyncUtilTimeout: 3_000 });

afterEach(() => cleanup());
