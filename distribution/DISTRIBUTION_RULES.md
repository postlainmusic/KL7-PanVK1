# Distribution component rules
- Emit release metadata only from actual verified package bytes, never fabricate signatures, tests or source provenance.
- Preview is debug-signed and NOT stable. Stable promotions require owner approval, production signing, OS checks and device validation.
- Retention planner is dry-run only, protects two known-good stable versions when present and caps candidates at twelve per platform. Never call destructive R2 APIs without backup and owner-approved scope.
- Keep original assets, existing Android-only workflow and no GPU research in APK.
