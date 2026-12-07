# The websocket manager: decisions and accepted gaps

Design decisions in `WebSocketManagerImpl` (`ravina-solana`), each with what was measured or
agreed and what not to change. Read this before changing the manager, its tests or the
reconnect delay a consumer gives it. [`AGENTS.md`](../AGENTS.md) holds what every task needs.

## The failure-correlation gap

**Known failure-correlation gap in `WebSocketManagerImpl` (accepted; low severity).** One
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

## The reconnect delay

**Give the websocket manager a positive reconnect delay.** A constant zero backoff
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

## The lock is taken by hand

**`WebSocketManagerImpl`'s creation, claim and `close()` steps take the lock by hand and build
nothing; do not fold them back into `locked(() -> …)`.** A capturing lambda or a result record
is an allocation, and one that fails after a step's first write, or while `CREATING` or a
pending claim is held (short of `close()`, only the thread that entered them can leave them),
strands the manager open with nothing retried. No test can provoke an allocation failure, so
nothing fails when the idiom comes back; the rule, and what it does not cover, is stated on the
`lock` field. For the same reason a claim's policy takes what it releases as arguments, not as
a lambda, and installs its deadline inside the guard whose every other way out is `close()`,
and a drive cancels the token it took only after its guarded call.

## Subscribe batching

**Subscribe batching is the caller's builder setting; the manager only carries it.** sava-rpc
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
