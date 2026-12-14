# SMBSync 002 – UX prototype (throwaway)

Click-through prototype for feature `002-usability-enhancements` (FR-015a, constitution
workflow step 4). It shows the **UX flow and all states** of the new and changed screens; the
look is intentionally rough and does not match Material 3.

- Rendered with Google [A2UI](https://a2ui.org/) v1.0 (`@a2ui/lit`, basic catalog). Each screen
  is a set of A2UI messages built in `src/screens.ts`; `src/flow.ts` renders them and maps
  button actions to the next screen. No agent, backend or network access.
- Sample data only — no real hosts, credentials or files.
- Not part of the Gradle build; nothing in the app is generated from it.

## Run

```bash
cd prototype
npm install
npm run dev     # open the printed http://localhost:5173 URL
```

## Use

- **Left**: the three review flows (a)–(c) and a list of every screen/state — click to jump.
- **Middle**: the phone. Buttons and list items are clickable and move through the flow.
- **Right**: what the screen shows, which requirement it covers, and *demo actions* that
  simulate things the prototype cannot do (typing, waiting for the network, …).

Record the review in `specs/002-usability-enhancements/checklists/ui-prototype-review.md`.
