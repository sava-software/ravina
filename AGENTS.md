# AGENTS.md

Guidance for AI coding agents (and humans) working in this repository. This file
holds what every task needs. The linked documents hold what one task needs; read
them when that task comes up. By default Codex loads 32,768 bytes of project
instructions and tells the model nothing about the rest, so keep this file well
below that.

Everything here is portable — true of any checkout. Machine-specific context
(local sibling checkouts, credentials, observed timings) belongs in the
untracked `AGENTS.local.md`, not here. Consult it when a checkout has one.

## What this repository is

Ravina provides Java service components for building resilient remote-service
clients, with Solana-specific integrations layered on top: request-capacity
rate limiting, retry/backoff strategies, client-side load balancing, config
parsing, and KMS-backed signing.

Modules:

- `ravina-core/` — no Solana dependencies. Token-bucket rate limiting
  (`request_capacity/`), the `Call` hierarchy with retry, backoff and
  load-balancer failover (`remote/call/`), the load balancers
  (`remote/load_balance/`), and JSON and properties config parsing (`config/`).
- `ravina-solana/` — epoch tracking and skip-rate estimation (`epoch/`),
  transaction build/send/monitor/priority-fee (`transactions/`), RPC
  load-balancer glue, and the websocket manager. Ravina builds SIMD-0385 v1
  transactions only; transactions handed in by a caller are still signed and
  published in any format (legacy, v0 or v1). `helius/client/http/` is
  **vendored**: it used to live in the `solana-web2` dependency, which was
  dropped; the code moved here and into this repo's namespace, so it is ours to
  maintain. Only the Helius half was carried over — Jito was unreferenced and
  deliberately left behind.
- `ravina-kms/core|http|google` — signing-service abstraction, HTTP-backed and
  Google Cloud KMS implementations. sava-build's `gcp-kms` convention keeps the
  DirectPath bundle and the other jars its source lists off the KMS client's
  dependency edges, in the published metadata too. A factory-built client never
  attempts DirectPath, so it loses nothing; `GoogleKMSClientFactory`'s javadoc
  says what a caller that wants DirectPath declares itself.
