# dstrader (origin `jdtogni78/dstrader`) — full git-history secret/PII audit

**Date:** 2026-05-27 · **Status:** AUDIT COMPLETE; **no live secrets in history.**
Residual exposure is PII-shaped (paper-account usernames, owner short-name in
`/Users/dtogni/` paths, one RFC1918 example IP) plus an 11 MB stale-build
`DSTrader.jar` blob. Repo is **PRIVATE** at audit time; go-public flip (#1) is
the trigger for the residual to matter. Owner-gated decision between
"skip rewrite" and "light surgical scrub" follows in §4–§5.

Same lens as the FamilyFund `HISTORY-AUDIT-66.md` and the 2026-05-25
`dstrader-docker/docs/security/HISTORY-AUDIT.md`: this scans the **entire
commit history across every ref** (`--all`, 132 commits scanned by gitleaks
across `main` + `master`), not just the working tree.

> No secret values are stored in this file (evidence is counts + masked
> identifiers + commit SHAs). The full per-line cross-check output and any
> real-value replace rules (if §4 path (a) is taken) live off-repo at
> `~/dev/_repo-backups/2026-05-27-dstrader-prepurge/`.

---

## 1. Verdict

**History contains no credentials, no private keys, no API tokens, no
plaintext passwords, no committed databases, no AWS keys.** gitleaks
(`v8.21.2`, default ruleset, `--log-opts="--all"`) scanned 132 commits and
reported **0 findings**.

The pre-prod scrubs already merged (#2 `/Users/dtogni` + prod-host IP, #3
TestUtils.java IB usernames + same-pw note, #4 `DSTrader.jar` removal) cleaned
the **working tree** but the older blobs remain reachable through normal
history walks. Compared with the sibling `dstrader-docker` audit (committed
GPG private keys + raw MariaDB datadir + multiple real account IDs + plaintext
DB passwords), this repo is in a **substantially better starting state** — no
items rise above MEDIUM, nothing requires secret rotation.

**Recommendation: light surgical `git filter-repo` pass before the go-public
flip (#1), driven by go-public hygiene rather than incident response.**
Skipping the rewrite is also defensible — the items are paper-trading
artefacts and a Mac short-username. Owner picks (§5).

History rewrite remains **destructive and owner-gated**. An agent must NOT run
`filter-repo` against live origin or `push --force` without owner go-ahead.

## 2. Findings (all confirmed in history; "lines" = `git grep` line-hits across all refs)

| # | Sev | Item | Where | Notes |
|---|---|---|---|---|
| 1 | **MED** | **IB paper-account usernames + password-reuse hint** in `TestUtils.java` comments | history-only (scrubbed in HEAD by **#3** `f79c49a`) | 158 lines mention `dtogni295` / `nokolx666` / `famfun101` / `famfun102` / `dstrader-p2`; 79 of those lines also carry `// nokolx666/famfun102 - same pw as famfun101`. Introduced `182dbfe` "Multiple account support". Paper-trading accounts (no real money), but the password-reuse comment is the kind of thing a public-archive scrape would call out. |
| 2 | LOW | Real-looking IB **paper** account ID `DU3740547` | history-only (HEAD uses `DU0000001` placeholder via **#3**) | 4 lines, all in `familyfund.account_list=DU0000001,DU3740547`-shaped config. Introduced `182dbfe`, edited `319375d`. Paper account — no live cash at risk. |
| 3 | LOW | Owner Mac short-username in `/Users/dtogni/...` paths | history-only (scrubbed in HEAD by **#2** `97ec1d8`) | 434 lines across many old commits (test fixtures, `pom.xml` `<ib.path>`, scripts, README snippets). Not a credential; PII-shaped only. The variants `/Users/jdtogni` and `/Users/claudio1` are **0 hits** anywhere in history. |
| 4 | LOW | RFC1918 example IP `10.0.0.10` | history-only (scrubbed in HEAD by **#2**) | 34 lines, all in a single doc commit (`f1d2b5f` "Trading Calendar API setup") presented as a placeholder for "your production server". Not routable. `192.168.x` and `172.16-31.x` are **0 hits**. |
| 5 | LOW (bloat) | `DSTrader.jar` blob | history-only (removed from HEAD by **#4** `850e5c2`) | Single blob `6a91630…` weighing **11.6 MB**; dominates the **11 MB** pack (`objects/pack/pack-63e9b06b….pack`). Not a secret — stale build artefact. Re-clones download it forever unless rewritten. |
| 6 | INFO | Abandoned `master` branch | `refs/heads/master` (2 commits, diverged from `main`) | `9e10f87` "Initial Commit" + `05d4de4` "Project files" — the GitHub-default stub. Independent of `main` (no merge base). Scanned by gitleaks under `--all` and contributed no findings. Will become publicly visible on the go-public flip; consider deleting on origin during the cutover. |

**Clean / non-issues** (each verified `0 hits` across `--all`):

- gitleaks `--all` (default ruleset): **0 findings** across 132 commits.
- Owner email `jdtogni[*]@gmail.com`: **0**.
- Real IB account ID formats `U[0-9]{7}` / `DU[0-9]{7}` excluding placeholders
  (`U000000[0-9]` / `DU000000[0-9]`): **0** (apart from `DU3740547` flagged
  above) — `U5843610` / `U14940669` etc. that the dstrader-docker audit
  surfaced are **absent here**.
- `192.168.*` IPs: **0**.
- Keywords `finex`, `spirit`: **0**.
- Private SSH/RSA/GPG key blocks: **0** (gitleaks would have caught these).
- AWS / GCP / Azure / Slack / Stripe / GitHub-token signatures: **0** (gitleaks).
- `/Users/jdtogni/...` and `/Users/claudio1/...` paths: **0**.

## 3. Drafted scrub recipe (NOT yet run; only relevant if §4 path (a) is chosen)

**Part A — path purge** via
`git filter-repo --invert-paths --paths-from-file docs/security/history-purge-paths.txt`:

- `DSTrader.jar` (Finding #5 — bloat only; drops `.git` from ~11 MB → ~150 KB)

**Part B — `--replace-text`** (rules off-repo at
`~/dev/_repo-backups/2026-05-27-dstrader-prepurge/dstrader-replace-rules.SECRET.txt`,
created only if path (a) is taken; line-anchored so no false positives):

- Real paper-account ID: `DU3740547` → `DU0000003` (extend the existing
  `DU0000001-2` placeholder convention from **#3** by one slot)
- TestUtils.java comment usernames:
  `dtogni295` → `paperuser1`,
  `nokolx666` → `paperuser2`,
  `famfun10[12]` → `ffuser1` / `ffuser2`,
  `dstrader-p2` → `paperuser2-alt`
- Password-reuse comment line:
  `// nokolx666/famfun102 - same pw as famfun101` → `// (paper accounts; see SECRETS.md)`
  *(literal-line rule; placeholder replacement after the username substitutions above)*
- `/Users/dtogni/` → `~/` (mirrors the #2 working-tree scrub)
- `10.0.0.10` → `<prod-host>` (mirrors the #2 working-tree scrub for the
  prod-host IP)

**Expected post-rewrite metrics** (will be re-validated on a mirror dry-run
before any force-push, identical pattern to dstrader-docker §3):

| metric | before | after (target) | residual |
|---|---:|---:|---|
| gitleaks `--all` findings | **0** | **0** | — |
| paper-account usernames (5 names) | 158 | **0** | placeholders present |
| `same pw` hint lines | 79 | **0** | replaced with neutral comment |
| `DU3740547` lines | 4 | **0** | `DU0000003` placeholder present |
| `/Users/dtogni/` lines | 434 | **0** | `~/` present |
| `10.0.0.10` lines | 34 | **0** | `<prod-host>` placeholder present |
| `DSTrader.jar` blob | 1 (11.6 MB) | **0** | — |
| `.git` pack size | ~11 MB | **~0.15 MB** | — |

## 4. Three roads, in increasing destructiveness

The same fork the dstrader-docker audit closes with, narrowed to this repo's
much-lower exposure:

**(skip)** Live with the residual once `jdtogni78/dstrader` flips public. The
items are paper-account usernames + Mac short-username + an RFC1918 example
IP — **no credentials, no real-money account IDs**. Cheapest, zero risk to
collaborators, zero `git pull --rebase` churn for the active worktrees
(`.claude/worktrees/*`, the parallel `#14`/`#15` agents). Downside: paper-account
usernames + the "same pw" comment become permanently public-archive once the
repo flips and gets forked/cloned; the 11.6 MB JAR remains on every clone.

**(a) Light surgical `git filter-repo` rewrite + force-push to origin.** ~6
replace rules + 1 path purge per §3. Reviewable, validated on a mirror first.
Coordinates with the **3+ active worktrees** under `.claude/worktrees/`
(this one + `#14` + `#15`) — each needs a `git fetch --all && git reset --hard
origin/<branch>` (or re-clone) after the push, and any open PRs need to be
re-targeted/re-merged. Mirrors the FF #66 + dstrader-docker §4 playbook.

**(b) Fresh-repo swap** — ticket **#16** (HUMAN-ONLY). Overkill for this
exposure level; reserve for the dstrader-docker repo whose §1 verdict was
"history is NOT clean". **Not recommended for dstrader.**

## 5. Decisions (owner)

- [ ] Confirm interpretation of paper-account exposure: usernames + same-pw
      comment on **paper-trading** sandbox accounts. If those accounts have
      ever shared a password with anything live, treat as MED rotation; if
      strictly sandbox, the embarrassment is the only cost.
- [ ] Choose path: **(skip)** · **(a) light scrub** · ~~(b) swap (#16)~~.
- [ ] If (a): confirm placeholder convention (`paperuser1/2`, `ffuser1/2`,
      `DU0000003`) and whether the `/Users/dtogni/ → ~/` and
      `10.0.0.10 → <prod-host>` rewrites are wanted in history (they're
      already done in HEAD).
- [ ] If (a): confirm coordination plan for the 3 active worktrees + 2 sibling
      agents (`#14`, `#15`) before the force-push.

## 6. If path (a) is chosen — what comes next (gated)

- [ ] Generate the off-repo replace-rules file (no `history-purge-paths.txt` is
      needed — the single jar path is short enough to pass as `--path`).
- [ ] Re-`git clone --mirror` the live origin into a *new*
      `~/dev/_repo-backups/<date>-dstrader-rewrite-dryrun/` (don't reuse the
      audit mirror).
- [ ] `git filter-repo --replace-text … --invert-paths --path DSTrader.jar`
      against the new mirror.
- [ ] Re-run §3's metric table against the rewritten mirror; all targets must
      hit **0**.
- [ ] Re-run gitleaks `--all` against the rewritten mirror; must remain **0**.
- [ ] Owner go-ahead → fresh second mirror clone, repeat the rewrite, then
      `git push --force --mirror` to origin; immediately retarget the active
      worktrees and any open PRs.
- [ ] Delete `refs/heads/master` on origin during cutover (Finding #6).

### Runnable dry-run (copy-pasteable; touches a throwaway mirror only)

Everything below is **safe** — it operates on a fresh local mirror, never
touches `origin`, and produces no force-push. Validate the residual-count
table at the end before doing the real cutover from a *second* mirror.

```bash
# 0. Prereqs (one-time):
#    brew install git-filter-repo   # or pipx install git-filter-repo
#    gitleaks already installed per the audit (see "Reproducing this audit").

# 1. Fresh mirror clone. Do NOT reuse the audit mirror; do NOT touch origin.
DATE=$(date +%Y-%m-%d)
DRYRUN_MIRROR=~/dev/_repo-backups/${DATE}-dstrader-rewrite-dryrun
git clone --mirror https://github.com/jdtogni78/dstrader.git "$DRYRUN_MIRROR"

# 2. Write the replace-text rules. ORDER MATTERS — the multi-token "same pw"
#    phrases must come BEFORE the single-token username rules, so the comment
#    lines are neutralised before the usernames inside them get substituted
#    (otherwise the multi-token rule no longer matches the post-substitution
#    text). Default rule syntax is OLD==>NEW (literal).
cat > /tmp/dstrader-replace-rules.txt <<'RULES'
nokolx666/famfun102/dstrader-p2 - same pw as famfun101==>(paper accounts; see SECRETS.md)
nokolx666/famfun102 - same pw as famfun101==>(paper accounts; see SECRETS.md)
dtogni295==>paperuser1
nokolx666==>paperuser2
famfun101==>ffuser1
famfun102==>ffuser2
dstrader-p2==>paperuser2-alt
DU3740547==>DU0000003
/Users/dtogni/==>~/
10.0.0.10==><prod-host>
RULES

# 3. Rewrite the mirror: DSTrader.jar purged from history + text substitutions
#    applied across every blob on every ref.
cd "$DRYRUN_MIRROR"
git filter-repo \
    --replace-text /tmp/dstrader-replace-rules.txt \
    --invert-paths --path DSTrader.jar

# 4. Re-validate residuals: every count below MUST print 0.
for pat in \
  '(dtogni295|nokolx666|famfun10[12]|dstrader-p2)' \
  'same pw' \
  'DU3740547' \
  '/Users/dtogni' \
  '10\.0\.0\.10'
do
  printf '%-50s ' "$pat"
  git grep -hE "$pat" $(git rev-list --all) 2>/dev/null | wc -l
done

# 5. gitleaks across all refs — must remain 0.
gitleaks detect --source . --log-opts="--all" --no-banner

# 6. Pack-size sanity check — should drop from ~11 MB to well under 1 MB.
du -sh objects/pack
git ls-tree -r --long $(git rev-list --all) 2>/dev/null | grep -i 'jar$' || echo "(no jar blob — good)"
```

If every count is `0`, gitleaks is still `0`, and the pack shrank, the rewrite
is ready for the real cutover: throw away this dry-run mirror, clone a second
fresh mirror, re-run steps 3–6 against it, then (and only then, with owner
go-ahead and the active worktrees coordinated) `git push --force --mirror
origin` from that second mirror.

---

## Reproducing this audit

```bash
# 1. Install gitleaks (8.21.2 used for this run).
brew install gitleaks   # or download the darwin_arm64 tarball from the GitHub release

# 2. Mirror clone (NEVER work against origin directly).
git clone --mirror https://github.com/jdtogni78/dstrader.git \
    ~/dev/_repo-backups/$(date +%Y-%m-%d)-dstrader-prepurge

# 3. gitleaks across every ref.
cd ~/dev/_repo-backups/$(date +%Y-%m-%d)-dstrader-prepurge
gitleaks detect --source . --log-opts="--all" \
    --report-path=/tmp/gitleaks-findings.json --report-format=json --no-banner

# 4. Manual cross-checks (counts in §2 came from these).
for pat in \
  'U[0-9]{7}' 'DU[0-9]{7}' 'DU3740547' \
  'jdtogni[A-Za-z0-9._%+-]*@gmail\.com' \
  '/Users/(dtogni|jdtogni|claudio1)' \
  'same pw' '(dtogni295|nokolx666|famfun10[12]|dstrader-p2)' \
  '192\.168\.[0-9]+\.[0-9]+' '10\.0\.0\.10' \
  '\b(finex|spirit)\b'
do
  echo "=== $pat ==="
  git grep -hE "$pat" $(git rev-list --all) 2>/dev/null | sort -u | head
  echo
done
```
