# Mutation-testing baseline & triage policy

Each `pitest<Suite>` run is finalized by `pitest<Suite>Verify`, which diffs the
run's unkilled mutants (`SURVIVED` and `NO_COVERAGE`) against the accepted
baseline in `<suite>-accepted.csv` and **fails on anything new**. That file
opens with `!sava-hardening-baseline-schema,1`; rows are
`class,method,mutator,STATUS` with `# <family-label>` and `# line N` as
trailing comments. The full process contract is sava-build's `HARDENING.md`,
and `./gradlew hardeningHelp` prints the installed task surface;
`./gradlew qualityGate` runs every suite plus the unit tests, and
`./gradlew :hardeningCertifyAll` is the pre-release check — freshly observed,
provenance-bound, strictly audited, and run locally before deciding to release
(CI deliberately runs only `check`; neither is a per-commit gate).

A new unkilled mutant has exactly three legal outcomes:

1. **Kill it** — add or strengthen a test. Prefer asserting the property the
   mutant breaks (epoch estimate arithmetic at an explicit `now`, skip-rate
   math, the capped v1 priority fee decoded from the wire) over restating the
   implementation.
2. **Refactor** — restructure so the mutant cannot exist.
3. **Accept it knowingly** — add reviewed rows with
   `pitest<Suite>BaselineUnion` and update their arguments below in place.
   Reserve `pitest<Suite>BaselineUpdate` for a first seed or a reviewed complete
   rewrite. Name the property, independent oracle and condition that invalidates
   each acceptance; a harness limit must name the missing capability, never
   merely "hard to test".

Baseline keys are line-less (`class,method,mutator,STATUS`); lines ride as
`# line` tags that are review metadata only, so edits above a mutated method
churn nothing. A key unkilled at a line no tag names draws the line-drift
advisory — re-read the family argument here (the code the acceptance argues
about moved, or a new mutant sits under an old acceptance), then refresh the
tag with `pitest<Suite>BaselineRetag`.

The licensed engine generates fewer mutants (below). The following
`epochService` acceptances were retired on 2026-10-24 after matching fresh,
history-free solo/gate previews and guarded `BaselinePrune` observations:

- `epochService` `EpochInfoServiceImpl.checkCycle` `EQUAL_IF`
  (`# fetch-disjunction-converging`) and `ORDER_IF` (`# idle-spin-only`).
- `epochService` `EpochInfoServiceImpl.getAndSetEpochInfo` `EQUAL_IF`
  (`# stats-recompute-guard`, two rows).

ArcMutate subsumed those accepted operands; the generated siblings at their
keys are killed. Their absence is not a new test kill. A certificate or engine
change requires a reviewed `BaselineRebase` and fresh triage of any returning
mutants, rather than reusing these dormant acceptances.

`catchAll` held one such row until 2026-08-12,
`LookupTableCacheMap.getOrFetchTables` `ORDER_IF`, kept as insurance against a
run made without `com.arcmutate:base`; it was pruned with twelve rows the
websocket rewrite had left dead, and the class itself went with the lookup-table
code on 2026-09-24.

**Rows naming removed code, pruned 2026-09-24.** Ravina stopped building v0
transactions and dropped the lookup-table code, which left four `catchAll` rows
(`CachedAddressLookupTable.read`, two `LookupTableCacheMap.getOrFetchTables`,
`TransactionProcessorRecord.lambda$transactionFactory$3`) and one `config` row
(`TableCacheConfig$Builder.parseProperties`) matching no mutant. Once the
records were rebased onto PIT 1.30.0 the same day, each suite ran the guarded
selective `pitest<Suite>BaselinePrune` protocol over exactly those keys: two
matching history-free previews, then the write-boundary run.

See `../../ravina-core/config/pitest/README.md` for the measured note on
timeout-detected mutants differing between single-suite and multi-suite runs.

## Committed toolchain provenance

