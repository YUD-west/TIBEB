## Description
Summarize what this pull request changes and why.

## Related Issue
Closes #

## Change Category
- [ ] Bug fix
- [ ] Documentation / README / Repository hygiene
- [ ] JavaFX UI improvement (preserving approved architecture)
- [ ] Service / Persistence / Test improvement

## Verification Checklist
- [ ] Ran `mvn test` / `mvn -o test` and all tests pass
- [ ] Confirmed UI actions run service work off the JavaFX Application Thread
- [ ] Verified no `.db`, `*-wal`, `*-shm`, `.env`, `google-oauth.properties`, or secrets are staged
- [ ] Ran `git diff --check` cleanly
- [ ] Confirmed `USER` vs `ADMIN` permissions remain intact
