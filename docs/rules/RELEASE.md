# POSTLAIN RELEASE

Engineering Standard 2.0 — mandatory within scope.

Keep one branch and existing two workflows. Check current head before atomic fast-forward commit; reconcile concurrent changes. Preserve last known good artifact and rollback instructions. Revert regressions with a new commit, never rewrite history. Publish only after applicable automated gates pass; production signing and device acceptance remain mandatory for stable release.
