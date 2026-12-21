"use client";

import { Field, Input, Select, fieldAria } from "@/components/ui/field";
import { paiseToRupeesInput, parseRupeesToPaise } from "@/lib/format";
import { INDIAN_STATES, PROPERTY_TYPES } from "@/lib/tenancy/labels";
import type { PropertyInput, PropertyType, Terms } from "@/lib/tenancy/types";

// ---------- property ----------

export type PropertyFormState = {
  nickname: string;
  addressLine1: string;
  addressLine2: string;
  locality: string;
  city: string;
  state: string;
  pincode: string;
  propertyType: PropertyType;
};

export type Errors = Record<string, string>;

export const emptyProperty: PropertyFormState = {
  nickname: "",
  addressLine1: "",
  addressLine2: "",
  locality: "",
  city: "",
  state: "Karnataka",
  pincode: "",
  propertyType: "APARTMENT",
};

export function propertyToForm(p: PropertyInput): PropertyFormState {
  return { ...p, addressLine2: p.addressLine2 ?? "", locality: p.locality ?? "" };
}

export function validateProperty(f: PropertyFormState): { value: PropertyInput | null; errors: Errors } {
  const errors: Errors = {};
  if (!f.nickname.trim()) errors.nickname = "Give the property a short name.";
  if (!f.addressLine1.trim()) errors.addressLine1 = "Enter the flat or house number and building.";
  if (!f.city.trim()) errors.city = "Enter the city.";
  if (!f.state.trim()) errors.state = "Choose the state.";
  if (!/^[1-9][0-9]{5}$/.test(f.pincode.trim())) errors.pincode = "Enter a 6-digit PIN code.";
  if (Object.keys(errors).length) return { value: null, errors };
  return {
    value: {
      nickname: f.nickname.trim(),
      addressLine1: f.addressLine1.trim(),
      addressLine2: f.addressLine2.trim() || null,
      locality: f.locality.trim() || null,
      city: f.city.trim(),
      state: f.state,
      pincode: f.pincode.trim(),
      propertyType: f.propertyType,
    },
    errors,
  };
}

export function PropertyFields({
  value,
  onChange,
  errors,
  prefix = "property",
}: {
  value: PropertyFormState;
  onChange: (v: PropertyFormState) => void;
  errors: Errors;
  prefix?: string;
}) {
  const set = (key: keyof PropertyFormState) => (e: { target: { value: string } }) =>
    onChange({ ...value, [key]: e.target.value });
  const id = (k: string) => `${prefix}-${k}`;
  return (
    <div className="grid gap-5 sm:grid-cols-2">
      <Field id={id("nickname")} label="Name for this home" hint="Only you two see this, e.g. “Indiranagar 2BHK”." error={errors.nickname} className="sm:col-span-2">
        <Input {...fieldAria(id("nickname"), errors.nickname, true)} maxLength={80} value={value.nickname} onChange={set("nickname")} />
      </Field>
      <Field id={id("propertyType")} label="Type">
        <Select {...fieldAria(id("propertyType"))} value={value.propertyType} onChange={set("propertyType")}>
          {PROPERTY_TYPES.map(([v, label]) => (
            <option key={v} value={v}>
              {label}
            </option>
          ))}
        </Select>
      </Field>
      <div className="hidden sm:block" />
      <Field id={id("addressLine1")} label="Flat / house no. and building" error={errors.addressLine1} className="sm:col-span-2">
        <Input {...fieldAria(id("addressLine1"), errors.addressLine1)} autoComplete="address-line1" maxLength={200} value={value.addressLine1} onChange={set("addressLine1")} />
      </Field>
      <Field id={id("addressLine2")} label="Street" optional className="sm:col-span-2">
        <Input {...fieldAria(id("addressLine2"))} autoComplete="address-line2" maxLength={200} value={value.addressLine2} onChange={set("addressLine2")} />
      </Field>
      <Field id={id("locality")} label="Locality / area" optional>
        <Input {...fieldAria(id("locality"))} maxLength={100} value={value.locality} onChange={set("locality")} />
      </Field>
      <Field id={id("city")} label="City" error={errors.city}>
        <Input {...fieldAria(id("city"), errors.city)} autoComplete="address-level2" maxLength={100} value={value.city} onChange={set("city")} />
      </Field>
      <Field id={id("state")} label="State" error={errors.state}>
        <Select {...fieldAria(id("state"), errors.state)} value={value.state} onChange={set("state")}>
          {INDIAN_STATES.map((s) => (
            <option key={s}>{s}</option>
          ))}
        </Select>
      </Field>
      <Field id={id("pincode")} label="PIN code" error={errors.pincode}>
        <Input
          {...fieldAria(id("pincode"), errors.pincode)}
          autoComplete="postal-code"
          inputMode="numeric"
          maxLength={6}
          value={value.pincode}
          onChange={(e) => onChange({ ...value, pincode: e.target.value.replace(/\D/g, "") })}
        />
      </Field>
    </div>
  );
}

// ---------- terms ----------

export type TermsFormState = {
  rent: string;
  deposit: string;
  rentDueDay: string;
  startDate: string;
  endDate: string;
  noticePeriodDays: string;
};

export const emptyTerms: TermsFormState = {
  rent: "",
  deposit: "",
  rentDueDay: "5",
  startDate: "",
  endDate: "",
  noticePeriodDays: "30",
};

