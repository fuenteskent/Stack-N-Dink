# Stack-N-Dink — algorithm prompt pack

Copy this `docs/algorithms/` folder into the existing repository. It contains implementation specifications, not application code. The WWLL reference is the exact supplied text; the adapter explains conflicts with M1 and QA ownership. Review proposed defaults before using each mode. Do not run all modes in parallel in the same working tree.

| Milestone | Specification | Suggested branch |
|---|---|---|
| M2 FIFO | M2_FIFO.md | feature/m2-fifo |
| M3 WWLL | M3_WWLL.md + WWLL_ORIGINAL_REFERENCE.md | feature/m3-wwll |
| M4 Winner Stays | M4_WINNER_STAYS.md | feature/m4-winner-stays |
| M5 Rotating Partners | M5_ROTATING_PARTNERS.md | feature/m5-rotating-partners |
| M6 Adaptive Skill-Based | [M6_ADAPTIVE_SKILL.md](M6_ADAPTIVE_SKILL.md) | feature/adaptive-skill-matchmaking |
| M7 Fixed Partners | M7_FIXED_PARTNERS.md | feature/m7-fixed-partners |
| M8 Tournament | M8_TOURNAMENT.md | feature/m8-tournament |

Before starting M2, save and review the completed M1 development baseline. If QA is still pending, branch from the agreed M1 development commit, not an outdated main. For each following mode, use the latest agreed integration baseline containing required prior work. Keep feature branches, don't bypass PR/QA or merge without authorization. If specs are not yet in the base, copy the folder into the selected workspace and coordinate a documentation-only commit. The prompt pack itself does not configure Codex or permissions.

## Launcher (paste into a new Codex sidebar session on the approved branch)

`/goal Complete only [MODE] as defined in docs/algorithms/[SPEC_FILE]. Read docs/algorithms/00_SHARED_RULES.md and AGENTS.md first; use the repository skills. For WWLL read the entire WWLL_ORIGINAL_REFERENCE.md as well. Follow the current mode specification and its explicit precedence rules. Implement, compile, debug, run existing tests and developer checks, record actual errors/fixes and progress, and produce the developer/QA handoff. Do not author formal JUnit tests or edit QA-owned configuration without coordination. Do not commit, push, merge or implement another mode. Stop when this mode's development objectives are satisfied or a genuine blocker prevents further work. Report unverified requirements separately.`

If Goal mode isn't present, use the same text without `/goal`. Each mode is one goal. Do not start a second goal on the same working tree while the first is modifying files.

## Decisions to review
FIFO admits players in waiting order and shuffles the four returnees. M6 preserves FIFO admission, then groups and pairs eligible players using private estimates. Winner Stays rematches when only the same pair is available, with the optional cap off by default. Generated scheduling measures streaks in rounds and uses a round barrier. Checkpoint numbers derive from actual appearances, and strict no-repeat, two-play, and two-rest constraints remain in force. Fixed-team cycles allow rematches only after exhausting unique pairings for the roster. Tournament initial format is single elimination with byes. The WWLL adapter identifies source and M1 conflicts around Start Game, active match protection, manual placement, persistence, and formal tests.
