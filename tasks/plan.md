# Meena release preparation

Source: docs/meena-ui-fix-plan.md, docs/roadmap.md and the Living Metro review.

1. Finance: reject ambiguous notifications and duplicate events, protect encrypted storage and validate backup sections before writes. Preserve legacy records. Verify parser, storage, backup, budget and date tests.
2. Motion: bound page and list choreography and coordinate tile movement, including reduced motion. Verify debug builds, tests and repeat device checks.
3. Features: review existing briefing, alphabet jump, music, reader and privacy behavior against the proposed signature features before adding controls. Keep five hubs and no new permissions. Verify individual flows on demo.
4. QA: verify live and demo builds, both test suites, lint, device layouts, offline behavior and backup recovery. Update docs to match verified behavior.
5. Release: confirm destination, version and signing authority. Only after approval build and verify live APK/AAB, then follow the approved distribution track. Play account, testing and declarations are external gates.

Do not overwrite the installed launcher, alter keys, publish or change the toolchain as part of local QA. Track progress in todo.md.