export function termsToForm(t: Terms): TermsFormState {
  return {
    rent: paiseToRupeesInput(t.monthlyRentPaise),
    deposit: paiseToRupeesInput(t.securityDepositPaise),
    rentDueDay: String(t.rentDueDay),
    startDate: t.startDate,
    endDate: t.endDate ?? "",
    noticePeriodDays: String(t.noticePeriodDays),
  };
}

export function validateTerms(f: TermsFormState): { value: Terms | null; errors: Errors } {
  const errors: Errors = {};
  const rent = parseRupeesToPaise(f.rent);
  const deposit = parseRupeesToPaise(f.deposit || "0");
  const due = Number(f.rentDueDay);
  const notice = Number(f.noticePeriodDays);
  if (rent === null || rent < 100) errors.rent = "Enter the monthly rent in rupees.";
  else if (rent > 1_00_00_000_00) errors.rent = "That looks too high. Check for an extra zero.";
  if (deposit === null) errors.deposit = "Enter the deposit in rupees, or 0.";
  if (!Number.isInteger(due) || due < 1 || due > 28) errors.rentDueDay = "Choose a day from 1 to 28.";
  if (!f.startDate) errors.startDate = "Choose the move-in date.";
  if (f.endDate && f.startDate && f.endDate <= f.startDate) errors.endDate = "End date must be after the start date.";
  if (!Number.isInteger(notice) || notice < 0 || notice > 365) errors.noticePeriodDays = "Enter 0 to 365 days.";
  if (Object.keys(errors).length || rent === null || deposit === null) return { value: null, errors };
  return {
    value: {
      monthlyRentPaise: rent,
      securityDepositPaise: deposit,
      rentDueDay: due,
      startDate: f.startDate,
      endDate: f.endDate || null,
      noticePeriodDays: notice,
    },
    errors,
  };
}

export function TermsFields({
  value,
  onChange,
  errors,
  prefix = "terms",
}: {
  value: TermsFormState;
  onChange: (v: TermsFormState) => void;
  errors: Errors;
  prefix?: string;
}) {
  const set = (key: keyof TermsFormState) => (e: { target: { value: string } }) =>
    onChange({ ...value, [key]: e.target.value });
  const id = (k: string) => `${prefix}-${k}`;
  return (
    <div className="grid gap-5 sm:grid-cols-2">
      <Field id={id("rent")} label="Monthly rent" error={errors.rent}>
        <RupeeInput id={id("rent")} error={errors.rent} value={value.rent} onChange={set("rent")} />
      </Field>
      <Field id={id("deposit")} label="Security deposit" error={errors.deposit} hint="The amount Rentora helps you settle at move-out.">
        <RupeeInput id={id("deposit")} error={errors.deposit} hasHint value={value.deposit} onChange={set("deposit")} />
      </Field>
      <Field id={id("startDate")} label="Tenancy starts" error={errors.startDate}>
        <Input {...fieldAria(id("startDate"), errors.startDate)} type="date" value={value.startDate} onChange={set("startDate")} />
      </Field>
      <Field id={id("endDate")} label="Tenancy ends" optional error={errors.endDate} hint="The last day of the tenancy. Leave empty if open-ended.">
        <Input {...fieldAria(id("endDate"), errors.endDate, true)} type="date" value={value.endDate} min={value.startDate || undefined} onChange={set("endDate")} />
      </Field>
      <Field id={id("rentDueDay")} label="Rent due on day" error={errors.rentDueDay}>
        <Select {...fieldAria(id("rentDueDay"), errors.rentDueDay)} value={value.rentDueDay} onChange={set("rentDueDay")}>
          {Array.from({ length: 28 }, (_, i) => i + 1).map((d) => (
            <option key={d} value={d}>
              {d}
            </option>
          ))}
        </Select>
      </Field>
      <Field id={id("noticePeriodDays")} label="Notice period (days)" error={errors.noticePeriodDays}>
        <Input
          {...fieldAria(id("noticePeriodDays"), errors.noticePeriodDays)}
          inputMode="numeric"
          maxLength={3}
          value={value.noticePeriodDays}
          onChange={(e) => onChange({ ...value, noticePeriodDays: e.target.value.replace(/\D/g, "") })}
        />
      </Field>
    </div>
  );
}

function RupeeInput({
  id,
  error,
  hasHint = false,
  value,
  onChange,
}: {
  id: string;
  error?: string;
  hasHint?: boolean;
  value: string;
  onChange: (e: { target: { value: string } }) => void;
}) {
  return (
    <div className="relative">
      <span className="pointer-events-none absolute inset-y-0 left-3.5 flex items-center text-ink-faint">₹</span>
      <Input {...fieldAria(id, error, hasHint)} inputMode="decimal" placeholder="0" className="pl-8" value={value} onChange={onChange} />
    </div>
  );
}

/** Maps the API's "property.pincode" / "terms.monthlyRentPaise" field errors onto form keys. */
export function serverFieldErrors(errors: Record<string, string> | undefined): { property: Errors; terms: Errors } {
  const property: Errors = {};
  const terms: Errors = {};
  const termKey: Record<string, string> = {
    monthlyRentPaise: "rent",
    securityDepositPaise: "deposit",
    endDateAfterStart: "endDate",
  };
  for (const [path, message] of Object.entries(errors ?? {})) {
    const [group, field] = path.includes(".") ? path.split(".") : ["", path];
    if (group === "property") property[field] = message;
    else if (group === "terms") terms[termKey[field] ?? field] = message;
    else if (termKey[field]) terms[termKey[field]] = message;
    else if (field in emptyProperty) property[field] = message;
  }
  return { property, terms };
}