Each suite commits a provenance pair beside its baseline —
`<suite>-pitest-version` and `<suite>-pitest-toolchain.tsv`, the latter binding
PIT, the JUnit plugin, an ordered tool-classpath hash, the ArcMutate base
version and the certificate's hash and expiry. Only the plugin's named tasks
write them; never hand-edit either, and exactly one of the pair present is
*torn* provenance that fails closed — this repo's state on adoption, so every
suite here was repaired with `pitest<Suite>BaselineRebase` on 2026-08-04, the
only path that adopts a PIT/ArcMutate/certificate/toolchain change (`fees`,
which keeps no baseline, had a leftover orphan stamp that rebase removed), and
rebased again on 2026-09-24 when the plugin moved PIT to 1.30.0 and
`com.arcmutate:base` to 1.7.2, and on 2026-11-10 when it moved them to 1.30.2
and 1.7.3. The root's committed `arcmutate-licence.txt`
(OSSS, expires 15/08/2027) puts `com.arcmutate:base` on PIT's tool classpath for
every module, which *shrinks* the mutant population — licensed vs
certificate-absent, measured 2026-08-04 under PIT 1.25.9 and base 1.7.1: `epoch`
114/120, `alt` 57/67 (suite retired 2026-09-24), `formatting` 43/45, `fees`
20/22, `config` 129/132, `epochService` 95/105, `catchAll` 696/750. All but one
of those removals is a `RemoveConditionalMutator_*` sibling ArcMutate subsumes;
the exception is a single `NullReturnValsMutator` in `catchAll`. The 2026-09-24
observations under that toolchain, after the slot-time work of 2026-08-13 and
the v1 change, were `epoch` 122, `formatting` 43, `fees` 57, `config` 110,
`epochService` 104 and `catchAll` 725 licensed; the certificate-absent side was
not re-measured. The 2026-11-10 move changed no population: every suite's
mutants and their statuses were identical to a run of the same sources under PIT
1.30.0 and base 1.7.2 (`epoch` 122, `formatting` 43, `fees` 58, `config` 110,
`epochService` 104 and `catchAll` 1071 on that day's sources), and the
certificate-absent side was again not re-measured.

## Audited timeout sets (`<suite>-timeouts.csv`)

Per the `AGENTS.md` rule that a new `TIMED_OUT` mutant is a reviewer stop, each
suite with timeout-detected mutants carries a membership file the verify audits;
a timed-out mutant outside it is a warning to stop on. Members and their
structural causes below — line numbers name the code each argument is about (the
audit key is line-less, so a *new* mutant inside an already-listed
method+mutator draws no warning; re-read the argument when the named line
changes). Seeded 2026-07-27 from a full `qualityGate` observation that matched
the prior run's population exactly.

**catchAll**
- `LookupTableCacheMap.getOrFetchTables` `MathMutator` (retired 2026-08-05, when
  its hand-written bitset cursor became a stream) and
  `LookupTableCacheMap.refreshStaleAccounts` `ConditionalsBoundaryMutator` (the
  batching loop's exit admitting an empty batch forever) — **retired
  2026-09-24 by removing the class** with the rest of the lookup-table code,
  when ravina moved to building SIMD-0385 v1 transactions only. The
  `refreshStaleAccounts` membership row was removed by hand: its coordinate
  cannot recur, and no writer retires a member whose class is gone.
- `TxCommitmentMonitorService.lambda$tryAwaitCommitmentViaWebSocket$1`
  `NakedReceiverMutator` (dropping the finalization subscription's
  `.orTimeout(...)`, which left that future waiting forever; the 1 `TIMED_OUT`
  the NAKED_RECEIVER trial table records) — **retired 2026-09-24 by removing
  the finalization stage**, when a confirmed transaction became settled. Its
  membership row was removed by hand once a fresh history-free run no longer
  generated the mutant.
- `TxCommitmentMonitorService.validateResponseAndAwaitCommitmentViaWebSocket:115`
  `EQUAL_IF` — **retired 2026-08-05.** Forcing the `txResult == null` route
  makes a rejected transaction await the websocket anyway. That was only ever
  a wait because `aRejectedTransactionIsNotAwaitedOverTheWebSocket` awaits
  `FINALIZED` while standing only a `CONFIRMED` notification by, so the
  wrongful await blocked instead of returning. Both commitments now stand by:
  the mutated route returns an error-free result, which the test's
  `BlockhashNotFound` assertion rejects outright, and the unmutated route
  still short-circuits before subscribing. `KILLED` on a history-free run.
- `BaseTxMonitorService.run` — its tests end the monitor loop only when
  `processTransactions` throws an `InterruptedException` (the recording
  monitor's stop, which is the shutdown signal; since 2026-10-30 a
  `RuntimeException` out of a pass is ridden out, and only
  `MAX_CONSECUTIVE_FAILED_PASSES` in a row end the loop, which the loop tests
  count rather than time), and the loop is infinite by design, so a mutant
  that keeps the loop from calling it has no finite completion. `EQUAL_ELSE` on the `pendingTransactions.isEmpty()`
  guard skips the batch on every pass, and `VoidMethodCallMutator` removes
  the `processTransactions` call itself (the same key's removal of the work
  lock's unlock is not a member: the tests that assert the lock free after the
  loop kill it, `theRunLoopReleasesTheWorkLock` among them, in whichever order
  PIT runs them, because since 2026-12-13 the floor probe `parkedOnFloor` no
  longer blocks on a lock the ended loop still holds, which had timed the
  mutant out when `aWakeDuringAPassIsNotLostToTheFloor` ran first and its
  probe asked for that lock; and its removal of the failed-pass log survives
  under the key's existing `# log-removal` row; see that family).
  The `EQUAL_IF` member predates the
  2026-09-24 inversion of that guard, when it was the mutant that read the
  queue as empty; it now forces an empty batch through, which
  `anEmptyQueueIsNotPolled` kills, so it stays in the set only until the
  quiet-run protocol retires it.
- `TxExpirationMonitorService.lambda$processTransactions$1` `EQUAL_IF` and
  `NullReturnValsMutator` — **expected quiet since 2026-10-30**: the test
  `FakeRpcClient` throws synchronously past a bound of reads of any kind,
  which escapes the courteous call's retry and fails the test, so a poisoned
  read is now killed by count rather than detected by the watchdog; the
  members stay until the quiet-run protocol retires them. Their argument:
  both poison the composed poll, epoch info then statuses since 2026-11-11
  and block height then statuses before
  (the `EQUAL_IF` deletes the `earliestGate != null` empty-batch guard,
  NPE-ing the gate comparison; the `NullReturnValsMutator` nulls the lambda's
  future, NPE-ing `thenCompose`), and a failing courteous call is retried
  forever, so the poison is only observable as a timeout.

**epochService**
- `EpochInfoServiceImpl.awaitInitialized:137/141` `VoidMethodCallMutator` —
  one line-less key, two mutants: removing `initializedCondition.await()`
  (line 137) turns the not-initialized wait into a spin that never observes
  the signal, and removing `lock.unlock()` (line 141) leaves the service
  lock held so the next locker deadlocks. Both only observable as timeouts.
- `EpochInfoServiceImpl.getAndSetEpochInfo:88` `MathMutator` — **retired
  2026-08-05.** Corrupting the round-trip midpoint (`-`->`+` yields an absolute
  epoch-millis sample; `>>`->`<<` quadruples the correction) is straight-line
  arithmetic: nothing downstream loses a completion guarantee, and
  `theSampleIsStampedAtTheMidpointOfTheRoundTrip` pins the stamp inline. It
  only ever reached the watchdog through `aParkedLoopWakesOnTheProductionFetchSignal`.
  Bounding that test's spin helper was not enough — it came back under
  `hardeningCertify` on 2026-08-06, the fourth recurrence at this coordinate,
  because the real cost was not the spin: the test drove the whole `run()` loop,
  so every mutant in the cycle interior re-paid a spawned thread's scheduling
  and a `join` that only returns when the loop stops. The test now seeds the
  cycle inline and parks exactly **one** `checkCycle(cycle, true)` on its own
  thread. It still proves the property it owns — a production `fetchEpochNow()`
  signal wakes a real parked waiter — while the interior it used to re-run is
  covered inline by `fetchEpochNowPacesTheRefetchByOneSlot`. Treat this as the
  worked example of the rule: a load flip is harness debt, and the debt is
  whatever the covering test makes PIT repeat per mutant.

## Status

No untriaged debt: every accepted entry has a reason below. `fees` is fully
killed — zero accepted entries.

The `catchAll` suite is the module's safety net — it targets
`software.sava.services.solana.*` and excludes what the focused suites already
own, so a **new class is mutated by default**. It exists because the previous
allowlist targeting silently exempted 31 of the module's 42 classes: all of
`transactions/` bar one, the vendored `helius/` client, the ALT cache, the
websocket manager and the epoch service. Only **2** mutants in those 31 classes
were being killed. Adding the suite surfaced 728 unkilled mutants; 621 are now
killed. If an exclusion goes stale the class is merely mutated twice — slow,
not blind, which is the safe direction to fail.

The main-source bugs found while writing these tests are listed, with how each
surfaced, in `../../HARDENING.md`, "Bugs the effort has found".

## What PIT's conditional-mutator labels mean here

Settled empirically rather than assumed, by hand-forcing each branch and
running the suite:

- `RemoveConditionalMutator_*_IF` — the condition is forced **true**.
- `RemoveConditionalMutator_*_ELSE` — the condition is forced **false**.

Verified on `PriorityFeeRequest.serializeParams` (forced true → 5 failures,
forced false → 0) and on the since-removed `CachedAddressLookupTable.read`
(forced true → 6 failures, forced false → 0). Both baselines carry the `_ELSE`
row as `SURVIVED`, which matches. Reasons below are written against this
meaning; no row needs swapping.

Rows labelled `# else-direction-noop` are this shape's family: forcing the
condition **false** converges to the behaviour the tests already pin (the
skipped branch was an optimisation or an early-out whose fallback computes the
same result), while the forced-**true** sibling at the same coordinate is
killed. Site: `EpochInfoServiceImpl.checkCycle` (`epochService`).

## Mutator set: the experimental BigDecimal/BigInteger trial

`MathMutator` rewrites primitive arithmetic opcodes, so `BigDecimal` and
`BigInteger` math — which is method calls — is invisible to `STRONGER`. This
module has both: the priority-fee cap in `SimulationFutures.priorityFeeLamports`
(formerly the legacy `capCuPrice`), block-height arithmetic in the tx monitors.
Trialled 2026-07-21 per suite, enabling only what fires:

| Suite | `EXPERIMENTAL_BIG_DECIMAL` | `EXPERIMENTAL_BIG_INTEGER` | Enabled |
|---|---|---|---|
| `fees` | 1 mutant, killed (re-measured 2026-09-24 on the v1 cap's `min`) | 0 | `BIG_DECIMAL` |
| `catchAll` | 0 | 3 mutants, all killed | `BIG_INTEGER` |
| `epoch` | — | 2 mutants, all killed (trialled 2026-07-26) | `BIG_INTEGER` |
| others | 0 — confirmed by the 2026-07-26 full trial run | | — |

All six new mutants were killed by tests written under `STRONGER` that had
never seen these operators, so enabling them added coverage without adding a
single accepted entry. Recorded so the omitted mutator in each suite reads as
measured rather than forgotten.

The `epoch` row is a correction: the 2026-07-21 trial recorded "others: no
big-number arithmetic", but `Epoch`'s unsigned block-height delta
(`heightDelta`, `estimatedBlockHeightGivenSlotEstimate`) has been `BigInteger`
`subtract`/`add` all along. The plugin's mutator-blindness scan (sava-build
21.5.14) flagged it on the first `pitestEpoch` run under that version;
`pitestMutatorTrial -PtrialMutators=EXPERIMENTAL_BIG_INTEGER` then fired 2 of
2 killed there and re-confirmed `catchAll`'s 3 and zero everywhere else.

## Mutator set: the `EXPERIMENTAL_NAKED_RECEIVER` trial

A fluent call returning its receiver type is an expression, invisible to
`VoidMethodCallMutator` — builder chains, `Duration.truncatedTo`,
`CompletableFuture.orTimeout`. Trialled 2026-07-22 per suite (shared
`HARDENING.md` protocol: enable only what fires, record the numbers):

| Suite | Fired | Outcome | Enabled |
|---|---|---|---|
| `catchAll` | 61 | 56 killed (3 by new tests/seams: the `LoadBalanceUtil` `httpClient` wiring, the `WebSocketManager` factory prototype via a package-private seam), 4 accepted (below), 1 `TIMED_OUT`. On 2026-09-24 the two websocket-fallback acceptances became kills and were pruned, and the `TIMED_OUT` member was retired with the finalization stage | yes |
| `epoch` | 9 | all killed — two `logFormat` truncation kills needed non-minute-aligned inputs; the exact-minute test data had made truncation a no-op | yes |
| `fees` | 5 (2026-07-22); 7 (2026-09-24); 8 (2026-11-01) | all killed. In 2026-07 the surviving `createTransaction` prepend was a real gap — the existing test never looked at the returned transaction's instructions. After the move to v1 ConfigValues the 7 were the recipe's five `TxBuilder` calls, the simulation's `setPriorityFeeLamports(0)` and the fee cap's `BigDecimal.min`; the v1 configuration added the recipe's `heapSize` call, the eighth | yes |
| `config` | 4 | all killed | yes |
| `epochService`, `formatting` (and `alt`, retired 2026-09-24) | 0 | — | no |

## Triaged equivalent mutants (accepted with reasons)

**Logging removals** `# log-removal` — `logger.log(...)` `VoidMethodCallMutator` removals:
log output is not part of any behavioral contract. The websocket entries include the warning for
a terminal `connect()` return, the warning carrying an exceptional attempt's throwable, the close
callback's warning, and the connection-open `INFO` in `markOpen`; the error callback's warning is
not one, since the lost-claim test above asserts it is the one record written. The transactions entries include the
warning `TxCommitmentMonitorService.tryAwaitCommitmentViaWebSocket` logs when a signature
notification times out: the await then yields `null` and the polling monitor carries the
outcome, so the line is diagnostic only. Two more in the same class: the `INFO`
`processTransactions` logs when a resend is deferred because every send peer is docked, which
since 2026-10-30 ends the pass's resends, so it is one line a pass (the context left untouched
and the pass asking for no more are the observable behaviour, asserted by
`aDeclinedResendLeavesTheContextForTheNextPass` and `aDeclinedResendEndsThePassesResends`),
and the warning `validateResponse` logs
when a failed send is sent again on another peer (the second response, or its failure, is
the outcome the failover tests assert). Three more, since 2026-10-29, record a send that
failed without proof that it never left, which is now awaited where it used to be thrown:
the warning `validateResponse` logs when a failover fails on its way out, the one
`unanswered` logs when an attempt's sends all failed but one may still land, and the one
`processTransactions` logs when a resend fails on its way out. None is the failure's only
record, the line that separates them from the six websocket logs below: each failure is in
the attempt's `SendLedger` (asserted by `aFailoverThatCouldNotBeDispatchedIsAwaited` and
`aResendThatThrowsIsRecordedAndThePassGoesOn`), from which `SendNotAcceptedException` takes
its cause when no send of the attempt was accepted, and the awaited status is the outcome
the "unanswered sends" tests assert. Since 2026-10-30 the stop log in
`BaseTxMonitorService.stop` is one more: the futures it fails and the entries it removes are
the asserted behaviour (`theStopFailsEveryPendingFuture` and the loop tests under "a pass that
fails"), and its level and text are the `# log-text-only` family's. The ERROR `run` logs for a
pass that failed and will be retried took over the key's existing row, which the old loop's
"Unhandled exception" log earned and the 2026-10-30 retag now points at the new line; the
loop tests assert the retry, the count and the stop, never the log. That key is also in the
audited timeout set, for the removal of the `processTransactions` call, and both keys are
line-less, so neither the baseline nor the audit distinguishes the two copies.

Six websocket logs are deliberately **not** in this family and are killed by assertions instead.
What separates them from the connection-attempt and transport warnings that stay accepted: each
reports a failure that reached a caller by a throw before 2026-10-02, or that has no caller at
all, and now reaches nothing but the record, while a connection failure never reached a caller
and its handling is asserted through the backoff it claims and the retry it installs. The failure
of a scheduled wake, reported inside `scheduleRetry`'s completion action, has no caller:
`CompletableFuture` records the action's throwable on a stage the manager discards
(`aWakeFailedByItsBackoffReportsTheManagerClosed`, `aWakeFailedByItsClockReportsThatOnlyAPollReconnects`).
Since 2026-10-02 a failed creation (the builder or the `onNewWebSocket` consumer threw) and an
`Error` out of `connect()` are handled and never rethrown, so their one WARNING, with the
throwable and the disposition (the retry delay, or that the manager is closed, or that a
reconnect was already pending), is the only place the throwable goes
(`aRefusedCandidateIsClosedAndReplacedAfterTheBackoff`, `anErrorFromAReconnectAttemptReplacesTheWrapperRatherThanStrandingIt`
and the close-race tests); the same holds for the warning a condemned wrapper's failing `close()`
gets (`aCandidateWhoseCloseThrowsCannotWedgeTheClaim`), for the retry-policy warning once a
collaborator closed the manager, with nothing thrown to the caller
(`aCreationFailureWhosePolicyFailsClosesTheManagerAndSaysSo`) or with an `Error` rethrown into
the attempt future's completion stage, which the JDK records and discards, so the warning is
the one trace of the manager's end
(`anErrorFromThePolicyInsideTheAttemptsCompletionIsLoggedBeforeItIsLostToTheStage`), and for the scheduler-rejection
warning, which now also covers an `Error` from the scheduler
(`anErrorFromTheSchedulerIsLoggedAndAPollStillReconnects`). Asserting a log anywhere the
behaviour is observable by other means would contradict this family's argument rather than harden
anything.

**Websocket diagnostics-only branches** `# ws-log-only` (`catchAll`) — the boundary and
`ORDER_IF` mutants around `delay >= 0` in the close callback (`accept` with a status code),
`connect`, and `connectionAttemptFailed` only suppress a zero-delay warning or emit one for a
stale `-1` result. The error callback's gate keeps its boundary member only: `delay > 0`
suppresses the warning for a zero delay, which no test of that callback installs, while the
`ORDER_IF` removal there, and `beginFailure`'s return, are not in the family, since a lost
claim's `-1` is asserted by the record it must not write
(`aClaimLostWhileAnotherClaimsPolicyIsPendingRunsNoPolicy`, `onlyRecord` in the collaborator-
failure tests), so emitting a warning for it, or returning a number that passes the gate, is
killed. The same returns inside `applyRetryPolicy`,
which `beginFailure` shares with a failed creation and a connect `Error` since 2026-10-02, are
**not** in this family either: a handled creation failure's one WARNING states its disposition
from that number (a retry delay, or that the manager is closed), so each of those returns is
killed by an assertion on the record.

**Zero-remainder await** `# zero-await-noop` (`catchAll`) — `ConditionalsBoundaryMutator` on
the failed-pass floor loop in `BaseTxMonitorService.run`, `remaining > 0`. At exactly zero
the mutant makes one more `awaitNanos(0)` call. The label names the zero remainder, not the
call, which is not nothing: it hands the work lock off and back, and it throws an interrupt
that arrived between the previous call's return and the check. The forms differ in two
exact-zero interleavings. With an interrupt in that window, the original leaves the loop,
runs one more pass and meets the interrupt at the next `lockInterruptibly`, while the mutant
stops at once. With a `notifyWorker` blocked on the lock as the floor ends, the original
clears the flag first and the wake it then sets skips the next pass's floor, while the
mutant's hand-off lets the wake in before the clear and uses it up on this floor. Every
other remainder, positive or negative, takes the same branch in both. Accepted because no
test can force an exact-zero estimate out of `awaitNanos`, on which both interleavings
rest, so no deterministic test can observe either: not an equivalence claim. Invalidated if
a test ever gains control of `awaitNanos`'s return, or if work that matters once the loop
has ended is ever placed after it in the wait section, which clearing `wakeRequested` is
not.

**Log text or level only** `# log-text-only` (`catchAll`) — mutants that change only what a
log line says, or at which level it is written, where the behaviour beside the log is what
the tests assert. The stop log in `BaseTxMonitorService.stop`: the increment of the count it
prints, the conditionals that choose its level (an error with a cause, a warning when futures
were failed, information for a routine shutdown) and the one that adds "on interrupt". The
futures failed and the entries removed are the asserted behaviour
(`theStopFailsEveryPendingFuture`, `aQueueAfterTheStopIsRefused`, and the loop tests under "a
pass that fails"); no test reads the log.

**Memory fence** `# memory-fence` (`catchAll`) — `VoidMethodCallMutator` on
`VarHandle.fullFence()` in `BaseTxMonitorService.stopping`. The fence orders the stop's
volatile store of `stopped` before the drain's plain reads of the map's nodes, against the
install side's CAS and volatile read, so that of two sides that each store then load at least
one sees the other's store; the `stopped` field's javadoc holds the argument. The reordering
it prevents is one the memory model permits, needs a compiled `stopping` on a weakly ordered
CPU, and cannot be provoked by a test, so nothing observes the mutant. Not an equivalence
claim: the mutant removes an ordering the invariant rests on. Invalidated if the drain ever
reads the map through volatile or acquire accesses that order themselves.

**Exact-zero retry deadline** `# retry-deadline-zero` (`catchAll`) — changing the
`remainingNanos <= 0` boundary at exactly zero reaches the rounding expression instead of its
fast return. That expression converts zero nanoseconds to zero milliseconds and returns the same
zero-delay scheduler wake; negative and positive remainders retain their original branches.

**Overlapping websocket ownership guards** `# ws-ownership-overlap` (`catchAll`) — the surviving
directions remove one condition already implied by another locked state, identity, or generation
check. A manager drive is the only path that can install a connect future; registration's
`CREATING` claim implies both websocket slots are empty; publication retains the exact creating
candidate unless `close` atomically clears it with the state (both steps keyed to
`createAndConnect` since the lock is taken by hand there, 2026-10-05); one retry sequence has
only one installing scheduler call; and an installed retry token exists only while `BACKING_OFF`. The
opposite branch directions, which reject or admit work without those authoritative checks, are
killed by the reentrant and stale-predecessor tests.

Every row in this family is an argued equivalent. The `webSocket != current` guard on the
connect-attempt installation is **not** one of them: it is a real ownership guard, and it is
killed. Serializing the shared JDK builder closed the interleaving its covering test used to
arrange, so the claim moved to the package-private
`WebSocketManagerImpl.installConnectAttempt` seam, which lets
`aPredecessorConnectCannotInstallItsFutureIntoAConnectingSuccessor` stage the meeting from inside
the off-lock gap where neither thread holds a lock. Accepting a real guard under an equivalence
label would have made deleting it ratchet-invisible, which is exactly what the acceptance policy
at the top of this file forbids.

**Websocket terminal-state invariants** `# ws-terminal-invariant` (`catchAll`) — after the first
manager `close`, every resource field it captures is cleared, so forcing a later close past the
`CLOSED` return and through the same capture-and-clear step still captures four nulls, cancels
and closes nothing, and writes what is already written. Invalidated if `close()` ever writes
anything but those fields and the state, or if a field it clears is written again after
`CLOSED`. The step is keyed to `close` since the lock is taken by hand there (2026-10-05); the
comparison that keeps a candidate from being closed through both slots is killed now, since
the null guard before it is what the mutator reaches.

**Detached-state normalization only** `# state-normalization-only` (`catchAll`) — after a terminal
wrapper is detached, `webSocket` is null. The same accessor immediately takes the creation path
from `NEW`, `CONNECTING`, or `OPEN`; preserving `BACKING_OFF` is the only behavioral branch and is
unchanged. Assigning `NEW` therefore normalizes the internal state name without changing the
candidate created, the backoff deadline, or any return value.

**Redundant null-guard assignment** `# null-guard-noop` (`config`, `formatting`) — builder
`parseProperties` guards of the shape `if (x != null) this.field = x;`:
forcing the branch assigns null over an already-null field on a fresh
single-use builder, and `create()` null-coalesces the default either way.
Sites: `EpochServiceConfig$Parser`, `TxMonitorConfig$Parser`,
`HeliusConfig$Parser`, `ChainItemFormatter$Parser`.

**Return-value-only mutation of a delegating predicate** `# delegating-return` (`config`) —
`HeliusConfig$Parser.test` `BooleanTrueReturnValsMutator` on
`return super.test(...)`: the call still executes with its side effects and
its unknown-field throw, and `super.test` only ever returns true.

**Fast path returning the same value** `# same-value-fast-path` (`formatting`) —
`ChainItemFormatter.commaSeparateInteger` `len <= 3` → `len < 3`. Verified by
tracing len == 3: the separation loop writes indices 3, 2, 1 of a 4-char
buffer, exits with `j == 1`, and returns `new String(sep, 1, 3)` — exactly the
input. The guard is an allocation-avoiding shortcut, not a correctness check.
Also verified by differential sweep (2026-07-21): both variants agree on every
input length 0..40 — zero differences.

The `alt` suite's two families, `# set-cover-invariant` and
`# min-score-threshold`, argued the greedy lookup-table scoring in
`ScoredTable`/`ScoredTableMeta`; they were retired with the suite and its records
on 2026-09-24.

**Duplicated computation** `# duplicated-computation` (`epoch`) —
`SlotPerformanceStats.calculateStats` routing a single sample through the
general path yields the identical record (middle = 0, min = max = median,
stddev 0).

**Whole-collection shortcut over an internal copy**
`# whole-collection-shortcut` (`catchAll`) — guards of the form
`to - from == size` that choose between the collection itself and a
`subList`/`copyOfRange` of the whole thing: the accounts-map overload of
`BaseBatchInstructionService.batchProcess`. Both branches yield equal contents,
the keys the batch factory is given and the keys
`BatchProcessException.failedAccounts()` names, and equal contents are all
either promises. Reference identity is observable: `failedAccounts()` is a
`List.copyOf` of the factory's argument, which returns the whole-collection
list itself unchanged, so in that branch it is the very instance the factory
received, where the mutant gives the factory a `subList` and names a fresh
copy, and `assertSame(factoryArg, thrown.failedAccounts())` would kill it.
Such a test would pin an identity nothing promises, so the acceptance stands on
equal contents; it is invalidated by a contract that promises the factory's
own list back, or a caller that comes to rely on it. (The same guard in the
instruction-list overload *is* killed — there a caller-supplied list makes
`assertSame` meaningful.)

**Forwarding a future to itself is a no-op** `# self-forward-noop` (`catchAll`) —
`TxExpirationMonitorService.addTxContext` forwards the entry's outcome to the newcomer only
when the entry is a join of the two waiters (`successor != txContext`); when the newcomer
itself took the entry, forcing that condition true chains the newcomer's future to itself, and
`whenComplete` on a completed future followed by `complete` on the same future changes nothing.
The tests assert the waiters' outcomes, which are identical either way; the condition saves
one dead callback, not a behaviour.

**Single-element join is the identity** `# single-join-identity` (`catchAll`) —
`PriorityFeeRequest.serializeParams(List, int)` and `serializeRecommendedParams(List)`
`_ELSE`, i.e. forcing the `String.join` branch: joining a one-element list returns
that element, exactly what the `getFirst()` branch returns. The `_IF` direction is
killed.

**Capacity hints** `# capacity-hint` (`catchAll`) —
`HeliusJsonRpcClient.getProgramAccounts` `MathMutator` on the `StringBuilder`
pre-size expression: allocation shape only, identical output.

**Both branches build the same record** `# same-record-branches` (`catchAll`) —
`BaseInstructionService.processInstructions`, `if (error != null)`: forcing the
error branch with a null error records the same `SETTLED` attempt and calls
`createResult(..., null, sig, formattedSig, attempts)`, which is the record the
else branch already produces, attempts included. Only the log line differs. It
holds while both branches record the one attempt built above them and pass the
same list: a branch that computed anything the other does not would make the
mutant killable.

**Running-minimum boundaries** `# running-minimum` (`catchAll`) — `<` → `<=` on
a running minimum (`TxExpirationMonitorService.processTransactions`, the
earliest-gate scan): the equal case reassigns the value already held.

**Restating the builder default** `# restating-default` (`catchAll`) — `NakedReceiverMutator` on
`WebSocketManager.createManager`, the URI factory's `.commitment(Commitment.FINALIZED)`.
The resolved sava-rpc builder (25.13.4, through the BOM) initialises its
commitment field to `FINALIZED` (`SolanaRpcWebsocketBuilder`, read from its
sources jar), so dropping the call leaves the identical prototype state, and
`theUriFactoryConfiguresAFinalizedPrototype`, which asserts the prototype's
commitment through the builder's getter, passes either way. The explicit call
stays because the default lives in another repo and is not a contract. The
row was first accepted while the call and the builder both said `CONFIRMED`,
**retired 2026-10-25 through the selective prune protocol** (two matching
history-free previews, then `pitestCatchAllBaselinePrune`) when
`createManager` moved to `FINALIZED` while sava-rpc 25.12.0 still defaulted
to `CONFIRMED`, which made the call load-bearing, and re-accepted on
2026-10-29 once 25.13.0's default matched it. It is invalidated when a
resolved sava-rpc builder defaults to anything but `FINALIZED`: the factory
test then kills the mutant, and the row is retired the same way.

## Uncovered by testing convention (accepted, and *not* an equivalence claim)

These are `NO_COVERAGE`: no test executes the line, so nothing has been
observed about the mutant's behaviour and calling it "equivalent" would be a
claim we have not earned. They are accepted because the convention says not to
test this shape, which is a coverage decision — a different thing.

**Wall-clock delegates** (`epoch`) — *closed 2026-07-23: all eight rows
killed.* The group used to be accepted as a coverage decision ("testing the
delegates would pin the system clock"), but that conflated two things: the
arithmetic, which the explicit-`now` overloads pin exactly, and *delegation* —
that the no-arg forms feed a real reading into that arithmetic — which nothing
asserted at all. `wallClockDelegatesFeedTheExplicitNowArithmetic` now asserts
delegation with bounds that are not timing tolerances: the epoch under test
ends around the year 29,300, so "remaining is positive", "the slot estimate is
at least the sampled index", and "the height is at least the sampled height"
hold for any clock reading this millennium, deterministically. If a delegate
ever stops delegating (drops a term, calls the wrong overload, returns a
constant), these fail; nothing here can flap short of a machine whose clock
predates the sample origin.

## Not deterministically reachable (accepted, but not "equivalent")

Kept separate on purpose: these mutants *do* change observable behaviour. They
are accepted because the ratchet requires deterministic kills, not because they
are inert. Each would need a genuinely concurrent observer (core's
concurrency block is now fully banked — see
`../../ravina-core/config/pitest/README.md` for the latch and seam
techniques), a controllable clock, or a live socket — and the alternative, a
sleep- or tolerance-based test, flaps the ratchet, which is strictly worse
than recorded debt.

Note this is now a *small* residue. The "deliberately unmigrated, I/O-driven"
note in `AGENTS.md` turned out to describe difficulty rather than impossibility:
`LookupTableCacheMap` (97 of 103, since removed), the tx monitor family (148 of
168) and `TransactionProcessorRecord` (69 of 69 at the time) all yielded to
in-memory fakes — a `java.lang.reflect.Proxy`-backed `SolanaRpcClient`, a
scripted websocket, and running the loops synchronously on the test thread. Only
the two classes below retain real debt.

**`EpochInfoServiceImpl`** — still the largest single block. The
*log-text-only* group that used to dominate it is gone: `logEpoch` both
formatted a message and logged it, and returned its own argument, so eleven
branch-selection and arithmetic mutants were unkillable purely because their
only consumer was a string. Extracting a pure `epochLogMessage(previous,
latest, now)` and moving the `logger.log` to the call sites killed all twelve.
See "A cluster on logging is a design signal" in `../../HARDENING.md`.

What remains, verified by hand-applying each mutant:
- *The concurrency-blocked debt is gone* (2026-07-23, in two waves — see the
  concurrency-harness section in `../../ravina-core/config/pitest/README.md`
  for the techniques). The parked-waiter handshake test
  (`initializationReleasesAParkedAwaiterWithThePublishedEpoch`) killed the
  `awaitInitialized` slow path, its lock/unlock removals and `run`'s
  `initializedCondition.signalAll()`. The signal-while-parked test
  (`aParkedLoopWakesOnTheProductionFetchSignal`, whose interior assertions
  moved to the inline `fetchEpochNowPacesTheRefetchByOneSlot` when the
  single-cycle seam landed 2026-08-01) then killed
  what "`fetchEpochNow == true` is not deterministically producible" used to
  excuse: `fetchEpochNow()`'s `signal()`, the pacing gate and its entire
  once-unreachable block (the one-slot sleep math, its `> 0` boundary and
  ORDER mutants, the `clock.sleep`), the mean-per-slot selection at
  initialization (now observable through the pacing sleep), and the
  samples-operand of the fetch disjunction. One handshake row remains:
  `awaitInitialized`'s fast-path `EQUAL_ELSE` (`# slow-path-equivalent`) —
  forcing the slow path when already initialized takes the lock, sees
  `initialized` true and returns the same epoch, a genuine equivalent.
- *Only observable as a longer or shorter `await`* (`# await-pacing-only`):
  the pacing `sleep` feeds only `await(Math.max(mean, sleep))`, and `await`
  is deliberately not clock-routed because it is signallable.
- *The fetch-disjunction remnants*: forcing an operand false
  (`# fetch-disjunction-converging`) still fetches through another true
  operand in the covered cycles. The `now > endsAt` boundary mutant
  (`# idle-spin-only`) matters only when the prior terms are false,
  where nothing advances the test clock. Revisit these acceptances if a
  deterministic idle-wake seam makes those cases observable.
- *Logging removals* on the relocated `logger.log` call sites and the exit
  message — the documented equivalent family.

On 2026-07-23, the 21.5.10 plugin's multiset comparison materialized sibling
mutants the old set-based
compare collapsed — compound conditions and multi-op expressions emit one
mutant per operand at a single PIT coordinate (`class,method,line,mutator`;
the baseline key that indexes them is line-less). Each
sibling was accepted into the family above that already covers its line (the
`sleep` expression feeding only `await`, the fetch disjunction, the
since-retired `getAndSetEpochInfo` stats-recompute guard — `# stats-recompute-guard`,
forcing the `slotStats == null && samplesFuture != null` conjuncts recomputes
the stats from the same completed samples future, which joins to the same
samples and so the same stats); no new behaviour class was introduced. Two of the
six originally materialized here — the pacing-block subtraction and the
fetch disjunction's samples operand — have since been *killed* by the
signal-while-parked harness.

**Retired websocket rows** — the websocket rewrite left twelve `WebSocketManagerImpl`
rows arguing about code that no longer exists, and they were pruned on 2026-08-12:
six ownership guards from the previous manager (`# dcl-recheck`), `resetWebsocket`
(`# log-text-only`), `onPingFailure` (`# log-removal`), the former nullable-scheduler
guard (`# ws-log-only`), two `lambda$connect$0` rows orphaned when the attempt claim
moved into `installConnectAttempt`, and one of the three `accept` `# log-removal`
rows. That last one did not lose coverage: the connection-open log moved to
`markOpen` when the open transition gained its second caller, so its acceptance is
now the `markOpen` `# log-removal` row, and the two remaining `accept` rows were the
close and failure warnings (the failure warning's row left on 2026-10-08, killed; see
`# log-removal`).

**Wall-clock websocket confirmation fallback** — retired 2026-09-24. The family
argued that `CompletableFuture.orTimeout`, which runs on the JVM-global delayed
executor, could not fire in-harness, so its fallback lambda never ran. A zero
timeout fires within milliseconds, though:
`TxCommitmentMonitorServiceTests.anUnansweredSubscriptionIsCancelledAndYieldsNoResult`
drives it with a two-second bound below PIT's watchdog and kills both dropped
stages, and the fallback's warning is an ordinary `# log-removal` row. Two of
the family's rows named the finalization stage that settlement at confirmation
removed.

**Response-tracker wiring needs a live response** `# needs-live-response` (`catchAll`) —
`LoadBalanceUtil.createRPCLoadBalancer` line 19, `NakedReceiverMutator` on
`.testResponse(capacityMonitor.errorTracker())`. The predicate is consulted
only when an HTTP response arrives, and `SolanaRpcClient` exposes no accessor
for it, so building the balancer offline cannot distinguish the drop. The
`endpoint` and `httpClient` wiring on the neighbouring lines *are* asserted
through the client's accessors.

**Loop-unbounding mutants detected only by timeout** (`catchAll`,
`BaseTxMonitorService.run`) — see the note in
`../../ravina-core/config/pitest/README.md`: PIT's timeout detection is
load-dependent here, so these sit in the baseline rather than being trusted as
reliably detected. Where a fake could convert a timeout into a deterministic
failure it was preferred — `BaseInstructionServiceTests` gives its fake
processor a call budget of 32 precisely so eight would-be timeouts fail an
assertion instead.

## `EpochInfoServiceImpl` was migrated to `NanoClock`

It previously read the wall clock directly, which made a block of its mutants
unreachable and made the baseline itself unstable — over six consecutive runs
the unkilled count moved between 106 and 107, with `logEpoch` line 151 flipping
between `NO_COVERAGE` and `SURVIVED`.

It now takes a `NanoClock`: all seven `currentTimeMillis()` reads, the loop's
pacing sleep, and the retry backoff (`SECONDS.sleep`, which is easy to miss
when grepping for `Thread.sleep`) go through it. Results, measured:

- The suite runs in **0.095s, down from 2.055s** — the two retry tests were
  real one-second waits. Because PIT re-runs the suite per mutant, that took
  `pitestCatchAll` from ~80s to ~21s.
- Retry pacing is now assertable: `repeatedFailuresEscalateTheRetryDelayAlongTheFibonacciSequence`
  pins the escalation against the delays the service's own backoff produces,
  killing the error-count mutants that were previously "observable only as a
  longer or shorter sleep".
- Run-to-run variance is **gone**. The last of it was not the clock at all: the
  performance-sample fetch went through `CompletableFuture.supplyAsync` on a
  virtual-thread executor, and the service does not always join that future, so
  the recorded call counts were a race the tests usually won. The harness now
  uses an inline executor. Three consecutive runs produce an identical unkilled
  set, where before the count moved between 106 and 107 with statuses flipping.

The migration by itself killed nothing — it made the class *testable*, and the
tests written against the injected clock then took the block from 45 to 40 and
found a latent NPE (below). What is left is genuinely blocked on threading, not
on the clock. `Condition.await` is
deliberately **not** routed through the clock — it is signallable, so a clock
cannot stand in for it; the handshake mutants that need a second thread parked
in `awaitInitialized` took a concurrency harness instead, and were killed on
2026-07-23 (see "Not deterministically reachable").

Don't hand-edit a baseline: `pitest<Suite>BaselineUpdate` and its siblings
are the only supported writers, and the mutator name they emit is normalised
the way the verify reads it — the package `org.pitest.…mutators.` **and** the
`returns.` sub-package stripped. That normalisation is why hand-editing bites:
a row spelled `returns.NullReturnValsMutator` sits in the file but never
matches, so the entry is reported as new forever.
