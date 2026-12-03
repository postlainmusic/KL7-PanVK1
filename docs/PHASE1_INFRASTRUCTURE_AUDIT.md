# Phase 1 Cloudflare & GitHub infrastructure inventory
Recorded 2026-12-03 (Vietnam) from read-only connected-account inspection. Not a deployment, backup or deletion.
## Confirmed existing Cloudflare resources
- Zone postlain.com active. Apex `postlain.com` CNAME points to `postlain.pages.dev` (legacy Pages project `postlain`), **not** the new site.
- `www.postlain.com` CNAME points to `cname.vercel-dns.com`; verify ownership and intended redirect before change.
- Existing Pages projects: `postlain-official-website` (GitHub-connected, `postlain-official-website.pages.dev`, main branch, no apex domain attached); `postlain` (legacy apex); `chess-ue5`, `postlain-cv-portfolio`, `hidden-music-web`, `hidden-music`. Other existing products may depend on these.
- R2 bucket currently listed: `postlain-official-downloads`. Listing does not establish an uploaded release or configured distribution domain.
- Worker scripts: `chess-ue5-api`, `hidden-music-api`, `postlain-analyzer`, `postlain-api`, `postlain-cinema-api`, `postlain-continuum`, `postlain-diagnostics`, `postlain-lingua`, `postlain-runtime-catalog`, `us-state-selector-bot`. These are not declared unused solely from their names.
- Cloudflare Email Routing reports enabled/ready; MX and related TXT records exist. This does **not** prove a full sending/receiving mailbox.
- Current `launcher.postlain.com` was absent from the DNS record snapshot. No official launcher custom hostname is claimed ready.
## Confirmed GitHub resources
- `postlainmusic/postlain_launcher` private main: native libraries, Android developer APK workflow, opt-in debug prerelease. No validated production-signed Stable, live POSTLAIN ID or tested Android/Windows commercial release.
- `postlainmusic/postlain_official_website` public main: independent source output `dist/main` and `dist/launcher` through Node 22 build script, shared release selector/Pages Functions, test sources. Deployments are NOT automatically verified by source commits.
- Silver P asset Git blob SHA matches between original Launcher appicon and website `assets/brand-p.png`, verified exact: `50bc3bfec6f95f488f09a4ec8bd0f11911fc681f`.
## Non-destructive migration sequence
1. Export/secure the current zone DNS, Pages settings/build history, Worker bindings/secrets *references* (never values in Git), email routing rules, R2 bucket list/lifecycle/object hashes. Test a backup restore.
2. Build `node scripts/build.mjs main` (output `dist/main`) in `postlain-official-website` and validate project preview. Build `node scripts/build.mjs launcher` (output `dist/launcher`) into a separately connected Pages project. Shared Pages Function `/api/releases` must work on both site domains; no fake stable.
3. Run HTTPS, DNS, accessibility, mobile layout, release checksum, API cache, CSP, download route and rollback smoke tests against both previews.
4. Migrate apex from legacy `postlain` to verified new official site via carefully staged custom-domain/DNS change. Add `launcher.postlain.com` only after its Pages build is verified. Keep known-good prior deployment/rollback path.
5. Restore/replace business mailbox and transactional provider with SPF/DKIM/DMARC and test send/receive before removing any existing MX/routing.
6. R2 immutable upload requires actual signed/verified artifacts, checksum and authorized upload credentials with least privilege. Retention planner is dry-run only; 12 versions per platform and 2 stable protected when present.
7. Only after documented owner confirmation of exact deletion scope, remove obsolete Pages/Workers/R2/DNS without breaking existing mail or third-party services. Domain registration/delegation must always be preserved.
## Blockers and reserved approvals
- No Cloudflare deletion/production domain switch performed in this task, as backup/export/restore and exact destructive scope are not verified.
- No Cloudflare Pages projects created or changed by this GitHub-only implementation. No deployment is confirmed.
- No production signature key or stable promotion approval, real POSTLAIN ID provider, billing/charity processing, Windows device validation, or mail provider migration is confirmed.
- This inventory is a private operational document, not a basis to publish internal app endpoints or keys.

## Phase 1 staging changes after initial inventory
- Cloudflare Pages project `postlain-official-website` build config updated to `node scripts/build.mjs main` -> `dist/main`; deployment of GitHub commit `d450deda27158695bd561a6a7cdd2df58e41a012` passed build/deploy.
- New GitHub-connected Pages project `postlain-launcher-web` created with `node scripts/build.mjs launcher` -> `dist/launcher`; same commit passed build/deploy.
- Added Pages custom-domain registration `launcher.postlain.com` and new proxied CNAME pointing to `postlain-launcher-web.pages.dev`, Cloudflare domain validation observed `pending`; TLS/HTTP smoke test not yet confirmed.
- Apex `postlain.com` continues using the old portfolio Pages project; no existing Workers/Pages, R2 objects, MX, email routing or other records were deleted.
- Android APK workflow run 47097597240 succeeded on code commit `e5a4e97e951fce85831e93ec4e9d35b3dec2b34a`, with native policy test, three release-policy tests, APK build and uploaded artifact. Final repo head includes later documentation only.

## Later verified infrastructure changes (2026-12-03)
- Removed `postlain.com` custom-domain attachment from the legacy `postlain` Pages project; attached it to `postlain-official-website`, switched apex CNAME from `postlain.pages.dev` to `postlain-official-website.pages.dev`, then observed **active** Pages domain verification and validation. Old Pages project was not deleted by the domain move.
- `launcher.postlain.com` observed active (verification and certificate), target `postlain-launcher-web.pages.dev`.
- Added public R2 custom hostname `downloads.postlain.com` to existing `postlain-official-downloads` bucket, TLS was pending at registration; check live status before claiming downloads work.
- The launcher GitHub repository remains private. Public web cannot fetch its Releases API anonymously. Website now uses a bound R2 metadata pointer rather than inaccessible private GitHub API. Both Pages projects configured with `POSTLAIN_RELEASES` production R2 binding; Pages build commands include Node tests.
- Existing Android workflow changed for automatic, checksum-verified developer R2 upload with GitHub OIDC and no Cloudflare credential. CI publish success and live public GET must be verified separately before claiming available APK. No stable signing, phone provider, production ID, customer billing or deletion of unrelated services was performed.
