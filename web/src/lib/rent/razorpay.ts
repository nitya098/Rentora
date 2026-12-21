import type { CheckoutResult, CheckoutView } from "./types";

/** The parts of Razorpay Checkout's browser API we use. */
type RazorpayInstance = { open(): void; on(event: "payment.failed", handler: (response: { error?: { description?: string } }) => void): void };
type RazorpayConstructor = new (options: Record<string, unknown>) => RazorpayInstance;

declare global {
  interface Window {
    Razorpay?: RazorpayConstructor;
  }
}

const SCRIPT_URL = "https://checkout.razorpay.com/v1/checkout.js";
let loading: Promise<RazorpayConstructor> | null = null;

function loadScript(): Promise<RazorpayConstructor> {
  if (window.Razorpay) return Promise.resolve(window.Razorpay);
  loading ??= new Promise((resolve, reject) => {
    const script = document.createElement("script");
    script.src = SCRIPT_URL;
    script.async = true;
    script.onload = () => (window.Razorpay ? resolve(window.Razorpay) : reject(new Error("Razorpay didn't load")));
    script.onerror = () => {
      loading = null;
      reject(new Error("Couldn't load the payment window. Check your connection and try again."));
    };
    document.head.appendChild(script);
  });
  return loading;
}

export class CheckoutCancelled extends Error {
  constructor() {
    super("Payment cancelled. Nothing was charged.");
  }
}

/**
 * Opens Razorpay Checkout for an order. Resolves with what the server needs to verify the payment;
 * rejects with {@link CheckoutCancelled} if the window is closed, or an Error if the payment fails.
 */
export async function openRazorpayCheckout(order: CheckoutView): Promise<CheckoutResult> {
  const Razorpay = await loadScript();
  return new Promise((resolve, reject) => {
    let failure: string | null = null;
    const checkout = new Razorpay({
      key: order.keyId,
      amount: order.amountPaise,
      currency: order.currency,
      order_id: order.orderId,
      name: "Rentora",
      description: order.description,
      prefill: { name: order.payerName, email: order.payerEmail },
      theme: { color: "#4f6e59" },
      handler: (response: { razorpay_order_id: string; razorpay_payment_id: string; razorpay_signature: string }) =>
        resolve({
          gatewayOrderId: response.razorpay_order_id,
          gatewayPaymentId: response.razorpay_payment_id,
          signature: response.razorpay_signature,
        }),
      modal: {
        // Razorpay lets people retry inside the window after a failure; only report once they close it.
        ondismiss: () => reject(failure ? new Error(failure) : new CheckoutCancelled()),
      },
    });
    checkout.on("payment.failed", (response) => {
      failure = response.error?.description ?? "The payment failed.";
    });
    checkout.open();
  });
}