- `soak/` — an opt-in JFR soak harness for the transaction pipeline, a
  **standalone** Gradle build (`includeBuild("..")`) with its sources under
  `soak/src-main/java`, never `soak/src/`: the root `settings.gradle.kts`
  auto-includes any direct subdirectory holding `src/*/java/module-info.java`
  as a subproject and then fails to configure. It is not published and not
  part of `check`, PIT or fuzzing; `soak/README.md` is how to run it.
  **Ravina never `requires jdk.jfr` and defines no JFR event** (owner
  decision, 2026-09-26): waits are observed with the JDK's built-in events and
  JEP 520 method timing, and every domain fact is an event the harness
  commits at a public seam (wrappers around `WebSocketManager`, `Backoff` and
  the RPC client, the workload's own call boundary, public capacity readings).
  If a question ever needs state no public seam exposes, the answer is an
  additive observer hook in ravina with the event still committed outside,
  never an event inside ravina. Only the harness's own module requires
  `jdk.jfr`.

## Design notes: read before changing these areas

- [`docs/TRANSACTIONS.md`](docs/TRANSACTIONS.md): read before changing anything
  in `ravina-solana`'s `transactions/` package or the commitment the epoch
  service reads at, and before writing a consumer that handles a
  `PublicationException`. It holds the decisions behind v1 building, settlement
  at finalized, the expiry verdict, the monitor's durations, resend order and
  stop, shared futures and a call's verdicts, each with what was measured and
  what not to "fix".
- [`docs/WEBSOCKET.md`](docs/WEBSOCKET.md): read before changing
  `WebSocketManagerImpl`, its tests or the reconnect delay a consumer gives it.
  It holds the accepted failure-correlation gap, why the lock is taken by hand,
  and how subscribe batching passes through the manager.
- [`soak/README.md`](soak/README.md): how to run the soak harness, and what its
  runs measured.
- [`docs/AGAVE.md`](docs/AGAVE.md): read before checking ravina against a new
  Agave release. Its table, `docs/agave-claims.tsv`, lists each node behaviour
  ravina relies on, the files that rest on it and where Agave's source decides it.

## Build & test

- Java 25, full JPMS, Gradle wrapper. Build logic comes from the external
  `software.sava.build` convention plugin (separate repo `sava-build`; version
  pinned in `settings.gradle.kts`). There is no root `build.gradle.kts` and no
  in-repo version catalog; JUnit etc. come from the `solana-version-catalog`
  BOM (`gradle/sava.properties`).
- Resolving dependencies requires GitHub Packages credentials
  (`savaGithubPackagesUsername`/`savaGithubPackagesPassword` in
  `~/.gradle/gradle.properties`).
- `./gradlew check` — full build + tests. CI (reusable workflows from
  sava-build) runs exactly this; keep it green.
- Commits follow Conventional Commits (`feat(core): ...`, `fix(gradle): ...`);
  release-please cuts releases from them.

Every dependency is verified against `gradle/verification-metadata.xml`, the
signatures and checksums policy sava-build's `verificationPolicy` task guards as
part of `check`. The rules and the update procedure are sava-build's README,
"Verifying sava artifacts". What this repository adds:

- A dependency change or a policy edit owes three runs, each without the
  configuration cache, because a reused entry resolves nothing and so verifies
  nothing. Only the second resolves the dependency-analysis plugin's chain, and
  the soak build reads the policy through its own `soak/gradle/` links:

  ```shell
  ./gradlew --no-configuration-cache check resolveVerificationTools
  ./gradlew --no-configuration-cache -PdependencyAudit checkModuleDirectivesScope
  ./gradlew --no-configuration-cache -p soak testClasses soakModulePath
  ```

  A new BOM or parent POM, and every trim of the policy, owes all three once
  more from an empty `GRADLE_USER_HOME` (that README's step 4). A policy edit
  also runs `./gradlew verificationKeyStatus` from the root.
- A refusal names the artifact. The README's step 2 says what to do, and for a
  listed key so does its section's heading in
  `gradle/verification/version-scoped-keys.txt`. The files are only ever edited
  in their own shape: a key's version and its `gradle/verification/` list line
  move together.
- A `-PsavaBuildLocalRepo` build needs `--dependency-verification lenient`,
  since the test repo's artifacts are unsigned.
- No IDE sync is owed after a policy change or a wrapper bump, and a session
  never asks for one. The end of the README's "Adopting and updating" says
  which changes a session reports because only the IDE's sync exercises them.

## Testing conventions

- JUnit 5, built-in `Assertions`, package-private `final class *Tests`, placed
  in the **same package** as the code under test (JPMS whitebox patching is
  wired by the build plugin) — package-private classes like `CapacityStateVal`
  are constructed directly.
- Tests never hit the network, with one opt-in exception: the `live`-tagged
  classes in ravina-kms-google. `KmsLivePathTests` drives the KMS client's TLS
  handshake and token fetch against Google's public endpoints and expects their
  refusal; `KmsLiveSigningTests` signs with a real Ed25519 key, verified by the
  JDK's own provider, only when `liveTest` is run with
  `-Psava.kms.live.sign=true` and given a dedicated test key (`LiveKms` names
  the three properties: the opt-in, the key version, and `adc` or `gcloud`
  credentials); a configured key alone never signs. The tag is
  excluded from the module's `test` task and the classes from the `googleKms`
  suite by `excludeTestClass`, so `check`, CI and the gate never run them;
  `./gradlew :ravina-kms-google:liveTest` runs them on the class path, on purpose. A new
  network-reaching test takes the `live` tag and its own `excludeTestClass`
  entry in its suite, and a fixture of its own that is not named `*Tests`
  takes an `excludedClasses` entry, as `LogSilencer` and `LiveKms` do; the tag
  exclusion on `test` and the `liveTest` task exist only in
  ravina-kms-google's build script, so another module adds both first.
- **Determinism via `NanoClock`** (`software.sava.services.core.NanoClock`):
  time-dependent code takes a clock; every `Call` factory has a clock overload
  (the clockless ones default to `NanoClock.SYSTEM`). Tests use a local
  `TestClock` whose time advances only when the code under test sleeps, so
  pacing/backoff behavior is an exact function of the delays requested — see
  `CallTests`, `BalancedCallTests`, `CapacityStateTests`. Give test clocks a
  non-zero origin so a mutated `start = 0` timestamp is distinguishable.
  `Epoch` instead exposes explicit-`now` overloads; the arithmetic is tested
  through those, while the no-arg wall-clock delegates carry one
  delegation-sanity test whose bounds hold for any realistic clock reading
  (see `wallClockDelegatesFeedTheExplicitNowArithmetic`) — extend that
  pattern, never a timing-tolerance assertion.
- `NanoClock` carries **two** readings: monotonic `nanoTime()` for pacing, and
  `currentTimeMillis()` for wall-clock age comparisons. `SYSTEM` overrides the
  latter with the real epoch clock; the interface default derives it from
  `nanoTime()`, so a `TestClock` implementing only `nanoTime()` still advances
  both coherently. Treat those values as comparable to each other, not as an
  epoch, unless the clock is `SYSTEM`.
- `EpochInfoServiceImpl` takes a `NanoClock` too (`EpochInfoService` has a
  `createService(config, rpcCaller, clock)` overload; the two-arg form defaults
  to `SYSTEM`). `WebSocketManagerImpl` and `TxCommitmentMonitorService` take a
  `NanoClock` too (clockless factory overloads default to `SYSTEM`), and are
  covered by in-memory fakes (a `Proxy`-backed `SolanaRpcClient`, a scripted
  websocket, loops run synchronously on the test thread) plus per-class
  `TestClock`s for exact timing boundaries. Copy those seams rather than
  reaching for a real clock or a sleep.
  [`HARDENING.md`](HARDENING.md) records what the migration measurably bought.
- Reach for **package-private over reflection** when a test needs an internal:
  `EpochInfoServiceImpl.numSamples`/`lock`, `BaseTxMonitorService.workLock`,
  `WebSocketManagerImpl.lock` and `GoogleKMSClientFactory.builder` are all
  package-private for this reason. An exported package still hides non-public
  members, so nothing widens outside the package, and unlike `setAccessible`
  a rename then fails at compile time instead of at runtime. The same idea
  extends to **interleaving seams**: `CapacityStateVal.claimCapacity`/
  `.casUpdatedAt` and `SortedLoadBalancer.casWrap` are package-private hook
  methods (their classes deliberately non-final) that test subclasses
  override to wedge a competing update between a read and its CAS — racy
  interleavings reproduced deterministically on the test thread, no real
  threads or timing. A seam override must let the base method's return value
  flow through (fail the real CAS, don't hard-code the result), or the
  seam's own return-value mutant hides behind the override.

## Hardening: mutation testing (PIT) and fuzzing (Jazzer)

Every module registers its PIT mutation suites, and any Jazzer fuzz targets,
through sava-build's `software.sava.build.feature.hardening` plugin, in its
`build.gradle.kts` `hardening {}` block, which is also where per-suite mutator
sets and exclusion decisions live, each with the measurement that justifies it.
No mutation suite or fuzz campaign runs in `check`; the committed fuzz corpora
are replayed there. **Task names, Gradle properties and record
semantics belong to the installed plugin version, not to this file**:
`./gradlew :ravina-core:hardeningHelp` prints the task and `-P` surface it
actually has. It is registered per hardening project, so qualify it —
`hardeningHelp` reports only the invoked project's suites, targets and records,
not the repository's.

The block below is what `./gradlew -q :ravina-core:hardeningAgentTemplate`
prints, and nothing else. Nothing checks the copy, so on a plugin upgrade
re-take it whole instead of editing it, and when it and the installed tasks
disagree, the tasks win.

<!-- hardening-template block:start -->
- Work with the module's `test` task; a push needs `check`. Unless it bumps sava-build
  (next bullet) it owes no `pitest<Suite>`, no `qualityGate` and no record upkeep, and an
  already-red suite does not hold it. No suite is owed per commit, amend or review round.
- No CI workflow runs a mutation suite, even to report. The suites are a gate twice, both
  local. At a release: `hardeningCertify` (or `:hardeningCertifyAll`), which must pass
  first unless this repo's notes say only its owner consumes its releases; the owner may
  then release first, and a failure gets a patch release. And every `pitest<Suite>` once
  with `-PnoMutationHistory` before the push of a sava-build bump, unless the reachability
  rule in sava-build's HARDENING.md (Lifecycle) says the bump owes none; a suite that run
  finds red is fixed before the push, whichever change left it red. A change a gate forced
  goes back through review as a delta and owes the gate again for the suites it can reach.
- `pitest<Suite>Verify` answers one way: it keeps its report while only recompiled Java
  sources changed and every recompiled class is byte-identical, which proves that suite is
  owed nothing; a refusal names its cause and proves nothing by itself.
- A scoped mutation run, `pitest<Suite> -PmutateOnly=<class-globs> -PnoMutationHistory`
  over the classes being worked on, is a tool for writing tests: read it for what that
  suite's tests miss in the code just written or fixed. It is expected after writing or
  rewriting logic whose wrong answer is silent, and after a bug fix to see what they miss
  in the fix; elsewhere it is optional. It never holds a push. Before any record decision,
  re-run unscoped with `-PnoMutationHistory`: scoped and `[history]` reports support none.
- An unkilled mutant has three outcomes: kill it with a test that asserts the
  property it breaks, refactor it out of existence, or accept it with a written
  reason in `config/pitest/README.md` and a family label on the row. Refreshes seed
  rows `# untriaged`; triage replaces that label. Never accept a `NO_COVERAGE`
  mutant as equivalent; it is an untested line. A scoped run lists accepted mutants too.
- A mutant is a question, not a specification. State the intended property and an
  oracle independent of the implementation before writing the killing test. If they
  contradict current behaviour, prove the bug with a failing regression test first,
  then fix production; never lock a bug in with a passing assertion.
- Write records only through the installed writer tasks: `BaselineUnion` adds reviewed
  rows, `BaselineRetag` refreshes `# line` metadata, `BaselinePrune` deletes only after
  two matching fresh history-free previews, `BaselineUpdate` is for a first seed or a
  reviewed complete rewrite, and `pitest<Suite>BaselineRebase` follows a PIT,
  PIT-plugin/tool-artifact, ArcMutate-base, or certificate change. Never hand-edit
  baseline rows or provenance stamps.
- Baseline keys are line-less (`class,method,mutator,STATUS`); `# line` tags are review
  metadata that belong to their row: a hand edit is a hand-edited row. Identical rows are
  sibling mutants and the comparison is a multiset: never hand-dedupe.
- `config/pitest/README.md` holds the arguments in force, each updated in place and
  never appended to as a pass report: a family's members, reason, oracle and the
  condition that invalidates it; an audited timeout's cause. The totals the build prints
  are not restated there; the measurements it cannot reconstruct are kept.
- A new `TIMED_OUT` mutant is a reviewer stop, never detection. Record it in
  `config/pitest/<suite>-timeouts.csv` with a cause and argue it in the README; only
  `cause:liveness` certifies. A member whose coordinate has left the population is
  removed by hand after one fresh history-free run with valid committed provenance
  omits it; while provenance is invalid, repair or rebase it first.
- Tests are deterministic: fixed seeds, no sleeps, a clock with a non-zero origin,
  stubs that return distinguishable non-default values, and the subject built inside
  the test body. Exclusions must cover the test source set, not a naming convention.
- Git-ignored scratch sources (`Integ.java` drivers) never sit in a hardened project's
  `main` or `test` source set; keep them in a git-ignored `scratch` source set instead.
- Verify by the absence of failures: trust the exit code and the `.running` sentinel,
  not a summary. `MINION_DIED` and `RUN_ERROR` are not results: re-run once, unless the
  plugin says it did. A suite that got faster without getting narrower is a bug report.
- Fuzz findings become a committed seed input and a named regression test. Run
  `fuzzAll` locally with an explicit `-PmaxFuzzTime` and `-PmaxParallelFuzzTargets`
  before a release. Where one thing has two representations, fuzz the differential.
- `./gradlew :module:hardeningHelp` lists the installed tasks and options and locates
  sava-build's HARDENING.md, which argues every rule above and lists what a release owes.
<!-- hardening-template block:end -->

This repository's own facts:

- **Read [`HARDENING.md`](HARDENING.md)** when working on the hardening setup
  itself, chasing a red suite, editing a `config/pitest/` record or README,
  preparing a release, or adding a parser, algorithm or strategy. It holds
  suite targeting, local ownership and measurements (what the release checklist
  runs, committed provenance and the ArcMutate certificate, the audited timeout
  members, the harness facts the suites rely on, the fuzz campaign policy), how
  the accepted families map onto the shared ones, the fuzz-harness contract,
  the ratchet edges, and the bugs the effort has found. Acceptance reasons live
  in each module's `config/pitest/README.md`.
- Before declaring a service or a test-only provider, read `HARDENING.md`,
  "PIT runs on the class path: services are declared twice".
- PIT silently discards classpath roots whose path contains the string
  "pitest" — never name directories that (plugin already handles this).
- When adding a parser, algorithm or strategy: add unit tests, put it in a
  mutation suite, and extend a fuzz harness if it consumes external input. That
  habit keeps finding real bugs, most of them silent, and `HARDENING.md` lists
  them, because the list is the argument for the effort.

## Gotchas & invariants worth knowing

- `Backoff.delay` treats error counts as **unsigned** (negative → max delay);
  delays must never exceed `maxDelay` and must be non-decreasing — the
  `fuzzBackoff` harness enforces this.
- `CapacityStateVal` replenishment clamps to `[minCapacity, maxCapacity]`;
  a deep overdraft is raised to the `minCapacity` floor on the next update
  (characterized in `CapacityStateTests`). `minCapacity` is ≤ 0; positive
  headroom comes from `CallContext.minCapacity()`.
- `SortedLoadBalancer.sort()` sorts the caller's array **in place** — capture
  item references before constructing it in tests.
- Config parsers use json-iterator `FieldMatcher` ordinal switches: the
  `FieldMatcher.of(...)` order must match the `case` indices exactly. The
  config mutation suites + per-field parse tests exist to catch drift; keep
  both updated when adding fields. Unknown JSON fields throw
  `IllegalStateException` on purpose.
- `ServiceConfigUtil.parseDuration` accepts `"PT13S"` or bare `"13S"`.
- Every config here parses **two ways** — JSON and `java.util.Properties` — from
  two independently maintained field lists. Nothing but review keeps them in
  step, so `ConfigParityFuzz` / `SolanaConfigParityFuzz` render one logical
  config both ways and require the parses to agree (or both to reject). Add new
  configs there; a renamed property key or a `FieldMatcher` ordinal shift shows
  up as a concrete counter-example rather than a silent divergence.
- `Backoff`'s fibonacci sequence starts at the fibonacci number *nearest* the
  requested initial delay (100 → 89, 130 → 144) — this is intentional.
- `SortedLoadBalancer` orders by the error count less the skip forgiveness (2
  skips forgive 1 error, as in `ArrayLoadBalancer`), then rolling median
  latency; an erred peer whose errors the skips have forgiven gets one probe
  call ahead of the latency order, because a peer that is not called never
  refreshes its median and a peer whose only call failed has none, so
  forgiveness in the count alone returned no traffic when measured.
- `ErrorTracker<R, D> extends BiPredicate<R, D>`: `R` is the response wrapper,
  `D` the payload the wrapper does not carry. HTTP trackers are
  `<HttpResponse<?>, byte[]>` — sava-rpc reads the body itself and hands it
  over separately, which is why the response is `HttpResponse<?>` and not
  `HttpResponse<byte[]>`. KMS trackers key on a throwable and have no payload
  at all: `<Throwable, Void>`.
- Build a `SolanaRpcClient` through `SolanaRpcClient.build()`; the error tracker
  goes in via `.testResponse(...)`, which takes a
  `BiPredicate<HttpResponse<?>, byte[]>` — the client reads the body itself and
  passes it alongside the response.
- **Never share a sava-core `Signer` between threads.** `KeyPairSigner` wraps one
  `java.security.Signature`; concurrent `sign` calls interleave, and each returns a
  signature that is not over its own message: a validator drops such a transaction without
  a status, or, when the signature happens to be valid for one of the two, lands that one
  and the other caller is reported confirmed for instructions that never executed (measured
  2026-09-26: about half of 40,000 concurrent signatures invalid, some identical across
  threads; the soak saw both outcomes). `MemorySigner` keeps a `ThreadLocal` of
  `Signer.createDedicatedSigner()` for this reason. Do the same in any new in-process
  signing path, and hand a bare `Signer` only to single-threaded code.
