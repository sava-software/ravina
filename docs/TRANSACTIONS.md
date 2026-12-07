# Transactions: decisions and invariants

Design decisions in `ravina-solana`'s `transactions/` package, each with what was measured or
read from source and what not to change. Read this before changing that package or the
commitment the epoch service reads at, and before writing a consumer that handles a
`PublicationException`. [`AGENTS.md`](../AGENTS.md) holds what every task needs.

## Building: SIMD-0385 v1

Ravina builds SIMD-0385 v1 transactions only (sava `TxBuilder`): no address lookup tables, and
the compute unit limit, loaded accounts data size limit, priority fee and the heap size a
caller's `TxConfig` requests are ConfigValues, not ComputeBudget instructions. Transactions
handed in by a caller are still signed and published in any format (legacy, v0 or v1).

**Ravina-built transactions are SIMD-0385 v1.**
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

## Settlement

**A confirmed or finalized transaction is settled; settled state is read at finalized.**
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

## The expiry verdict

**A missing status is "never landed" only from a node that reports having finalized past the transaction; where a server does not report it, only behind the 32-block buffer.**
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

## A signature subscription made late

**A signature subscription registered after the transaction confirmed is still notified,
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

## The monitor's durations

**`TxMonitorConfig`'s durations are budgets inside the block hash window, not rate limits.**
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

## One signature queued twice

**One signature queued twice shares one future.** The commitment monitor's pending map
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

## Sends, failover and resends

**Sends are charged, not paced; a failed first send fails over once; resends decline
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

## A monitor that stops

**A monitor that stops fails its pending futures; a pass that fails does not stop it.**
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

## A call's verdicts

**After a send, a call ends without a result only with a `PublicationException`, built by the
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
