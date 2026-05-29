<!-- See CONTRIBUTING.md. Keep this short. -->

## Summary

<!-- One or two sentences on what this changes and why. -->

## Tracker

<!-- Link the issue (e.g. Closes #NN) or the board card on
     https://github.com/users/jdtogni78/projects/1 -->

## Test plan

<!-- Which Maven invocation(s) you ran, and what they covered.
     Standalone is the minimum; flag paper/live if order-execution code changed. -->

- [ ] `mvn test` (all standalone)
- [ ] `mvn test -Dtest=...` (targeted):
- [ ] Paper / live run, if order-execution paths changed:

## Risk + rollback

<!-- What could this break, who/what is affected, and how to back it out.
     For changes that touch live trading paths, note whether
     DSTRADER_DONT_EXECUTE_ORDERS was used while validating. -->

## Memory-bank docs

<!-- The memory-bank lives in docs/ — the curated set
     docs/{ARCHITECTURE,DATABASE,OPERATIONS,DEVELOPMENT,SECURITY,DOMAIN_GLOSSARY,INTEGRATIONS,DECISIONS}.md
     plus docs/SUBSYSTEM_*.md — with root AGENTS.md as the index (added by
     the scaffold ticket; link may be a stub until that lands).
     docs/SETUP.md and docs/SECRETS.md are historical refs, not memory-bank.
     Required when this PR changes architecture, the data model, a runbook /
     operational procedure, an external integration, the dev workflow,
     security posture, domain vocabulary, an architecturally-significant
     decision (new ADR), or subsystem behavior/component. Tick exactly one. -->

- [ ] Updated memory-bank docs (list which files below)
- [ ] N/A — reason:

<!-- If you ticked the first box, mention the file(s) here. Examples:
       - docs/ARCHITECTURE.md — new package, execution-flow note
       - docs/DECISIONS.md   — added ADR-0007 on broker fallback -->

