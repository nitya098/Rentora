import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it, vi } from "vitest";
import { OtpInput } from "./otp-input";

function Harness({ onComplete }: { onComplete: (code: string) => void }) {
  const [value, setValue] = useState("");
  return <OtpInput value={value} onChange={setValue} onComplete={onComplete} />;
}

describe("OtpInput", () => {
  it("fills every box from a pasted code and completes", async () => {
    const onComplete = vi.fn();
    render(<Harness onComplete={onComplete} />);

    await userEvent.click(screen.getByLabelText("Digit 1 of 6"));
    await userEvent.paste("12 34-56");

    expect(onComplete).toHaveBeenCalledWith("123456");
    expect(screen.getByLabelText("Digit 6 of 6")).toHaveValue("6");
  });

  it("moves forward while typing and back on Backspace", async () => {
    const onComplete = vi.fn();
    render(<Harness onComplete={onComplete} />);

    await userEvent.click(screen.getByLabelText("Digit 1 of 6"));
    await userEvent.keyboard("12");
    expect(screen.getByLabelText("Digit 3 of 6")).toHaveFocus();

    await userEvent.keyboard("{Backspace}");
    expect(screen.getByLabelText("Digit 2 of 6")).toHaveFocus();
    expect(screen.getByLabelText("Digit 2 of 6")).toHaveValue("");
    expect(onComplete).not.toHaveBeenCalled();
  });

  it("ignores letters", async () => {
    render(<Harness onComplete={vi.fn()} />);
    await userEvent.click(screen.getByLabelText("Digit 1 of 6"));
    await userEvent.keyboard("a");
    expect(screen.getByLabelText("Digit 1 of 6")).toHaveValue("");
  });
});
