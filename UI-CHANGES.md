# TableTurn UI/UX redesign

Only the interface changed. Features, APIs and data are unchanged. Screenshots are in `ui-screenshots/`.

## Visual design

- **Theme:** warm ivory background, deep maroon for main actions, brushed gold for small accents.
- **Dark theme:** deep espresso background with gold.
- **Fonts:** Fraunces (an elegant serif) for restaurant names, headings and dish names; Archivo for body text.
- **Consistency:** the same look runs through all pages: customer menu, staff and kitchen, platform owner, QR poster, and the Swing desktop staff app.
- **Theme changes:** switching between light and dark fades smoothly instead of jumping.

## Interaction and animation (feedback for every action)

- **Add to cart:** the button turns into a + / − counter with a small pop. A dot flies into the cart, the cart bar bounces, and phones give a light vibration.
- **Dine-in / Parcel switch:** a highlight slides between the two options.
- **Menu opening:** the restaurant name fades in once, and the dish cards rise into place once.
- **Sheets:** the cart and login sheets spring up from the bottom.
- **Order tracking:** completed steps pop and the current step pulses. A green line fills up to the current step.
- **Kitchen board:** only a newly arrived ticket slides in. Existing tickets stay still when the board refreshes.
- **Reduced motion:** all motion turns off automatically when the device's "reduce motion" setting is on.

## HCI principles applied

| Principle | Where it is applied |
|---|---|
| Visibility of system status | Order progress line, cart bar always showing item count and total, size badges showing how many of each size are in the cart, loading skeletons, network-lost banner |
| User control and freedom | **Undo** button after removing an item from the cart; Close on every sheet |
| Consistency and standards | Light/dark switch moved from a floating bottom-right button into the **header of every page**, in the same place, next to the other account actions |
| Recognition rather than recall | One card per pizza with a size picker (Small/Medium/Large/XL) instead of four separate rows; the cart bar says "View cart" |
| Fitts's law (target size) | + / − buttons enlarged to 36px, category chips 40px high, small buttons at least 36px |
| Error prevention | Confirmation before placing an order and before staff cancel orders or delete items |
| Aesthetic and minimalist design | Calm palette, the printed menu image reduced to a tap-to-open card, the category bar pinned at the top while scrolling |
| Non-blocking feedback | On the staff page, messages appear at the bottom so they never cover the section tabs |
| Accessibility | Visible keyboard focus ring, ARIA labels and pressed states on toggles, reduced-motion support, readable contrast in both themes |

## Files changed

- Customer page: `web/style.css`, `web/menu-theme.css`, `web/global-theme.css`, `web/global-theme.js`, `web/index.html`
- Staff page: `web/staff.html`
- Platform owner page: `web/platform.html`
- QR poster: `web/menu-qr.html`
- Swing desktop staff app: `src/main/java/tableturn/StaffSwingApp.java`
- Browser tests: `tests/features.spec.js`, `tests/flow.spec.js` (colour values updated for the new palette)

## Tests

- JUnit: 71/71 pass.
- Playwright browser tests: 9/9 pass. Run them on a fresh, empty data folder; leftover feedback from an earlier run changes a count that one test checks.
