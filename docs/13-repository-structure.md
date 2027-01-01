# ROOT//TO//REAL — Repository Structure

**Version:** 0.1 (Phase 0 draft). The tree shows the target layout at v1.0. Folders appear as their phase begins.

```text
root-to-real/                       (repository name: decision D11)
├── README.md                       what it is, screenshots, install, privacy statement, status
├── LICENSE                         app license (decision D6)
├── CHANGELOG.md                    Keep a Changelog format; per release + known limitations
├── CONTRIBUTING.md                 code, roadmaps, translations; DCO sign-off; review rules
├── CODE_OF_CONDUCT.md
├── SECURITY.md                     how to report vulnerabilities privately
├── PRIVACY.md                      plain-language privacy statement (matches the implementation)
│
├── docs/
│   ├── 00-architecture-review.md   start here: analysis, risks, missing requirements, decisions
│   ├── 01-prd.md … 13-repository-structure.md
│   ├── adr/                        architecture decision records (one file per decision, from Phase 1)
│   ├── spikes/                     spike reports (e.g. F*CK//DISTRACTIONS feasibility)
│   ├── testing/device-matrix.md    recorded device test results
│   └── user/                       user guide: importing, activation, F*CK//DISTRACTIONS setup per OEM, export/restore
│
├── spec/                           RTR: independent of the app; may be implemented by others
│   ├── RTR-SPEC.md
│   ├── VALIDATION.md
│   ├── COMPATIBILITY.md
│   ├── LICENSE                     spec + schema license (decision D6, proposed CC0 / MIT)
│   ├── schema/rtr-1.0.schema.json
│   ├── examples/                   minimal + feature-rich non-cyber examples
│   ├── prompts/generate-roadmap.md
│   └── conformance/                valid/ invalid/ manifest.json   (Phase 2)
│
├── roadmaps/                       community roadmaps (each validated in CI)
│   ├── README.md                   how to submit; content license rules
│   └── <roadmap-id>/
│       ├── roadmap.rtr.json (+ parts)
│       ├── README.md               who it's for, sources, author
│       └── LICENSE                 content license (e.g. CC-BY-SA-4.0)
│
├── app/                            Android application module
├── core/  model/ common/ database/ datastore/ designsystem/ ui/ testing/
├── engine/  rtr/ schedule/ quiz/ scoring/
├── domain/
├── data/
├── feature/  today/ recite/ championship/ roadmap/ progress/ focus/ journal/ settings/ onboarding/
├── platform/  notifications/ widget/ blocking/
├── tools/  rtr-cli/
├── build-logic/                    Gradle convention plugins
├── gradle/  libs.versions.toml  verification-metadata.xml  wrapper/
├── fastlane/metadata/android/      store + F-Droid listing text and screenshots
│
└── .github/
    ├── workflows/  pr.yml  nightly.yml  release.yml  roadmaps.yml (validates roadmaps/ and spec/examples/)
    ├── ISSUE_TEMPLATE/
    │   ├── bug_report.yml          includes "diagnostic report" field, device/Android version
    │   ├── feature_request.yml
    │   ├── roadmap_import_problem.yml   asks for the RTR repair report (no personal data)
    │   └── config.yml
    ├── PULL_REQUEST_TEMPLATE.md    requirement ids, tests, docs, new-dependency justification
    └── dependabot.yml              Gradle + Actions updates, grouped, reviewed by hand
```

## Conventions

- **Branches:** `main` is always releasable. Feature branches are named `phase-N/<topic>`. Each phase ends with a tag `phase-N`.
- **Commits:** Conventional Commits (`feat(engine-schedule): carry-forward caps`), which drive the changelog.
- **ADRs:** every decision from the review packet (D1–D12) becomes an ADR when answered, plus any later architectural decision.
- **Community roadmaps:** submitted by pull request. CI runs `rtr-cli validate` and blocks merging on errors. Content must be the author's own work or properly licensed. Roadmaps reference resources, they don't copy them.
- **Generated artifacts** (Room schema JSON, baseline profiles) are committed. Build outputs never are.
- **Secrets:** keystores and `local.properties` are git-ignored. Release signing happens locally until CI secrets are set up deliberately (10 §4, build and supply chain).
