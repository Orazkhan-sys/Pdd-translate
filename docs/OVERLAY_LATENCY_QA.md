# PDD Translator — Overlay latency experiment

## Reported behavior

On Honor, after a small scroll or navigation, translations appear roughly one second later. This was reported after stage 3 build #63 and **does not indicate a confirmed app crash or OS fault**. One-second latency is explainable with the current safeguards but too noticeable for a commercial product.

## Relevant current timings

| Mechanism | Previous | Candidate |
| --- | --- | --- |
| Scroll idle before scan | 240 ms | 140 ms |
| Content changes debounce | 210 ms | 150 ms |
| Window navigation debounce | 280 ms | 190 ms |
| Max rolling debounce | 750 ms | 520 ms |
| New-scene stability confirmation | 220 ms | 160 ms |
| ML Kit repaint coalescing | 65 ms | 40 ms |
| Screenshot style rate limit | 600 ms | 600 ms (unchanged for Android safety) |

These are **code-level waits**, not measured end-to-end latency. They can overlap. ML Kit translation is asynchronous and may take longer for uncached text. Screenshot style detection may dominate if the default "Оформление как в оригинале" option is on, because painting waits for style samples. Android may rate-limit screenshots with `ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT`, so we deliberately did not lower that interval yet.

## What's changed

- Faster debounce and scene confirmation while still checking two stable snapshots for a new scene.
- The existing pure `SceneGuard` is still used; no unconditional trust after scrolling.
- Diagnostic timing tool `OverlayLatencyTracker`: records **only elapsed milliseconds** from last reported scroll/window switch to first actual visible overlay. No strings, names, addresses, screenshots, logs of app pages or user identifiers are saved by this tool.
- A new text line in Diagnostics shows `Первая плашка после «прокрутка»: ... мс` or the same for a page opening.
- Six JVM tests for the tracker, preserving the former regression suite.

## Device acceptance protocol (mandatory before merging)

- [ ] Compare 10 **short** scrolls on the same product page in old build #63 and experimental build with the same settings. Record median if possible.
- [ ] Compare 10 **new page opens**. Check there are never old-page translations.
- [ ] Repeat scrolling with `Оформление как в оригинале` **on and off**. If disabling speeds the app up significantly, the screenshot sampling step is the bottleneck.
- [ ] Run 20 fast tab / product transitions and check no mixed labels, duplicate plates or flicker.
- [ ] Confirm click/touch region at rightmost ellipsis and ordinary scrolling.
- [ ] Check Diagnostics after the actions; record only the displayed timings (no screenshots of order, account or address content).
- [ ] Check that translations appear correctly after screen rotation, permission revocation, re-enabling Accessibility.
- [ ] Inspect logs for screenshot-rate-limit or capture failures if any, **without collecting personal screen data**.

## Limitations

- Target user experience: faster perception; no guaranteed latency until measured on the physical device.
- App still does not use OCR.
- New Chinese descriptions and reviews may be delayed by on-device ML Kit inference, irrespective of debounce.
- Screenshot throttling can still take up to the existing 600 ms interval, plus capture time.
- Changes are experimental, not approved for release or publication until CI and device checks pass.
