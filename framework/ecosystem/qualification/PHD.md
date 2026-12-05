# Fail-closed release qualification

- `release_gate.py`: deterministic final gate requiring real external evidence files, hashes, commit SHA, run IDs, signed artifacts, native login/phone/entitlement provider proof and Android device qualification. Always refuses release when missing. SOURCE ONLY; not run during owner source-first phase. An evidence JSON is supplied after actual qualification, no synthetic example marked PASS.
