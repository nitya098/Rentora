# 17. Accessibility checked in the browser tests

Date: 2026-12-23

## Status

Accepted

## Context

Rentora is for landlords and tenants of any age and ability, often on a phone, and often at stressful
moments: a dispute about a deposit, an inspection done in a hurry. Until M12, accessibility was taken care of
by hand:
- labelled fields, real buttons and focus rings in the component library;
- radio groups for item conditions, alerts for errors.

Nothing measured it, and nothing stopped a regression.

## Decision

**axe-core in the browser tests.** e2e spec 11 audits the app against WCAG 2.2 A/AA and axe's best practices,
at desktop (1366 px) and phone (390 px) widths. It covers every main page, signed out and signed in, and the
states that only exist after interacting:
- form validation errors and an edited inspection item;
- the notification panel and the account menu;
- the account-deletion step, the terms gate and the admin panel.

Serious or critical findings fail the run. Moderate and minor ones are written to `e2e/.run/a11y-report.txt`
(currently empty). Overlays are audited on their own, since the page behind them is covered on purpose.

**Keyboard behaviour is tested, not just markup:**
- the first Tab reaches a skip link that moves focus to `<main>`;
- focus is visible;
- the account menu follows the ARIA menu-button pattern: focus moves into the menu, arrows, Home and End move
  between items, Escape returns focus to the button, Tab closes it.

Unit tests cover the same behaviour in components.

**Fixes made from the first audit:**
- Caption text failed contrast (4.1:1). The `ink-faint` token is now 4.8:1 or more on every surface and tint.
  The design tokens state their contrast, and the comment that claimed 4.5:1 was wrong.
- A skip link on every page. Each layout has exactly one `<main id="main-content">`, and the sign-in and
  verify pages have header and footer landmarks.
- On phones the account button showed only initials and had no name. It is now named "<name>, account menu",
  with the visible name first (WCAG 2.5.3, label in name).
- The notification bell claimed to open a menu. It is a disclosure (`aria-controls`, Escape returns focus), and
  unread dots have text.
- Wide tables scroll inside focusable, named regions, so keyboard users can scroll them.
- Two links used a colour that didn't exist in the theme.

## Consequences

- A component or colour change that breaks contrast, names or landmarks fails CI, with the element and rule in
  the log.
- Automated checks find roughly a third to a half of accessibility problems. Screen-reader walkthroughs
  (NVDA, VoiceOver, TalkBack) and zoom to 200% remain manual checks before a real launch, listed in the deploy
  smoke test.
- The audit adds about 90 seconds to the browser tests.
