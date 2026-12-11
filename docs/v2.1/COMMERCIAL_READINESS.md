# Commercial distribution readiness (v2.1)

| Area | Status | Action before a commercial release |
|---|---|---|
| Nothing Glyph Matrix SDK | Licence reviewed in v2.0: **non-commercial use only without Nothing's written permission**; AAR not redistributable, so it is never committed (CI fetches it pinned + checksummed). | Obtain written permission from Nothing, or ship the `noglyph` flavour (the build already compiles without the AAR). |
| Fonts | Orbitron, Rajdhani, Doto are SIL OFL; serif/mono themes use Android system families. | Include OFL notices in an in-app "Licences" screen. |
| Brand assets | No Nothing assets, logos or fonts; "Monochrome dot" theme is generic. | Avoid "Nothing" in store listing/marketing except factual compatibility. |
| Signing | Dev builds signed with a CI dev key (secret or cache). | Create a release upload key, Play App Signing, never in the repo. |
| Permissions | All special accesses are user-initiated and revocable; no INTERNET. | Play declaration forms: QUERY_ALL_PACKAGES not used; PACKAGE_USAGE_STATS justification; notification listener justification. |
| Privacy | No analytics, no ads, no network, notifications in memory only, photos stay local. | Publish a privacy policy stating exactly this; Data safety form: "no data collected". |
| Accessibility | Content descriptions on tiles/panels; contrast enforced. | TalkBack pass on device; font-scale 200 % pass. |
| Store policy | Launcher category; no claims of system app locking or battery magic. | Review copy against Play's misleading-claims policy. |
| Repository | `main` still tracks a real `.env` (never opened by Crimson work). | Rotate whatever it contains and remove it from history before making the repo public. |
