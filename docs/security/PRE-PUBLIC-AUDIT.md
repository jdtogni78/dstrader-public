# DSTrader — Pre-Public Secrets-Surface Audit

Audit of the repo's *current* secrets surface (GH Actions secrets, deploy keys,
webhooks, repo variables, environments, workflow YAML) before flipping
`jdtogni78/dstrader` from `private` to `public`. Complements the history-content
audit (`gitleaks --all` + grep matrix) in the cutover runbook; that one covers
what's already committed, this one covers what's *configured on the GitHub
side* and becomes exfil-relevant at flip time.

Tracks issue [#21](https://github.com/jdtogni78/dstrader/issues/21).

- **Repo:** `jdtogni78/dstrader`
- **Audited:** 2026-05-28
- **Visibility at audit time:** `private` (cutover not yet executed)
- **Auditor:** automated enumeration via `gh api`, workflow YAML grep, repo-settings read

The pre-flip checklist on the ticket is **HUMAN-only, owner review**. This
document is the data the human reviews against — not a decision substitute.

---

## 1. GH Actions secrets

```bash
gh api repos/jdtogni78/dstrader/actions/secrets
```

Result: `{"total_count":0,"secrets":[]}`

**Finding:** No repository-level Actions secrets configured. Nothing to
exfiltrate via a workflow at flip time.

Reconfirm before flip (state can change between audit and cutover):

```bash
gh api repos/jdtogni78/dstrader/actions/secrets --jq '.total_count'   # expect 0
```

---

## 2. Deploy keys

```bash
gh api repos/jdtogni78/dstrader/keys
```

Result: `[]`

**Finding:** No deploy keys configured. CI / external systems don't hold SSH
push or pull credentials against this repo.

---

## 3. Webhooks

```bash
gh api repos/jdtogni78/dstrader/hooks
```

Result: `[]`

**Finding:** No webhooks configured. No outbound URLs to audit for
token-in-path/query leaks.

---

## 4. Repository variables (Actions)

```bash
gh api repos/jdtogni78/dstrader/actions/variables
```

Result: `{"variables":[],"total_count":0}`

**Finding:** No repo-level Actions variables configured. No accidental
sensitive defaults exposed to workflow runs.

---

## 5. Environments (per-environment secrets / protection rules)

```bash
gh api repos/jdtogni78/dstrader/environments
```

Result: `{"total_count":0,"environments":[]}`

**Finding:** No Actions environments defined. No environment-scoped secrets
to audit.

---

## 6. Workflow YAML — fork-PR exfil risk

Workflow inventory:

```
.github/workflows/security-scan.yml   (single workflow)
```

Audited for the high-risk patterns called out on the ticket:

| Pattern | Why risky | Found in `security-scan.yml`? |
|---|---|---|
| `pull_request_target:` | Runs *with secrets and write token* in the base-repo context, but checks out fork code — classic exfil vector | **No** — uses plain `pull_request:` (runs in fork context, no secrets) |
| `secrets.<NAME>` usage | Any secret reference is a potential exfil sink under `pull_request_target` | **No** — no `secrets.` references |
| Default `permissions:` (write GITHUB_TOKEN) | Token can push, comment, approve, alter releases | **Explicit `permissions: contents: read`** — least privilege |
| `actions/checkout` with `ref: ${{ github.event.pull_request.head.sha }}` under `pull_request_target` | Checks out fork code in privileged context | N/A (no `pull_request_target`) |
| `${{ github.event.* }}` interpolated into `run:` blocks (script-injection sink) | Attacker-controlled PR title/body lands in shell | **No** — only static script, no event-data interpolation |

The workflow itself: docker-runs `ghcr.io/gitleaks/gitleaks:latest` against the
working tree. Image tag is `:latest` (not pinned to a digest); on a public
repo this is a soft supply-chain concern but does not change the
secrets-surface verdict because there are no secrets to leak even if the image
were swapped.

**Finding:** Workflow YAML is safe for fork PRs. No `pull_request_target`,
no secret references, explicit least-privilege `permissions:`.

---

## 7. Repo-level Actions settings (not on the original ticket, but pre-flip relevant)

```bash
gh api repos/jdtogni78/dstrader/actions/permissions
gh api repos/jdtogni78/dstrader/actions/permissions/workflow
```

| Setting | Current value | Pre-flip recommendation |
|---|---|---|
| `enabled` | `true` | Keep |
| `allowed_actions` | `all` | Consider tightening to `local_only` or a `selected` allowlist after flip. Currently moot (no secrets), but reduces drift risk if a future contributor adds one. |
| `sha_pinning_required` | `false` | Optional — enable later if/when secrets are introduced. |
| `default_workflow_permissions` | **`write`** | **Change to `read`.** The lone workflow already declares `permissions: contents: read` at the job level, so this is just hardening the default for any future workflow. |
| `can_approve_pull_request_reviews` | **`true`** | **Set to `false`.** Prevents a workflow (or compromised workflow) from self-approving a PR. |

Apply both hardenings with one call:

```bash
gh api -X PUT repos/jdtogni78/dstrader/actions/permissions/workflow \
  -f default_workflow_permissions=read \
  -F can_approve_pull_request_reviews=false
```

These are **owner-only mutations** — not executed by this audit.

---

## 8. Branch protection on `main`

```bash
gh api repos/jdtogni78/dstrader/branches/main/protection
# 403: Upgrade to GitHub Pro or make this repository public to enable this feature.
```

**Finding:** Branch protection is unavailable on private repos under the
current GitHub plan, and so cannot be audited pre-flip. Configure it
**immediately after** flipping to public (branch protection rulesets are free
on public repos). Suggested baseline for `main`:

- Require PR before merge (or, if continuing the no-PR push-to-main workflow
  for solo maintainership, skip — but then keep linear history + signed
  commits on).
- Require `Security Scan / Secret Scan` status check to pass.
- Restrict force-pushes and deletions.
- (Optional) Require signed commits.

---

## 9. Cutover sign-off checklist (HUMAN-only)

Owner runs through this **immediately before** flipping repo visibility to
`public`. Re-run the `gh api` enumerations live — the snapshots above are from
2026-05-28 and configuration can drift.

- [ ] `gh api repos/jdtogni78/dstrader/actions/secrets --jq '.total_count'` returns `0`, or each remaining secret is documented as still-necessary and least-privilege-scoped.
- [ ] `gh api repos/jdtogni78/dstrader/keys` returns `[]`, or each remaining deploy key is documented as still-necessary.
- [ ] `gh api repos/jdtogni78/dstrader/hooks` returns `[]`, or each remaining webhook's `config.url` carries no token in path/query (check `config.secret` is set instead).
- [ ] `gh api repos/jdtogni78/dstrader/actions/variables` returns `total_count: 0`, or no remaining variable holds a sensitive default.
- [ ] `gh api repos/jdtogni78/dstrader/environments` returns `total_count: 0`, or each environment's secrets/protection rules are reviewed.
- [ ] Workflow YAML re-grepped for `pull_request_target` — none introduced since this audit.
- [ ] `default_workflow_permissions` set to `read` and `can_approve_pull_request_reviews` set to `false` (see §7).
- [ ] Plan in hand to apply branch protection on `main` within minutes of the public flip (see §8).

When every box is checked, the secrets-surface gate from ticket #21 is
satisfied. The history-content gate (`gitleaks --all` + grep matrix) is a
separate, parallel pre-flip check.
