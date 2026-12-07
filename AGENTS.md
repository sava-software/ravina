# AGENTS.md

Guidance for AI coding agents (and humans) working in this repository.

Everything here is portable — true of any checkout. Machine-specific context
(local sibling checkouts, credentials, observed timings) belongs in the
untracked `AGENTS.local.md`, not here.

## What this repository is

Ravina provides Java service components for building resilient remote-service
clients, with Solana-specific integrations layered on top: request-capacity
rate limiting, retry/backoff strategies, client-side load balancing, config
parsing, and KMS-backed signing.

### Module layout

- `ravina-core/` — no Solana dependencies. The heart of the repo:
  - `request_capacity/` — token-bucket rate limiting. `CapacityStateVal` is the
    core state machine (capacity replenishes as a function of elapsed nanos,
    claims CAS against an `AtomicInteger`). `trackers/RootErrorTracker` docks
    capacity on server errors / rate limits / grouped-error thresholds.
    `ErrorTracker<R, D> extends BiPredicate<R, D>`: `R` is the response wrapper,
    `D` the payload the wrapper does not carry. HTTP trackers are
    `<HttpResponse<?>, byte[]>` — sava-rpc reads the body itself and hands it
    over separately, which is why the response is `HttpResponse<?>` and not
    `HttpResponse<byte[]>`. KMS trackers key on a throwable and have no payload
    at all: `<Throwable, Void>`.
  - `remote/call/` — the `Call` hierarchy. `ComposedCall` (retry with backoff)
    → `GreedyCall` (claims capacity unconditionally) → `CourteousCall` (waits
    for capacity). Balanced variants (`UncheckedBalancedCall` →
    `GreedyBalancedCall` → `CourteousBalancedCall`) add load-balancer failover:
    a failed item fails over for free to a healthier peer; wrapping the whole
    pool escalates the error count to pace subsequent retries. `Backoff` offers
    single/linear/exponential/fibonacci strategies. The fibonacci sequence
    starts at the fibonacci number *nearest* the requested initial delay
    (100 → 89, 130 → 144) — this is intentional.
  - `remote/load_balance/` — `ArrayLoadBalancer` (round-robin with error-skip:
    2 skips forgive 1 error), `SortedLoadBalancer` (orders by the error count
    less the same skip forgiveness, then rolling median latency; an erred
    peer whose errors the skips have forgiven gets one probe call ahead of
    the latency order, because a peer that is not called never refreshes its
    median and a peer whose only call failed has none, so forgiveness in the
    count alone returned no traffic when measured), `ItemContext` (5-sample
    median ring).
  - `config/` — JSON (json-iterator) + properties config parsing.
- `ravina-solana/` — epoch tracking and skip-rate estimation (`epoch/`),
  transaction build/send/monitor/priority-fee (`transactions/`), RPC
  load-balancer glue, websocket manager. Ravina builds SIMD-0385 v1
  transactions only (sava `TxBuilder`): no address lookup tables, and the
  compute unit limit, loaded accounts data size limit, priority fee and the
  heap size a caller's `TxConfig` requests are ConfigValues, not ComputeBudget
  instructions. Transactions handed in by a caller are still signed and
  published in any format (legacy, v0 or v1).
  - `helius/client/http/` — the Helius priority-fee and `getProgramAccountsV2`
    client. **Vendored**: it used to live in the `solana-web2` dependency, which
    was dropped; the code moved here and into this repo's namespace, so it is
    ours to maintain. Only the Helius half was carried over — Jito was
    unreferenced and deliberately left behind.
