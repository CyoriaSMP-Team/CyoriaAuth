# CyoriaAuth (GPL-3.0)

Unified account/authentication plugin for Minecraft servers using **AuthMe** and linked to the central Cyoria account platform at **https://account.cyoriasmp.com**.

This project is a clean, GPL-3.0 extraction of the authentication parts that were previously embedded in proprietary CyoriaCore, combined with the authentication ideas proven by FastLoginPlus.

## Components

- **AuthMeFIX + AuthMeUI** — extracted from CyoriaCore and decoupled from the CyoriaCore plugin lifecycle (GPL-3.0).
- **Launcher SSO (`/device`)** — RFC 8628-style device flow through `account.cyoriasmp.com`; on approval AuthMe performs `forceLogin` only after the central account/enrollment check succeeds.
- **Verify bridge (`/verify <6-digit-code>`)** — claims a Discord verification code through the central game API and links the Discord identity through AuthMe/account backend.
- **Central game API client** — fail-closed HTTPS client with per-server credentials (`X-Cyoria-Game-Server` / `X-Cyoria-Game-Key`).
- **Premium/enrollment policy (FastLoginPlus-derived idea)** — premium identity alone never auto-registers. Verified premium/Bedrock auto-login is only allowed after explicit central enrollment and account linking. Offline players always use password login.
- **AuthMe** is a separate GPL-3.0 dependency (install `AuthMe` 6.x Folia/Paper jar alongside this plugin). No AuthMe classes are bundled.

## Install

1. Install **AuthMe** (6.0.1+ compatible Folia/Paper build) and this plugin.
2. Set `account.server-id` and `account.server-key` in `plugins/CyoriaAuth/config.yml` (or env `CYORIA_GAME_SERVER_ID` / `CYORIA_GAME_SERVER_KEY`). Server keys are provisioned in the account backend `GAME_SERVER_KEYS` setting.
3. Keep `account.base-url: https://account.cyoriasmp.com`.
4. Optional: FastLoginPlus (MIT) for Mojang session verification on offline-mode proxies; CyoriaAuth enforces central enrollment and ownership linking before any passwordless auto-login.

## Security model

- `autoRegister` is forbidden: verified Java Premium and Bedrock identities must explicitly enroll/register first.
- A failed/unreachable central account API is **fail-closed** and keeps the player locked.
- No player data/UUID merging is performed automatically; collisions require the central account flow.
- AuthMe remains the local password authority for legacy operation; central game APIs govern enrollment, linking, Launcher SSO and verification.

## Build

CI builds on GitHub Actions with Maven (`mvn -B package`). Locally do not build on the production VPS.

## License

Original CyoriaSMP Team portions are licensed under **GNU GPL-3.0** (see `LICENSE`). AuthMeReloaded-derived integration interfaces and AuthMe itself remain under GPL-3.0. FastLoginPlus-derived code preserves its MIT copyright notices where applicable; combined distribution is GPL-3.0.
