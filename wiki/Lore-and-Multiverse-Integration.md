# Lore and Multiverse Integration

> *RBIndustries: manufacturer of anything and everything.*
> *Est. Edinburgh · Headquartered in Marshintine · Founded by RedBaa & BlueBaa.*

RBIndustries (RBI) is a company that exists across every game its founders play. The RBI Archive is its
records office. This page explains the universe, and exactly where each piece of it shows up in the tool, so
the jokes never get in the way of the work.

**The tone**: dark-humour corporate on the surface (memos, valuations, a dealer who "always delivers,
eventually"), warm and cozy underneath (two sheep who built a company so they'd have somewhere to put their
things).

## The cast (`--owner`)

| Baa | Role | In the tool |
|---|---|---|
| **RedBaa** | Co-founder and CEO (Maddie) | The default owner of the company's own work. Signs the status memo. |
| **BlueBaa** | Co-founder | RedBaa's partner, half of "the RBI board (two sheep)". |
| **GrayBaa** | RedBaa's evil doppelganger | Owner for forks, experiments that went wrong, and things you'd rather not claim. |
| **PurpleBaa** | BlueBaa's evil doppelganger | Same, for BlueBaa. |
| **GreenBaa** | The eco-friendly Baa, small guide and mascot | Good owner for docs, tutorials and onboarding. Shows up in friendly hints. |
| **PinkBaa** | Is just PinkBaa | PinkBaa. |
| **OW2** | Omnipotent black-market dealer between worlds | Runs Import/Export (`rbi crate`) and takes 13% of every valuation for "logistics". |

Each Baa has its own terminal colour in tables, taken from the character art.

## The worlds (`--world`): branch offices

| Branch | Game | What happens there |
|---|---|---|
| **Marshintine** (`marshintine`) | Minecraft | Headquarters and the company server. Surveying (`rbi seed`) works for this branch. |
| **Marshintine campaign** (`dnd`) | D&D 5e | The tabletop campaign set in Marshintine, guided by Lady A's Traveler's Handbook. |
| **Harborlight Loft** (`harborlight`) | VRChat | A cozy harbour world with BaaBoost, BaaBucks and sheep plushies. The world-building checks were written for it. |
| **RBIFarms** (`rbifarms`) | Stardew Valley | The farming branch. |
| **Tamriel trading company** (`tamriel`) | Skyrim and ESO | A trading group and band of merchants. |
| **Adventurers' guild and fishing co.** (`bg3`) | Baldur's Gate 3 | Questing for the guild, fishing for the company. |
| **Underground ore kingdom** (`corekeeper`) | Core Keeper | Where RBI mines its ore. |
| **Wasteland outpost** (`fallout76`) | Fallout 76 | Sent by OW2 to survive the wasteland together. |
| **R&D artifact expedition** (`lotro`) | Lord of the Rings Online | Hunting artifacts for R&D weapons research. |
| **House Marshintine** (`blackdesert`) | Black Desert | Family name Marshintine; the guild funds it. |
| **Lone travellers** (`aion2`) | Aion 2 | Two lone travellers in the realm. |
| **Head office** (`hq`) | Everything else | Tools, websites, infrastructure, paperwork. |

When you scan, the Classifier guesses a world from the words in each path (`udon`, `vrchat`, `cozy`, `.unity`
lean towards Harborlight; `datapack`, `.mcfunction`, `seed` towards Marshintine; anything else goes to head
office). Hand filing always wins.

## Departments (`--dept`)

| Department | Covers |
|---|---|
| R&D (`rnd`) | Experiments, prototypes and questionable decisions |
| Marshintine Surveying (`surveying`) | Seeds, maps and world generation |
| BaaBoost Production (`baaboost`) | Things people actually use |
| Web & Media (`web`) | Websites, styles, art and posters |
| Infrastructure (`infra`) | Servers, networks, kernels and firewalls |
| Quality Assurance (`qa`) | Tests |
| OW2 Import/Export (`import-export`) | Crates moving between worlds |
| The Archive (`archive`) | Kept for history, not in active use |

## The economy

- **BaaBucks (BB)**: the company currency. Every archived file is worth 5 BB plus a little for its size. They
  are entirely fictional, which is the only thing the board and OW2 agree on.
- **BaaBoost**: the energy drink (also stocked in Harborlight Loft's cocktail bar, in cans). The status memo
  reminds employees to drink it responsibly, and to drink water too.
- **OW2's cut**: 13%. Non-negotiable. Do not ask where it goes.

## Feature ↔ lore map

| Real feature | In-universe name |
|---|---|
| File index and filing | The Corporate Archive |
| Minecraft seed tools | Marshintine Surveying |
| Saved seeds | The Marshintine Seed Vault |
| VRChat / Unity checks | Harborlight Building Inspection |
| Verified zip transfer | OW2 Black-Market Import/Export |
| Valuation and summary | The Quarterly Status Report |
| `archive/` folder | The Basement |
| `datapacks/rbi-marshintine-seasons` | The Terrain Office's Marshintine Seasons |

If you'd rather have none of this: `--format csv` and `--format json` output is plain data, and every number in
the status report is a real count. The lore is the wrapping paper, not the gift.

## Visual identity

| Name | Hex | Used for |
|---|---|---|
| Espresso | `#241A17` | Backgrounds, badge labels |
| Cream | `#F3E6D3` | Text on dark |
| Amber | `#E0A458` | Headings, accents, highlights |
| RedBaa red | `#C8414B` | Warnings, RedBaa |
| BlueBaa teal | `#4FA3A8` | Success, links, BlueBaa |

Fonts on the dashboard and maps: **Bitter** for text, **Anton** for display (with safe fallbacks, nothing is
downloaded). Avoided on purpose: neon, cold greys.

The art lives in `docs/brand/`: the wordmark banner (`rbi-banner.png`), the round RB seal (`rbi-logo.png`),
the full cast lineup and the character badges.