- `ravina-kms/core|http|google` — signing-service abstraction, HTTP-backed and
  Google Cloud KMS implementations. Since sava-build 21.8.1 the `gcp-kms`
  convention keeps the DirectPath bundle (grpc-xds, grpc-alts, grpc-googleapis,
  grpc-services, with the dev.cel jars, re2j and threeten-extra), grpc-inprocess,
  conscrypt, the Apache HTTP transport and three annotation jars off the KMS
  client's dependency edges, in the published metadata too. A factory-built
  client never attempts DirectPath (gax does so only when a caller sets
  `attemptDirectPath`), so it loses nothing; `GoogleKMSClientFactory`'s javadoc
  says what a Compute Engine deployment that wants DirectPath builds and
  declares itself.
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
- Every dependency is verified against `gradle/verification-metadata.xml`, the
  signatures and checksums policy sava-build's `verificationPolicy` task guards as
  part of `check`; the rules and the update procedure are sava-build's README,
  "Verifying sava artifacts". Check a dependency or policy change with
  `./gradlew --no-configuration-cache check resolveVerificationTools`,
  `./gradlew --no-configuration-cache -PdependencyAudit checkModuleDirectivesScope`, and
  `./gradlew --no-configuration-cache -p soak testClasses soakModulePath`: a reused
  configuration-cache entry resolves nothing and so verifies nothing, and the soak
  build reads the policy through its own `soak/gradle/` links. A refusal names the
  artifact; the README's cases, and for a listed key its section's heading in
  `gradle/verification/version-scoped-keys.txt`, say what to do, and the files are only ever
  edited in their own shape (a key's version and its `gradle/verification/` list line
  move together). A `-PsavaBuildLocalRepo` build needs `--dependency-verification
  lenient`, since the test repo's artifacts are unsigned. No IDE sync is owed after a
  policy change, and a session never asks for one: a session that edits a rule, scope or
  keyring block nothing on the command line uses, or an unsigned module's sources pin, or
  bumps the wrapper, says so in its report, and a report of any other change says nothing
  about the IDE (sava-build's README at `main`, the closing paragraph of "Adopting and
  updating"; its README at tags up to 21.8.7 still has the step that paragraph replaced).
- Commits follow Conventional Commits (`feat(core): ...`, `fix(gradle): ...`);
  release-please cuts releases from them.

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

Every module registers PIT mutation suites and Jazzer fuzz targets via the
`software.sava.build.feature.hardening` plugin. **Task names, Gradle
properties and record semantics belong to the installed plugin version, not to
this file**: `./gradlew :ravina-core:hardeningHelp` prints the task and `-P`
surface it actually has, and `./gradlew :ravina-core:hardeningAgentTemplate`
prints the operator rules copied below. Both are registered per
hardening project, so qualify them — `hardeningHelp` reports only the invoked
project's suites, targets and records, not the repository's.
What follows is only what this repository knows about itself;
**[`HARDENING.md`](HARDENING.md)** carries the long form — suite targeting, how
the accepted families map onto the shared ones (their reasons stay in each
module's `config/pitest/README.md`), the fuzz-harness contract, the ratchet
edges, and the bugs the effort has found.

### Local ownership and measurements

- **Suites and targets.** 16 mutation suites and 9 fuzz targets across five
  hardening projects: `ravina-core` (backoff, capacity, loadBalance, calls,
  config, errorTracking, catchAll), `ravina-solana` (epoch, formatting,
  fees, config, epochService, catchAll), `ravina-kms/core` (signing),
  `ravina-kms/http` (httpKms), `ravina-kms/google` (googleKms). Each is
  registered in that module's `build.gradle.kts` `hardening {}` block, which
  is also where per-suite mutator sets and exclusion decisions live, each with
  the measurement that justifies it (the measured decisions *not* to enable a
  mutator are build-script comments on the suites that trialled them). Doc and
  comment changes mutate nothing and owe no suite — but an edit to a
  `hardening {}` block is not a build-script change in that sense: targets,
  exclusions, `targetTests` and mutator sets all move the population, so
  re-run the suites they touch.
- **Certification is local.** CI deliberately runs only `check`; the release
  checklist runs root `:hardeningCertifyAll`, and beside it root
  `verificationKeyStatus`, which asks the key servers whether a key the policy
  trusts has been revoked or has expired (sava-build's README, "Key status").
  `:hardeningCertifyAll` writes
  `.pitest-history/pitest-certification-all.tsv`, a Gradle-root inventory of
  all five hardening projects and 16 suites that hashes each of the five child
  receipts. This removes manual repository-wide receipt enumeration, but it is
  a receipt inventory, not proof of a simultaneous source snapshot.
- **Acceptance reasons live in `config/pitest/README.md`** per module, and the
  family-label legend is that file's bold headings. A label with no literal
  `# <label>` mention in the README draws a warning: treat it as a triage bug,
  not noise — chasing one here exposed two swapped label pairs in `calls`.
  "Literal" is exact: the match is the single string `# <label>`, so a reflow
  that leaves the `#` at the end of one line and the label on the next reads
  as undocumented (it happened here on 2026-09-24). Rewrap with every
  backtick span kept whole, then check that each label still resolves.
- **`NO_COVERAGE` accepts here are the ordinary kind**: say why the line is
  unreached, and never that the mutant is equivalent. The one family left,
  `needs-live-kms`, is unreached because `KeyManagementServiceClient.create()`
  throws `UncheckedIOException` upstream of the accepted line when no
  credentials are configured. A second family, `ws-timeout-fallback`, was
  retired on 2026-09-24. It claimed an `.exceptionally(...)` handler behind
  `CompletableFuture.orTimeout` never runs in-harness because the timeout is
  real time, but a zero timeout fires within milliseconds on the JVM's delayed
  executor, and a wait bounded below PIT's watchdog kills the dropped stages.
- **The quiet-member counter is machine-local.** The plugin tracks, under the
  git-ignored `.pitest-history/`, how many consecutive runs an audited timeout
  member has not timed out, and nominates a long-quiet one for retirement.
  A nomination is a prompt to re-measure, never a licence to delete on sight:
  two members here are documented as expected-quiet because their usual
  detection mode is not the timeout. Because the counter is machine-local,
  it is evidence you can see and a reviewer on another machine cannot.
- **Every audited timeout member here is `cause:liveness`** — a mutated path
  with no completion guarantee of its own — and each carries its argument in
  the owning module's `config/pitest/README.md`, naming the class *and* the
  method. A mutant that merely times out *sometimes*, because a slower covering
  test loses a race, is not a cause: it is harness debt. All six such rows were
  retired on 2026-08-05 by making every covering path fail deterministically
  (bounded test clocks, a bounded park helper, a standing-by notification) or
  by refactoring the mutation site away; the arguments are recorded per member.
  The `# line` values on membership rows are diagnostic context only — moving
  or reflowing source does not require touching them.
- **Toolchain provenance is committed.** Each suite with a record carries a
  `<suite>-pitest-version` stamp *and* a `<suite>-pitest-toolchain.tsv`
  sidecar beside its baseline — 15 pairs; committing one half without the
  other is torn provenance and fails closed. `fees` is the deliberate
  exception: it is fully killed, keeps no baseline, and therefore correctly
  carries neither file. The ArcMutate OSSS certificate belongs at the
  repository root as `arcmutate-licence.txt` and is committed with the record
  it certifies (the private subscription download URL is not). Never
  hand-edit any of those files — the plugin's named tasks are the only
  supported writer.
- **The licensed engine is measurably smaller than open PIT** (measured
  2026-08-04, PIT 1.25.9): 2354 mutants with `com.arcmutate:base` on the tool
  classpath against 2550 without it, −196 (7.7%). 194 of those are
  `RemoveConditionalMutator_*` siblings ArcMutate subsumes (`ORDER_IF` −96,
  `EQUAL_IF` −67, `ORDER_ELSE` −31; `EQUAL_ELSE` untouched), and the other two
  are `NullReturnValsMutator` — one in core's `config`, one in solana's
  `catchAll`. At that measurement ten already-argued accepted rows and two
  audited timeout members named mutants the licensed engine does not
  generate; the rows were initially kept and the two members retired. The
  dormant acceptances were later pruned after repeated history-free evidence;
  each module's README records their disposition. A population comparison is only
  meaningful between runs that agree on the certificate. The records moved to
  PIT 1.30.0 and `com.arcmutate:base` 1.7.2 by rebase on 2026-09-24, and to PIT
  1.30.2 and base 1.7.3 by rebase on 2026-11-10. Neither rebase re-measured the
  certificate-absent side.
- **Speed has been measured, not guessed.** Suite splitting and `targetTests`
  narrowing pay; PIT's `threads` does not. A suite that got faster without
  getting narrower is a bug report — `HARDENING.md` records what has been
  tried.
- **Harness facts this repo relies on**: no `@Execution`/`@TestInstance`
  annotations and no abstract test bases exist here, so that cause of a
  wandering count is currently absent — if one is introduced, whether the
  annotation reaches subclasses is JUnit-version-dependent, so `javap` the
  resolved jar before restructuring; real services are declared in both
  `module-info` and main-resources `META-INF/services`, and there is no
  test-only service registration — the one lookup a test drives is the
  production `ServiceLoader.load(SigningServiceFactory.class)` in
  `SigningServiceConfig`, satisfied by the main-resources provider;
  the `Proxy`-backed fakes throw on unscripted methods rather
  than defaulting, and scripted values carry distinguishable magnitudes
  (`blockHeight = 1_000_000`, never 0); and both copy-on-write routing
  ternaries already pin their empty direction immutable
  (`fullyExpiredSnapshotIsAnImmutableEmptyMap`, the `WebHookConfigTests`
  empty-parse `assertSame`).
- **Fuzz campaigns run locally**: one Gradle invocation of `fuzzAll` with a
  deliberate `-PmaxFuzzTime=<seconds>` **and** `-PmaxParallelFuzzTargets=<n>`.
  The latter is a shared build-wide concurrency cap across every registered
  target; module-level “started N” summaries are additive and do not show
  simultaneous concurrency. Both values and every per-target execution count
  land in the participating projects' durable `.pitest-history/local-fuzz.tsv`
  receipts. Never launch competing Gradle processes; the plugin's ownership
  lock refuses them. Ravina's scheduled GitHub fuzz workflow was retired on
  2026-08-04; `fuzz.yml` keeps only `workflow_dispatch`, and scheduled runs
  are not release evidence.

### Agent-instructions template

The block between the `block:start` / `block:end` markers below is a copy of
the shared operator rules the installed plugin prints with
`./gradlew :ravina-core:hardeningAgentTemplate`, and nothing else: every
Ravina-specific ownership fact, measurement, provenance note, acceptance reason
and gotcha lives outside it. Nothing checks the copy (sava-build 21.5.37
retired the digest gate), so on a plugin upgrade re-take it whole instead of
editing it, and when it and the installed tasks disagree, the tasks win.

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

When adding a parser, algorithm or strategy: add unit tests, put it in a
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
- **Known failure-correlation gap in `WebSocketManagerImpl` (accepted; low severity).** One
  transport failure can reach the manager by two routes. sava-rpc retires a transport *before*
  delivering its `onClose`/`onError` — that ordering is deliberate, not a bug — and retirement
  settles the connect future the manager holds. The future route is fenced by attempt identity;
  the lifecycle route is not, because the callback carries only the wrapper, which the manager
  reuses across reconnects. If a retry installs a successor in between, the second claim lands on
  that successor. Be precise about the consequences, because they are smaller than they first
  look: the manager cancels **its own copy** of the successor's attempt, not the handshake, so
  the next retry normally rejoins the in-flight attempt (it is discarded only if it settled
  first); the failure is double-counted only while the successor is still `CONNECTING`, since a
  successor that reached `OPEN` already reset `errorCount`; and it converges, because the next
  open resets pacing. sava promises no exactly-once delivery across the two routes, so this is a
  correlation gap rather than a contract violation.
  Reaching it at all needs the first failure to land after raw adoption but before the manager's
  `onOpen` — sava's own deterministic example of that
  (`adoptionDeliversItsPreparedPingFailureBeforeDemand`) needs a **negative** ping delay plus a
  synchronously failing first-pass Ping — *and* a retry that is already due in the gap between
  the two deliveries. It is detectable rather than silent: the two routes log distinct messages
  (`"Websocket connection attempt failed…"` vs `"Websocket failure…"` / `"Websocket closed…"`),
  so that pairing for one transport failure is the fingerprint to look for. Since 2026-10-02 an
  `Error` out of `connect()` is a third same-wrapper claimant that can land on a successor attempt
  installed on the same wrapper by a wake in the window; it condemns that wrapper, whose attempt
  could never complete, where it used to close the manager, and converges the same way. Since
  2026-10-05 a checked exception out of `connect()` takes the same arm; before that it escaped
  and stranded `CONNECTING`.
  Do **not** "fix" it by suppressing the cancellation claim: an implementation that reports a real
  failure only by cancelling would then stall in `CONNECTING` forever. The manager cannot fence it
  locally, because it installs one handler set on the reused wrapper at construction. Reordering
  upstream does not work either. In `SolanaJsonRpcWebsocket.retireConnection` it is normally the
  cancel of the in-flight build (`build.cancel(true)`, on the local that took the `inFlightBuild`
  field) that settles the consumer's future, through the `ownedBuild.whenComplete` bridge in
  `buildReservedAttempt`, and that cancel must stay ahead of user policy to release builder
  ownership — so deferring the cancel of the attempt itself (`inFlight.cancel(true)`, on the
  local that took `inFlightConnect`) past the notice changes nothing. If production evidence ever
  demands a fix, it has to be additive upstream: attempt-correlated lifecycle callbacks, or a
  narrower typed "retired; the callback owns recovery" failure. The trigger condition, the agreed
  upstream design (a per-attempt `connectAttempt()` handle with `connected()`/`retired()` futures
  and an ordinal — not an event stream, and not the typed exception, which cannot cover post-open
  retirement), and the rejected alternatives are recorded in
  https://github.com/sava-software/sava/issues/52.
- **A signature subscription registered after the transaction confirmed is still notified,
  on the next commitment pass.** Do not add a `getSignatureStatuses` check after
  `signatureSubscribe` in `TxCommitmentMonitorService` to "close the race": there is none worth
  an RPC per transaction. Agave runs every live signature subscription through
  `Bank::get_signature_status_processed_since_parent` on each commitment update
  (`rpc/src/rpc_subscriptions.rs`, `notify_watchers`), and that reads the status cache across
  the bank's ancestors, so a signature that landed before the subscription registered is found
  on the next update; the lookup is the same at `v4.4.0` and `v4.5.0-beta.0`, what the public
  clusters run. Measured on a local Agave 4.2.2 test validator on 2026-09-26, running
  TowerBFT (started without `--alpenglow`): six subscriptions made only after
  `getSignatureStatuses` already reported `confirmed` were each notified about one slot later,
  no slower than subscriptions made right after the send (`soak/README.md` has the table). The
  status-cache lookup is the same under Alpenglow, but the channel depends on the level: a
  `finalized` subscription, which is what ravina subscribes at above `PROCESSED`, is re-checked
  on every commitment-service pass (`notify_subscribers`, sent after votor's `Notarize` and
  `Rooted` updates alike) against the bank at `highest_super_majority_root`, which only a
  `Rooted` update advances, so a late subscription is found on the next pass; a `confirmed`
  subscription is notified from the optimistically-confirmed bank tracker. The measurement
  above subscribed at `confirmed` on TowerBFT, so it did not exercise the `finalized` path. The
  soak's Alpenglow runs exercised that path on a one-node `--alpenglow` test validator, but only
  with subscriptions made right after the send, so a late subscription has not been timed under
  Alpenglow on either path. Since a late subscription is still found on the next pass, the
  websocket timeout in `TxMonitorConfig` is margin for a dead connection, not for this ordering.
- **Give the websocket manager a positive reconnect delay.** A constant zero backoff
  (`Backoff.single(MILLISECONDS, 0)`, whose `calculateDelay` returns `initialRetryDelay`
  unconditionally) leaves a retry permanently due, which is what opens the correlation gap above
  and keeps it open. A zero *initial* delay that escalates (`linear(MILLISECONDS, 0, …)`) enters
  that state once and then grows out of it. The distinction is the escalation, not the first
  value. Since 2026-10-02 the same delay also paces a failed *creation* (a builder or
  `onNewWebSocket` consumer that throws, a `connect()` that fails with an `Error`): the manager
  no longer closes itself on those, it backs off and builds a fresh wrapper, so a constant zero
  delay would spin a failing consumer as fast as the scheduler's thread can call it. Only
  `close()`, and a `Backoff` or clock that throws inside the retry policy, are terminal, and
  `closed()` reports it. Since 2026-10-05 every one of those guards catches `Throwable`: a
  collaborator written without checked exceptions can throw one, and until then one that escaped
  left `CREATING`, `CONNECTING` or a pending claim behind for good, with the manager open.
- **`WebSocketManagerImpl`'s creation, claim and `close()` steps take the lock by hand and build
  nothing; do not fold them back into `locked(() -> …)`.** A capturing lambda or a result record
  is an allocation, and one that fails after a step's first write, or while `CREATING` or a
  pending claim is held (short of `close()`, only the thread that entered them can leave them),
  strands the manager open with nothing retried. No test can provoke an allocation failure, so
  nothing fails when the idiom comes back; the rule, and what it does not cover, is stated on the
  `lock` field. For the same reason a claim's policy takes what it releases as arguments, not as
  a lambda, and installs its deadline inside the guard whose every other way out is `close()`,
  and a drive cancels the token it took only after its guarded call.
- **Subscribe batching is the caller's builder setting; the manager only carries it.** sava-rpc
  25.13.4's `subscribeBatchBytes` and `singleSubscribeBudget` live on the
  `SolanaRpcWebsocket.Builder`. `WebSocketManagerImpl` writes neither, so they reach every wrapper
  it creates, and the URI factories, which build their own prototype, leave batching off. A
  registration sends nothing itself: it queues and wakes the engine, and a batch is what one
  engine pass finds due. So what waits for an open goes out together, an `onNewWebSocket`
  consumer's registrations and any made on the wrapper while the manager backs off,
  `TxCommitmentMonitorService`'s signature subscriptions among them, while registrations on an
  open connection share a message only when one pass finds several. sava stops batching in two
  cases and keeps both on the websocket instance: the connection after one lost with a batch
  unanswered sends one request per message, unless a declared `singleSubscribeBudget` is smaller
  than its replay, and under the manager that connection is the reconnect of the same wrapper;
  and an endpoint that refused an array is sent none for the instance's life, which a replaced
  wrapper ends. `WebSocketManagerBatchingTests` pins the manager's side of this on the wire, with
  sava's real engine behind the manager and a scripted JDK `WebSocket.Builder` that opens from
  inside `buildAsync`, which keeps every step a test asserts on the test thread; copy that seam
  for anything that needs the engine. The engine's loop is still a real thread. What it sends on
  its own, a refused batch's requests again, a test must not wait for: assert what holds whether
  it has run or not, as the refusal test there does. Nor can a test assert an ordinary replay
  after a lost connection. The engine re-sends a subscription it has sent once
  `subscriptionResendDelay` has passed since that send, on its own clock (the few it re-queues at
  once aside, a refused batch's requests among them), and the setter that takes a clock,
  `SolanaRpcWebsocketBuilder.clock`, is package-private in sava, whose own tests step it
  (`SubscribeBatchingTests` for a replay's pacing, `BatchRejectionFallbackTests` for what a loss
  changes). So ravina's tests set the engine's windows far out and register new subscriptions
  while the manager backs off, which are due at the next open. A test that shrinks the windows
  and waits instead depends on real time twice over, for the window to pass and for no stall to
  outlast four of them, after which sava reads the batch as unanswered and replays one request
  per message.
- **Ravina-built transactions are SIMD-0385 v1.**
  `SimulationFutures.createV1Transaction` is the one recipe (non-strict, so a
  batch over a v1 limit is reported as `SIZE_LIMIT_EXCEEDED` and shrunk rather
  than thrown). The simulated transaction runs at the maximum compute unit and
  64MiB loaded-data limits and reserves the 8-byte priority-fee slot with 0 in
  it, so its size bounds the fee-bearing transaction sent. That one's compute
  unit limit is the simulated units scaled by `cuBudgetMultiplier`; its loaded
  accounts data size limit is the simulated size rounded up to whole 32KiB cost
  pages plus one spare page, because a v1 transaction over its limit fails and
  still pays its fees (see `SimulationFutures.accountDataSizeLimit`). A missing
  `loadedAccountsDataSize` reads as 0, which in v1 is a 0-byte limit, so it
  keeps the maximum instead. What only the caller can decide is a `TxConfig`,
  the heap size for now (`TxConfig.DEFAULT` requests none and writes no
  ConfigValue): `simulateAndEstimate`, `processInstructions` and `batchProcess`
  take one, and it goes into the simulated transaction and into every
  transaction built from it, each rebuild and every batch and smaller batch of a
  batch call included, so a program that needs more heap is simulated, measured
  and sent with it, and the simulated size, the heap's 4 bytes included, still
  bounds the sent one. `TxConfig` checks SIMD-0385's rule itself, 0 or a whole
  number of KiB from 32KiB to 256KiB, because the non-strict builder writes any
  value and anything else is a sanitization failure: the transaction never
  lands, and a simulation of it is a JSON-RPC invalid-params error that the
  courteous simulation call would keep retrying, marking each peer failed. A
  `beforeSend` hook finds a heap slot only when the configuration requested
  one, so it can retune a heap size but not add one, and one that raises it
  must raise the compute unit limit too: each 32KiB page of heap, or part of
  one, past the first costs 8 compute units at every program invocation, which
  the simulation paid only at the requested size. v1 ignores ComputeBudget
  instructions for configuration, so `simulateAndEstimate` still refuses them
  rather than let a `RequestHeapFrame` silently do nothing; a heap size goes
  through `TxConfig` instead. The v1 limits bind independently (65 accounts fit
  in ~2.3KB), so batch shrinking keys on every one of them, not on size alone. A
  shrink never discards an attempt that may still land: a rebuild over a limit
  after an attempt whose status was only missing ends the batch call with a
  `BatchProcessException` naming that attempt, since the smaller batches would
  resend instructions it may still execute. Ravina's own processor decides the
  limits from the instructions, the fee payer and the call's one `TxConfig`
  alone, so its rebuild never exceeds one the sent attempt did not; the rule
  guards a `TransactionProcessor` whose check can differ between two simulations
  of the same instructions.
  `FeePayerSigningSpan` locates the fee payer's signing span for all three
  formats: a v1 message comes *before* its signatures, with no count prefix.
- **A confirmed or finalized transaction is settled; settled state is read at finalized.**
  `transactions.Settlement` is the decision point for the transactions package.
  `CONFIRMED` and `FINALIZED` are one settled level, met by either observed
  status, and ravina reads settled state (block heights, block hashes,
  simulations, signature subscriptions, the expiration monitor's epoch info and
  status reads) at `Settlement.COMMITMENT`, `FINALIZED` since 2026-10-24. Asking
  and answering are separate: ravina never asks for `confirmed` on its own
  behalf, and whatever level comes back is weighed by `Settlement.met`, so a
  `CONFIRMED` status still settles a settled await. The epoch service names
  `FINALIZED` itself in its `getEpochInfo` read (`Settlement` is package-private
  to the transactions package), so a client built with another default
  commitment cannot make it read below finalized, and `Epoch`'s slot and block
  height are the finalized bank's whatever that default. What is not at the
  settled commitment is a caller's own choice, in three forms. A commitment
  passed to `TransactionProcessor`'s `publish` or `simulateAndEstimate`
  overloads is sent as given. A `PROCESSED` await on both result and error
  subscribes at `PROCESSED`. And the commitment monitor's status poll reads a
  transaction with no commitment named, which a node answers from its processed
  bank, when its settings ask for what only that bank answers
  (`Settlement.polledSettled`): `verifyExpired` false, or a `PROCESSED` await on
  the result or on an error. Every other transaction, the default settings among
  them, is polled at `FINALIZED` since 2026-11-11, from the recent status cache
  only and with no `minContextSlot`. There a missing status is never a verdict:
  it makes a resend due or hands the transaction to the expiration monitor,
  whose own finalized read decides "never landed". The price is the gap between
  a node's processed bank and its finalized one, which was one slot, about 215
  ms, in nearly every sample of mainnet-beta and testnet on 2026-11-11 (one or
  two on devnet): a transaction that landed inside it reads as missing for a
  pass and can be resent once, the same bytes, which land at most once. If
  finality fell behind the blocks being produced the resends would repeat, one
  each resend delay, until it caught up, since the resend floor is counted from
  the finalized height. A pass that holds both kinds makes both reads in one
  call, charged for two, and each transaction is answered from its own. Do not
  move the other two kinds to `FINALIZED` with the rest. With `verifyExpired`
  false the first missing status is the "never landed" verdict the caller
  rebuilds on, and read at `finalized` it would also be the answer for a
  transaction that landed a slot ago, so the rebuild would execute its
  instructions a second time; a `PROCESSED` await is released by a status that
  is not final, which a finalized read does not report. A change that moved
  every transaction was written on 2026-11-11 and dropped in review before it
  was pushed; the case that review made deterministic needed a TowerBFT test
  validator, and the split is what its Alpenglow case, the one-slot gap, leaves.
  Until then every transaction was polled with no commitment named. Read from
  agave 4.4's source and not observed: in the moment between a node publishing a
  new root and applying it, a read at its processed bank can label `finalized` a
  transaction in a block that node voted for and the cluster skipped, or miss a
  transaction that is final. A read at `finalized` does neither, and agave 4.5
  publishes the root only after applying it; the transactions still polled with
  no commitment named keep that exposure on 4.4.
  `aVerifiedSettledAwaitIsPolledAtTheSettledCommitment`,
  `anUnverifiedExpiryOrAProcessedAwaitIsPolledWithNoCommitment` and
  `aMixedPassReadsEachTransactionAtItsOwnLevel` pin which read a transaction
  gets, and `theSettledPollPutsFinalizedOnTheWire` and
  `theProcessedPollPutsNoCommitmentOnTheWire` the requests sava sends. On an
  Alpenglow node, which every public cluster has been since October 2026, both
  levels move on the same root event, so a `FINALIZED` read costs no extra wait,
  and the Solana Foundation's Alpenglow guide says `confirmed` is removed in a
  later release. `finalized` trails `confirmed` on development setups only (an
  agave test validator on TowerBFT, before 4.5.0-alpha.2 and started without
  `--alpenglow`, or a Surfpool surfnet, which reports `finalized` 30 slots
  behind): there a `FINALIZED` read and subscription lag confirmation by about
  32 slots, so a settled websocket await runs out its timeout and polling
  settles it. It does so on `CONFIRMED` wherever the read is answered from the
  processed bank: for every transaction on a server that ignores a status read's
  commitment (agave before 4.4, Surfpool), and on an agave 4.4 test validator on
  TowerBFT, which honours it, for a transaction polled with no commitment named.
  A transaction that validator is polled at `FINALIZED` for settles once its
  block is final, and is resent meanwhile if it opted in. On the agave validator
  the next finalized simulation does not see a transaction released at
  `CONFIRMED` either, while Surfpool simulates against its current state and
  only delays statuses, block hashes and heights. That is the accepted cost, and
  the soak passes `--alpenglow` for it. Logs report the level actually observed
  (`Settlement.reached`), so a settled await released by a `CONFIRMED` status on
  such an environment is not reported as finalized. `WebSocketManager` and
  `HeliusJsonRpcClient` pass `FINALIZED` as client defaults, mirroring the
  defaults sava's builders adopted the same day, and move with them. The
  expiration monitor's 32-block settle buffer is margin for backend lag, not
  finality depth: faster finality is no reason to trim it.
- **A missing status is "never landed" only from a node that reports having finalized past the transaction; where a server does not report it, only behind the 32-block buffer.**
  `TxExpirationMonitorService` settles a nil as expired when two gates hold, each in its own
  unit. Heights: the finalized block height has reached the transaction's last valid block height
  plus the 32-block buffer. Slots: the status answer's own context slot has reached the cover
  slot, the finalized slot read with the height that first opened the gate. Both come from one
  `getEpochInfo` answer, which agave builds from one bank, so every block that could hold the
  transaction is at or below the cover slot, and an answer that has reached it comes from a node
  that has finalized through all of them; until then the nil is a lagging node's and the pass
  waits. Never derive a slot from a height or compare one with the other: a skipped slot holds no
  block. The cover slot is recorded once per pending entry and never moved, because agave 4.5's
  history root, which normally equals the finalized slot, falls behind it while the node's status
  writes are backlogged, and a nil held to each pass's fresh slot could then wait for good. The
  status read is at finalized commitment with a history search, the one shape agave 4.5 answers
  with the root its history is complete through (the lower of the finalized root and the highest
  rooted slot whose status writes are done, agave #15418) and for which it hides everything above
  that root, recent status cache hits included. So the commitment and the check go together: the
  read without the check is worse on 4.5 than the processed read it replaced, since a node whose
  history trails answers nil for a transaction its cache holds, a restarted one with context
  slot 0. Do not add `minContextSlot` to it: a node behind it answers -32016, which fails the read
  inside `courteousGet`, so the peer is marked failed on a balancer the sends may share, and with
  one peer, or every peer behind, the read is retried without bound and holds every transaction
  of the pass. The price is that a peer that stays behind is polled again, not failed over from,
  and holds the verdict for as long as it does; the pass that records a cover slot logs once, at
  INFO, when the answer is short of it. What the check can say depends on the server: agave 4.4
  reports its finalized bank's slot and 4.5 its history root, so every public cluster today
  reports how far it has finalized; agave before 4.4 and Surfpool, development setups today,
  ignore the commitment and report their processed tip, and for those, and for any provider front
  end that does not pass a node's context slot through, which nobody has surveyed, the buffer is
  the only margin, which is why it stays; an answer with no context settles on the height gate
  alone. On a server that does report it the check carries the argument and the buffer is a
  second margin, at the cost of 32 blocks of the cache window below. It is evidence of progress,
  not of a complete history: once a landing has left the node's recent status cache, which keeps
  its 300 newest roots, a nil rests on stored history, and a node restored from a snapshot or one
  that lost queued status writes in a crash can report a slot past a hole in it. The gate opens
  at most 119 blocks before the earliest landing leaves that cache and at most 269 before the
  latest does, fewer by however many blocks the block height of the node's own root is ahead of
  the finalized block height ravina read; at the 215 ms a slot measured on mainnet-beta on
  2026-11-11, with none skipped, 119 and 269 blocks are about 26 s and 58 s. So it takes such a
  node and a nil that settles only after the landing has left its cache, which three things can
  bring about: a first open-gate read held up that long; a backend answering the height that far
  behind the one answering the statuses, which needs no delay in ravina; or a verdict the check
  itself held that long because the answering node was behind. The cover slot says how far a node
  has finalized, not how long ago the gate opened, so an answer that reaches it late, from a node
  restarted on a newer snapshot or from another backend behind the same URL, can come from stored
  history; reading the slot afresh each pass would close none of it. The wait a held verdict
  spends counts toward that window and does not protect against the hole. That is so on 4.4 as on
  4.5, and is not closed. Read from agave 4.4's source and not observed, 4.4 has a third kind of
  node with the same gap: it does not hold a history read to the slot its status writes are
  complete through, as 4.5 does, so a 4.4 node whose status writer has fallen some 300 blocks
  behind the landing, having lost nothing, answers the same nil past the cover slot when one of
  those delays brings the read after the landing has left its cache. A consumer that settles
  `landable()` attempts itself owes the same read (`PublicationException.landableUntil`).
  Measured 2026-11-11 against the public endpoints: mainnet-beta and devnet on 4.4.0, testnet on
  4.4.0 in the morning and on 4.5.0-beta.0 from 16:08 UTC. On both versions the commitment is
  honoured, the context slot of a finalized read is the finalized slot, a `minContextSlot` ahead
  of the node answers -32016, and unknown fields are ignored. On testnet's 4.5.0-beta.0 the
  finalized read with a history search reported a context slot equal to the finalized slot in
  each of twelve samples, and found transactions 14, 448 and 5,144 slots old, each labelled
  `finalized`; without a history search both versions answered nil for the two older ones, as the
  300-root cache implies. What 4.5 does when its history root is behind (the hidden cache hits,
  the context slot short of the finalized slot, slot 0 after a restart) was not seen in those
  samples and is read from source at `v4.5.0-beta.0`.
- **`TxMonitorConfig`'s durations are budgets inside the block hash window, not rate limits.**
  A block hash is valid for 150 blocks whatever the slot time: SIMD-0525 kept the block hash
  queue its size and accepted that the window shrinks in wall-clock terms, so at 200 ms slots
  it is about 30 s. The websocket timeout and the resend delay are spent inside that window
  and buy leader coverage, which is measured in slots, so they are retuned when the slot time
  changes rather than held fixed; the defaults are the `DEFAULT_*` constants on the record,
  chosen for 200 ms slots and agave's own send-service retry rate. Polling and resending start
  only once the websocket await has run out, so the first resend of a transaction that was not
  notified comes at the websocket timeout when that covers the resend delay, as the defaults
  do (`queueResult` wakes the polling worker, parked or mid-pass, when the queued context is
  already a resend delay old, and otherwise leaves it to the next pass), and the resend period
  is the delay rounded up to whole polling passes, or shorter when another transaction's wake
  runs a pass sooner, since a pass serves the whole batch. The later of the websocket timeout and the
  resend delay, plus one polling floor, must stay well under the window less
  `minBlocksRemainingToResend`, about 28 s at 200 ms, or a lost transaction is never resent and
  recovers only through expiry. The soak runs at these defaults (`MainTests` pins the `Main.java`
  literals `soak.sh` reads to the constants) on a validator warped into epoch 1, where
  SIMD-0525's 200 ms gate is in effect; its figures before 2026-10-27 were taken at the previous
  values and at 400 ms slots.
- **Never share a sava-core `Signer` between threads.** `KeyPairSigner` wraps one
  `java.security.Signature`; concurrent `sign` calls interleave, and each returns a
  signature that is not over its own message: a validator drops such a transaction without
  a status, or, when the signature happens to be valid for one of the two, lands that one
  and the other caller is reported confirmed for instructions that never executed (measured
  2026-09-26: about half of 40,000 concurrent signatures invalid, some identical across
  threads; the soak saw both outcomes). `MemorySigner` keeps a `ThreadLocal` of
  `Signer.createDedicatedSigner()` for this reason. Do the same in any new in-process
  signing path, and hand a bare `Signer` only to single-threaded code.
- **One signature queued twice shares one future.** The commitment monitor's pending map
  is keyed by (block height, signature), entered with `putIfAbsent`, and `queueResult`
  hands a second caller the pending future rather than a fresh one nobody would complete,
  because the caller joins it uninterruptibly; a second caller with stricter settings
  (`PROCESSED` is below `CONFIRMED`/`FINALIZED`; `verifyExpired` and `retrySend` true
  are above false) is refused with `IllegalArgumentException` instead of answered below its
  level, which `processInstructions` ends with `OutcomeUnknownException`, since the
  transaction was sent. In the expiration stage, which runs on the monitor thread and cannot
  throw, the entry goes to whichever waiter dominates, or to a join demanding the stricter
  of each setting when neither does (the settings are a partial order), and the others
  follow its outcome, exceptions included; the monitors settle entries by key and value for
  that reason. Publishing one transaction twice is therefore safe. The second publisher's
  websocket subscription is refused by the socket (already subscribed), and a refused
  subscription polls at once rather than waiting out the websocket timeout, so it settles
  by the next poll. The future is shared, the `SendLedger` is not: each caller's holds only
  its own sends, and the monitor's resends go to the pending context's, so at a `null`
  verdict one caller's call may end with `SendNotAcceptedException` while another's
  rebuilds, both safe after a verified expiry. A stop's exception is shared with the future
  too, which is why each call throws a `TxMonitorStoppedException` of its own, naming its own
  attempts and sends, and never the monitor's instance.
- **Sends are charged, not paced; a failed first send fails over once; resends decline
  while docked.** `TransactionProcessorRecord.publish` sends first and claims the send
  weight afterwards, so a block hash's validity is spent on the wire and not in a queue;
  only the block-hash read in front of it waits for capacity. A send whose response is a
  failure other than a preflight rejection (a 429, a 5xx, a connection failure, the
  response deadline) is sent once more with the same bytes on the peer that ranks first
  once the failure is marked, when that is a different peer (`validateResponse` and
  `TxPublisher.failOver`). After that the failure is thrown only when no attempt reached a
  server, because each connection never formed, as a `SendNeverLeftException` whose
  `landable()` names any earlier attempt that may still land. A failure a server answered
  may follow a forward, a 429 and a malformed-request code included, since ravina cannot
  tell a node from a gateway in front of one and a gateway may answer a forwarded send with
  any error, so the transaction is awaited and monitored like an accepted send, its resends
  paced by the dock, rather than thrown to a caller who could rebuild it while it can still
  land (`mayStillLand`; a wrong "never left" executes twice). Each attempt's sends, the first,
  the failover and every resend, are recorded in the caller's `SendLedger`, and an attempt none
  of whose sends was accepted (answered with the signature) ends the call with
  `SendNotAcceptedException` at its `null` verdict, a verified expiry or, with
  `verifyExpired` false, the first missing status, instead of rebuilding, whatever
  `maxRetriesAfterExpired` allows. A provider that refuses every send therefore costs one
  block hash window, or with `verifyExpired` false one websocket await and a polling pass,
  not an unbounded rebuild loop; the error waits on working status reads, and with
  `verifyExpired` true on chain progress too, as `EXPIRED` does. The monitor's resends go to the
  first peer, in the balancer's order, with capacity for the send weight (a full
  bucket, where the bucket is smaller than the weight), and are deferred a pass when none
  has it (`TxPublisher.retry` returns null). The same signed bytes land at most once,
  which is what makes both safe. `soak/README.md` measures the before and after. A lost
  transaction's resends charge the send weight once per resend delay, 5 weight a second at
  the defaults, and a refused resend stays due and is asked for again on later passes, floor
  or wake, once those ahead of it in the order below have been sent, until a peer has the
  weight, so a burst of losses can ask for more than a bucket sized for the live traffic
  refills. A pass asks for its resends in ascending resend count, then oldest
  last send first (`TxCommitmentMonitorService.RESEND_ORDER`, a stable sort, so exact ties
  keep the batch's order), and a declined ask ends the pass's resends, since no peer has the
  capacity for the rest either, short of a refill between two asks that a later one would
  take ahead of an earlier. So a due resend is never carried ahead of one with fewer resends,
  nor, at one count, ahead of one sent longer ago, whose window closes first: what a pass
  leaves keeps its count and last send, the next pass orders it the same way, and a cohort of
  equal counts rotates through the refill, each transaction's first resend before any one's
  second. Until 2026-10-30 a pass asked for every due resend in its batch's
  iteration order, the signatures' hash order and the same on every pass, so the same
  transactions won while the rest waited for their expiry: the soak's blackhole run of
  2026-10-27 resent 401 times and deferred 5,657 against a 50-a-second bucket, 118 of its
  200 swallowed transactions never resent and 7 resent the full twelve times; the new order
  has not been measured. Size the send peers' capacity for the losses a deployment must
  resend through, not for its live sends alone: the order shares a shortfall, it does not
  remove one.
- **A monitor that stops fails its pending futures; a pass that fails does not stop it.**
  Every caller of `processInstructions` waits, uninterruptibly, on a future that only a
  monitor pass completes, so a monitor loop that ended quietly stranded them all (until
  2026-10-30 any `RuntimeException` out of a pass did, after one ERROR log). Now
  `BaseTxMonitorService.run` rides out a failed pass, whatever it threw (`Throwable`, since a
  collaborator written without checked exceptions can throw one): it logs, waits the floor
  whatever wakes arrived, and polls the same contexts again, since a failed pass settled
  nothing. Only a failure that `MAX_CONSECUTIVE_FAILED_PASSES` passes in a row repeat ends
  the loop, as a `VirtualMachineError` and the interrupt do (a pass failure with an
  `InterruptedException` as its cause or its cause's cause is the interrupt, neither counted
  nor logged as a failure: ravina's `Call` wrappers rethrow one wrapped once, the second
  level is slack for a collaborator's wrapper, and there is no walk, since `initCause`
  permits a cycle). A failed pass waits its whole floor, whatever wakes arrive before or
  during it, so a burst of queued transactions cannot run the failing passes in
  milliseconds. Whatever ends the loop, its `finally` runs `stop`: the monitor is marked
  stopped, every pending future fails with `TxMonitorStoppedException`, which names the
  signature and its block hash's last valid height, and every later queue is refused with
  the same, because `queueResult` and `addTxContext` check the flag after each write that
  installs a context, and the stop sets the flag, then a full fence, before it drains (the
  install side is a CAS then a volatile read, the stop side a volatile write then plain
  node reads, so without the fence the JMM lets both sides miss each other). That exception
  means the outcome is unknown and the transaction may still land, so a caller must not
  rebuild on it; `processInstructions` throws one of its own, the call's attempts with the
  pending one last and the loop's failure as its cause, and `batchProcess` wraps that with
  the settled results and the failing batch like any failure. `TxMonitorService.stopped()`
  reports the stop, and `processInstructions` asks it before each attempt, so a call made
  after the stop is refused with nothing more sent rather than sending a transaction nobody
  will watch; `mayStillLand()` then says whether an earlier attempt of the call may still
  land (only with `verifyExpired` false, where the attempt's status was merely missing), and
  `landable()` names each. Either loop's stop counts, whatever the attempt would have
  needed. Two scope decisions: a persistent pass failure stops the whole monitor and fails
  every pending future, not only the batch that provoked it, because nothing says which
  context did; and the commitment and expiration monitors stop independently, a stopped
  expiration monitor failing each hand-off at once rather than stranding it, while the other
  monitor goes on settling its own entries. A stopped monitor does not restart. Keep the bound a
  constant: nobody tunes it, and a `TxMonitorConfig` field costs a parser ordinal, a parity fuzz
  case and config rows. A failure that belongs to one node goes inside the read's future, not
  into the pass: a status read answered with another number of statuses than signatures asked (a
  provider has answered an empty array for one signature, which sava-rpc accepts) fails the read
  in `statusesFor`, so the `Call` wrapper retries it with backoff and fails it over, where an
  index past the end thrown from the pass would spend the bound on one bad provider.
- **After a send, a call ends without a result only with a `PublicationException`, built by the
  call.** `processInstructions` keeps every attempt it signed and sent and builds every
  call-level verdict but one, the batch service's below: the monitor's own
  `SendNeverLeftException` and `TxMonitorStoppedException`, from the await or the queued future,
  speak for one transaction and are never rethrown, and the guard around each attempt lets
  through only the verdict this call built, matched by identity. A verdict a hook, a processor
  or a monitor throws anywhere else is a failure like any other, except a
  `SendNeverLeftException` thrown in an attempt before that attempt's send, which the call
  throws again with its earlier attempts ahead of the ones it names. The guard wraps a failure
  in `OutcomeUnknownException` exactly when something the call sent may still land, after a send
  or on a rebuild after a missing status, so a bare `RuntimeException` means nothing can, given
  a `signAndSendTx` that throws only before its dispatch. Keep the order that makes the guard
  right: an attempt is recorded as the last statement before the rebuild, return or throw its
  verdict decides, after any log line, so only a constructor runs between the record and the
  exit; a log or a factory moved after the record would let the guard record the same signature
  again as `PENDING` and report a verified expiry as landable. It is statement order, not a
  defensive check, because a check nothing can reach is a surviving mutant. The batch service
  builds the other: a rebuild over a v1 limit whose result names an attempt that may still land
  ends the batch call with an `OutcomeUnknownException` over that result's attempts, never a
  shrink. Verdict messages print base58 signatures and unsigned heights, never the configured
  formatter's output, so a formatter that throws cannot cost the verdict. `SendFailure.of` is
  the one classifier of a failed send, and `SendFailure.Refused.ofSavaRpc` the one place
  sava-rpc's typed failures are read: an `HttpResponseException` by its status and `retry-after`
  hint, a `JsonRpcException` by its code, its hint and the status it arrived under. The status
  decides first: 401, 402 and 403 read `UNAUTHORIZED`, 429 `RATE_LIMITED`, 500 and above
  `SERVER_ERROR`, and 408, the server's or a gateway's own timeout, `UNANSWERED`, though it stays
  a `Refused` that may still land. The code and the hint decide only where the status does not:
  with no status, as over the websocket, or one no rule names, a 2xx among them, where an HTTP
  failure's hint counts as a JSON-RPC error's does. An `HttpResponseException` with a suppressed
  failure is a body sava-rpc could not read, read by its status and its hint like any other, so
  under a 2xx it is `REFUSED` without a `retry-after` hint and `RATE_LIMITED` with one. Whatever
  the class, the hint stays on the `Refused`: a 503 that carries one reads `SERVER_ERROR` and
  still says how long to wait, so the pacing advice names the hint whatever the reason. The bare
  `UncheckedIOException` over an `UnknownServiceException` that sava-rpc threw before it typed
  the failure is not read as an answer, since nothing on the send path throws it any more. None
  of this moves `mayStillLand`: only a connection that never formed reads as never left.
  `SendFailureTests.savaRpcStatusFailuresClassifyThroughTheRealClient` pins the reading against
  sava-rpc's own throws through its real client. A verdict's accessors carry the whole of it:
  `mayStillLand()`, `landable()` and `landableUntil()` say what may still land, `reason()` why
  the call ended, `attempts()` what it sent, and `lastAttempt()` the attempt the verdict is
  about, empty only for a stop that refused the call before its first attempt, so a consumer
  reading that attempt's `sends()` has no stop to rule out first.
- Build a `SolanaRpcClient` through `SolanaRpcClient.build()`; the error tracker
  goes in via `.testResponse(...)`, which takes a
  `BiPredicate<HttpResponse<?>, byte[]>` — the client reads the body itself and
  passes it alongside the response.
- PIT silently discards classpath roots whose path contains the string
  "pitest" — never name directories that (plugin already handles this).
