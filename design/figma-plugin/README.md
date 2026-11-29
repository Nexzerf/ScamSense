# ScamSense – Figma file + finishing plugin

Design file (UI, components, prototype): https://www.figma.com/design/Gvz0rSqskBiyejnTgk2W2X

- **📱 App screens** – 17 screens (411×891 dp) built from the components, with prototype
  interactions and 4 flows (open app → check message, transfer check, call-guard setup,
  scam-call alert). Present ▶ and pick a flow.
- **🧩 Components** – icons (Material Rounded), logo, Button, IconButton, AppBar, ListRow,
  Chip, RiskBadge, Switch, TabBar, CheckRow, ChoiceTile, Gauge, ScoreRing, HistoryItem,
  TextField, StopCallout, StepProgress. Switch / Chip / ChoiceTile toggle when clicked.
- **🎨 Foundations** – colour variables and text styles from `ui/theme` (IBM Plex Sans Thai).

## Run the finishing plugin (one time)

The Figma Starter plan limited how many automated edits could be made, so a few last
touches are packaged as this plugin:

1. Open the file in the **Figma desktop app**.
2. Menu → Plugins → Development → **Import plugin from manifest…** → pick
   `design/figma-plugin/manifest.json`.
3. Menu → Plugins → Development → **ScamSense – Finish design file**.

It colours the History filter dots, fixes two text wraps, lays out the Components
sections, adds row titles on the Screens page and builds the Foundations page. Safe to run
again; it skips what is already done.
