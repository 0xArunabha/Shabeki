# Shabeki UI Copy & Naming Glossary

Any word or pattern shown to users that breaks this glossary or uses a banned term is a bug. Internal code names (`CrateScreen`, `PlatterScreen`, `DostoyScreens`, `LogbookScreen`, etc.) stay unchanged; only user-visible strings follow these rules.

## 1. Canonical Names (One Word per Thing)

Keep **Listening room**, **Reading room**, **Hot**, **Library**, **Home**, **Search**, and **Shabeki**. Use these exact names everywhere a user can see them:

| Use this | Never show to users |
|---|---|
| **Saved**, **Saved hi-res**, **Saved from YouTube Music** | Crate, Hi-Res Crate, YT Music Crate, Pressings |
| **Save** / **Remove from saved** | Save to Crate / Save to crate / Remove from Crate |
| **On this phone**, **Hi-res albums** | Local Pressings, Open Hi-Res Pressings, Device Storage |
| **Songs**, **Recently played** | Cuts, Cut, Recent Cuts |
| **Now playing** | Platter, Ready on Platter, Tonearm |
| **Cover** | Sleeve, Album Sleeve |
| **History** | Logbook, Listening History |
| **Monthly summary** | Monthly Ledger, Wave Ledger, Ledger |
| **Profile card** / **Save card** | Listener Pass, Listener Press Pass, Stamp and save |
| **Reading room** | Dostoy, Dostoy Reading Desk |
| **Warm tube** | Kissa Warm Tube, Kissa |
| **Vinyl crackle** | Vinyl Presence, Surface Dust |
| **Auto**, **Orbit**, **Split**, **Waves**, **Pebbles**, **Sunset**, **Reels**, **Mosaic** | Auto Pressing, Bauhaus Orbit, Blue Note Split, Wave Ledger, Kiln Pebbles, Tokyo Obi Sun, Studio Reel, Contact Sheet |
| **Play in halves** | Side A & B, Flipping record |
| **Reading room**, **Home**, **Search**, **Library** | Explore, Bookshelf (as a top-level room name) |
| **Sources**, **Backup**, **Sound**, **Downloads and storage** | Catalogs & Servers, Backups, Sound Desk / Acoustics |
| **Hot for you**, **Free classics**, **Made for you** | Your own hot, Open-Source Classics, Quick picks (if paired with "Tailored mix") |

## 2. Writing Rules (All User Copy)

1. **Sentence case everywhere.** Use capitals only for tiny 1–2 word section labels (at most 3 per screen).
2. **Short plain sentences.** Aim for one short sentence of about 12 words or fewer saying what happened or what to do next.
3. **Punctuation.** No em dashes (`—`), no `->` or `→` arrows, no three typed dots (`...`). Use a full stop (`.`) or the single ellipsis character (`…`).
4. **No internal explanations or jargon.** Move technical details (quotas, formats, sample rates, signal paths) behind a **Learn more** toggle or keep them on the **Advanced** sound section.
5. **Helpful errors.** State what happened and what to do next in plain words; no metaphors or jokes.

## 3. Labels & Statuses

1. **Section headings.** Capitals allowed only on 1–2 word section labels, at most 3 per screen.
2. **Statuses.** Short phrase in sentence case with no dots (`·`): e.g. `Direct USB is on. Sound effects are off.`, `Off while direct USB is on`, `Waiting for your USB DAC`, `On for this audiobook`, `Off`.
3. **Middle dots (`·`).** Allowed only to split a title from its source; put the source on its own grey line instead whenever possible. Never chain multiple facts with dots in a status or subtitle line.
4. **Units (`kHz`, `dBTP`, `Hz`, bitrate, bit-depth).** Show only on the Sound Advanced controls, never on Home, Search, Library, Now playing, mini-player, Settings overview, or Lyrics/Notes.
