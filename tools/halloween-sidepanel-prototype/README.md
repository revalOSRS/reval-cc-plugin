# Halloween sidepanel — throwaway design prototype

Five visual directions for the existing Reval RuneLite sidepanel. No production
Java, plugin settings, APIs, or real accounts are changed.

Run from the plugin repository:

```sh
python3 -m http.server 8796 --bind 127.0.0.1 --directory tools/halloween-sidepanel-prototype
```

Open <http://127.0.0.1:8796/?variant=all>. Choose A–E or use the arrow keys to
switch. The panel sections are clickable; all data is illustrative and all
actions stay in the prototype. Each sidepanel is 225 CSS pixels wide with an
illustrative RuneLite toolbar alongside it.

- **A: Jack-o’-Lantern** — a subtle skin over the current three-row navigation.
- **B: Morytania Mist** — graveyard banner and spectral points ledger.
- **C: Blood Moon** — gothic crest, icon navigation, and a character sheet.
- **D: Witch’s Grimoire** — parchment, book tabs, and inked lists.
- **E: Trick-or-Treat** — a pixel party with bigger navigation tiles.

`?variant=A&capture=panel` produces a clean single-concept presentation for
screenshots. The fixed switcher belongs only to this standalone prototype;
none of these files are included by the plugin build.

The layout and section names are based on `RevalPanel.java` and
`ProfilePanel.java`. The included RuneScape fonts and Reval crest come from
existing project assets. Illustrations are inline SVG. There are no remote
dependencies or network requests beyond loading the local static files.

Selected on 2026-10-16: **A, Jack-o’-Lantern**, for its familiar layout and
lightweight temporary Halloween appearance. The selected appearance is being
implemented in the native Swing panel, with Automatic (active during October), On, and Off
settings. The remaining variants are design references only.
