import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ScrollRegion } from "./scroll-region";
import { SkipLink } from "./skip-link";

describe("SkipLink", () => {
  it("points at the main content", () => {
    render(<SkipLink />);
    expect(screen.getByRole("link", { name: "Skip to main content" })).toHaveAttribute("href", "#main-content");
  });
});

describe("ScrollRegion", () => {
  it("is a named region that keyboard users can focus to scroll", () => {
    render(<ScrollRegion label="Statement"><table /></ScrollRegion>);
    const region = screen.getByRole("region", { name: "Statement" });
    expect(region).toHaveAttribute("tabindex", "0");
  });
});
