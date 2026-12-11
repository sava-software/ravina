# Changelog

## [25.9.4](https://github.com/sava-software/ravina/compare/25.9.3...25.9.4) (2026-12-11)


### Bug Fixes

* **deps:** bump solanaBOMVersion to 25.30.63 ([3decdb5](https://github.com/sava-software/ravina/commit/3decdb5a81df1b54eecaed3d15cad49d957397a5))
* **deps:** bump solanaBOMVersion to 25.30.64 ([d4e9cb6](https://github.com/sava-software/ravina/commit/d4e9cb6a921deba8ee0d6b55a8f25ef9d54e98a2))
* **deps:** bump solanaBOMVersion to 25.30.70 ([0abf6dd](https://github.com/sava-software/ravina/commit/0abf6dd897e52046cb9f4f85f1e5039b5cf2e4e9))
* **deps:** bump solanaBOMVersion to 25.30.71 ([d7ec9f1](https://github.com/sava-software/ravina/commit/d7ec9f1a41c316d481b437ef0a24a1ee66effdb2))
* **deps:** bump solanaBOMVersion to 25.30.73 for google-cloud-kms 2.107.0 ([77ff597](https://github.com/sava-software/ravina/commit/77ff5973058795f8d0cb33dbe583eb65a71c2afa))
* **deps:** bump solanaBOMVersion to 25.30.76 for idl-clients 25.21.0 ([21ab30e](https://github.com/sava-software/ravina/commit/21ab30e03c0c4335935d5105b8c0b4961e958dd9))

## [25.9.3](https://github.com/sava-software/ravina/compare/25.9.2...25.9.3) (2026-11-11)


### Bug Fixes

* **solana:** poll a verified, settled await at finalized ([e44ed9e](https://github.com/sava-software/ravina/commit/e44ed9e5d00cc22ab9fa19e851e413c6f10cacf6))

## [25.9.2](https://github.com/sava-software/ravina/compare/25.9.1...25.9.2) (2026-11-11)


### Bug Fixes

* **solana:** hold an expiry verdict to a node that has finalized past the transaction ([02d77b4](https://github.com/sava-software/ravina/commit/02d77b4fe410ca44b6ad4910413efc8d74a57c20))
* **solana:** read the epoch at finalized by name ([b4d5824](https://github.com/sava-software/ravina/commit/b4d582464c6afc1512a0a8ac3eef4a7ece63f804))

## [25.9.1](https://github.com/sava-software/ravina/compare/25.9.0...25.9.1) (2026-11-10)


### Bug Fixes

* **build:** upgrade to Gradle 9.9 and scope plugin repositories ([75b8d72](https://github.com/sava-software/ravina/commit/75b8d72d386484003fcffdd46de7a8f2cc430e5c))
* **deps:** bump solanaBOMVersion to 25.30.57 for sava 25.13.4 ([e5d1088](https://github.com/sava-software/ravina/commit/e5d1088badc318c09e955f136ce5b47f0785a044))
* **deps:** bump solanaBOMVersion to 25.30.58 ([e633a62](https://github.com/sava-software/ravina/commit/e633a62bc953ed9ef76292c55f40141cef34cc27))

## [25.9.0](https://github.com/sava-software/ravina/compare/25.8.0...25.9.0) (2026-11-02)


### ⚠ BREAKING CHANGES

* **solana:** implementers of TransactionProcessor, InstructionService and BatchInstructionService must implement the new abstract simulateAndEstimate taking a TxConfig last, processInstructions taking one after the instructions, and the two batchProcess overloads taking one after the instructions or the accounts map, while callers of the existing overloads are unaffected. SimulationFutures gains a txConfig component, so its canonical constructor takes seven arguments.

### Features

* **solana:** carry a v1 transaction configuration through simulation and construction ([3d0af80](https://github.com/sava-software/ravina/commit/3d0af808d058ac8c0df99344eb15c3cf48a5a774))
* **solana:** read a 402 as UNAUTHORIZED ([80bac06](https://github.com/sava-software/ravina/commit/80bac06ef33ac1d7e1d279d7aeed137ec4b1675b))


### Bug Fixes

* **deps:** bump solanaBOMVersion to 25.30.50 for sava-rpc 25.13.3 ([333b028](https://github.com/sava-software/ravina/commit/333b028c5794c0c6ea8e7e223c1b7ef96e09f39b))

## [25.8.0](https://github.com/sava-software/ravina/compare/25.7.0...25.8.0) (2026-11-01)


### ⚠ BREAKING CHANGES

* **solana:** the BatchProcessException message states the failing batch's verdict when its cause is a PublicationException, so text matched against "A ... batch failed after N settled." no longer matches then. The constructor is package-private, so no consumer builds one.
* **solana:** TransactionResult gains a last component, attempts, so its canonical constructor takes eleven arguments and a record pattern over it names eleven components; the public ten-argument constructor builds a result with no attempts.
* **solana:** after a send, processInstructions and the batch service built on it end without a result only with a PublicationException. SendNotAcceptedException and TxMonitorStoppedException now extend it; OutcomeUnknownException carries a wrong-signature answer, a weaker-settings queue, a forwarded monitor failure, a failure between a send and its verdict, and, with verifyExpired false after an attempt whose status was only missing, a hook, signing or simulation failure on the rebuild, which used to propagate bare. TxMonitorStoppedException is thrown as a per-call instance whose cause is the loop's failure, not the monitor's instance. The removed accessors are SendNotAcceptedException's expiryVerified, sig and attempted, and TxMonitorStoppedException's sent, sig and lastValidBlockHeight, with its argumentless constructor and refusedAfter; mayStillLand, landable, landableUntil, attempts and reason replace them. The messages of both types change. Neither type is Java-serializable any longer: both hold a list of TxAttempt, and neither TxAttempt nor SendLedger.Reading nor the SendFailure records are Serializable, Refused holding an OptionalInt and OptionalLongs; nor are the new verdict types, as BatchProcessException has not been since 25.7.0.
* **solana:** a send that never left is thrown by TxMonitorService.validateResponse as SendNeverLeftException, a PublicationException, where it was a plain RuntimeException, with the same cause and suppressed failure, except that two sends failing with one instance carry it as the cause alone. The firstFailure and lastFailure components of SendLedger.Reading are SendFailure, whose failure() is the Throwable they returned, and the record gains a failures component, so its canonical constructor takes five arguments.

### Features

* **solana:** end every call that sent with one sealed PublicationException, built by the call ([85b26e1](https://github.com/sava-software/ravina/commit/85b26e16132d6737ee649bbdccc0612ba2192380))
* **solana:** name the attempt a verdict is about with lastAttempt() ([b2fe243](https://github.com/sava-software/ravina/commit/b2fe243f0c9412cb24fcb2c6d6e722b7273b9514))
* **solana:** name the call's attempts on every TransactionResult ([45debdb](https://github.com/sava-software/ravina/commit/45debdb2bd1dd20b880fba8dabf9588767f55c39))
* **solana:** name the failing batch and its verdict on BatchProcessException ([7cef042](https://github.com/sava-software/ravina/commit/7cef042a3d49ee88283150a7a35554be9f28432c))
* **solana:** read sava-rpc's typed HTTP statuses into SendFailure ([253c2c0](https://github.com/sava-software/ravina/commit/253c2c0c80908863f1c3796bfedcf16d5930fece))
* **solana:** throw a send that never left as SendNeverLeftException, and classify failed sends ([40d4e5f](https://github.com/sava-software/ravina/commit/40d4e5f27162d3ff691a810d3ccd9f87dd24a434))


### Bug Fixes

* **core:** escape every character JSON requires in webhook messages ([0334781](https://github.com/sava-software/ravina/commit/033478148995c37955420d8144ef8716e59fa992))
* **core:** restore the interrupt status when a Call wrapper rethrows an interrupt ([715f419](https://github.com/sava-software/ravina/commit/715f419daa408a109845db2bdf1d4f902f215c26))
* **deps:** bump solanaBOMVersion to 25.30.48 for sava-rpc's typed HTTP failures ([833938f](https://github.com/sava-software/ravina/commit/833938f5db763e54d0f395104c3177438754a23b))
* **solana:** end a batch call instead of shrinking it while an earlier attempt may still land ([29fab7c](https://github.com/sava-software/ravina/commit/29fab7c79109869956ae6bc2c25f04d4701da7b1))
* **solana:** let only the call's own verdict pass its guard, and pin the sava-rpc refinement ([a50f79b](https://github.com/sava-software/ravina/commit/a50f79b3d9e47e49921f8dd620a390384e3fc92b))

## [25.7.0](https://github.com/sava-software/ravina/compare/25.6.7...25.7.0) (2026-10-31)


### ⚠ BREAKING CHANGES

* **solana:** the future TxMonitorService.queueResult returns can now complete exceptionally, with TxMonitorStoppedException, when the monitor's loop has stopped while the signature was pending or had stopped before the queue; it never did before. InstructionService.processInstructions throws that exception, unwrapped, instead of waiting for good, and refuses a call made after the stop before it sends, with sent() false; BatchInstructionService.batchProcess wraps it in BatchProcessException with the settled results. A caller that catches RuntimeException and retries must exclude it: a transaction with sent() true may still land. TxMonitorService gains a default stopped() that reports false, so implementers keep compiling, and a status read answered with another number of statuses than asked now fails inside the read and is retried, where it threw out of the monitor. A RuntimeException out of a monitor pass no longer ends the loop; MAX_CONSECUTIVE_FAILED_PASSES in a row do, and a subclass of BaseTxMonitorService whose processTransactions threw to stop the loop must throw InterruptedException instead.
* **solana:** BatchInstructionService.batchProcess wraps an exception out of a batch, checked or not, from its slicing and, in the accounts overload, its batch factory through its processing to the removal of its accounts from the map, in a BatchProcessException, with the original failure as its cause and the settled batches' results in settled(), where it threw the original failure; a caller that caught a specific type, SendNotAcceptedException among them, unwraps getCause(). The instruction overload's up-front refusal of a ComputeBudget instruction, an interrupt and an Error are thrown as before. BaseBatchInstructionService, and so BatchInstructionService.createService, refuses a batch size or reduce size below one with IllegalArgumentException, and a batch of one over a v1 limit is returned as a result whose error is SIZE_LIMIT_EXCEEDED, where the batch size used to shrink below one.
* **solana:** InstructionService.processInstructions and the batch service built on it throw SendNotAcceptedException when an attempt's status settles as not landed and no send of that attempt was answered with its signature, where the previous commit rebuilt or returned EXPIRED at the cap, including at maxRetriesAfterExpired 0 or 1. TxMonitorService gains two abstract methods, validateResponse(SendTxContext, String, SendLedger) and the seven-argument queueResult, so an implementer compiled against the old interface gets AbstractMethodError when ravina calls them. The two-argument validateResponse, the six-argument queueResult and the four-argument validateResponseAndAwaitCommitmentViaWebSocket become defaults, and processInstructions calls the five-argument combined method and the seven-argument queueResult, so an override of the older forms no longer governs it. A TxPublisher must return non-null send futures.
* **solana:** TxMonitorService.validateResponse now returns null, as for an accepted send, for every send failure except a preflight rejection, which it still returns as the result, and a connection that never formed (refused, unresolved or timed out while connecting): a failure a server answered, a 429, 401, 5xx or other JSON-RPC error included, is no longer thrown, and neither is a timeout, the response deadline, a reset or closed connection, a TLS handshake failure, an unreadable response or a send that failed while being dispatched. InstructionService.processInstructions and the batch service built on it then await that send like an accepted one, its resends paced by the send peers' docks, and return its settled result, or, with verifyExpired true, EXPIRED once each attempt's block hash window and the settle buffer have passed, about 37 s per attempt at 200 ms slots; with verifyExpired false the first missing status still rebuilds at once. A rate-limited send is resent and may still settle, while an unauthorized one fails late. A send that never left is still thrown, wrapped in a RuntimeException, now with the first attempt's failure attached as suppressed when a failover was tried.
* **solana:** TxMonitorConfig.createDefault and the parser fallbacks for omitted fields now pace the monitor for 200 ms slots, a one second polling floor, a three second websocket timeout and a two second resend delay instead of three, five and five seconds. A deployment that relies on the defaults polls at least three times as often while transactions are pending, falls back from the websocket to polling two seconds sooner, and resends about three times as often, each resend claiming the configured sendTransaction call weight against the send peer's capacity. Setting the three durations explicitly keeps the previous floor and websocket fallback, but not the previous first-poll or resend timing: from this release the polling worker is woken by a queued transaction whose last publish is already a resend delay old, which every timed-out websocket await is when the timeout is at least the delay; a pass polls and resends the whole batch, so another transaction's wake can bring a pending resend forward to its delay instead of the next floor, and the wake cannot be configured away. A websocket timeout near the block hash's validity, about 30 s at 200 ms slots, leaves no resend at all; raise it only where resends are not needed, such as a TowerBFT test validator.
* **solana:** ravina settles at finalized instead of confirmed. Every InstructionService and BatchInstructionService processInstructions overload reads its block hash and simulates at finalized, whatever await commitments the caller passes. The transaction monitors read block heights at finalized. Every TxMonitorService websocket await subscribes at finalized unless both its commitments are PROCESSED. No per-call setting keeps confirmed on these paths. TransactionProcessor.simulateAndEstimate and publish still honor a commitment passed to them. The defaults that move to FINALIZED are TransactionProcessor publish and simulateAndEstimate without a commitment, the WebSocketManager.createManager overloads that take an HttpClient and URI, which set the default for every subscription made without a commitment, and the HeliusClient.createHttpClient factories, so HeliusClient.defaultCommitment returns FINALIZED. On an Alpenglow cluster a node publishes both levels for the same root, so settling at finalized waits no extra slots; the commitment sent on the wire and printed in logs does change. Where finalized trails confirmed, settled reads and websocket awaits lag confirmation by about 32 slots, so websocket awaits there fall back to polling after the configured timeout and release on the confirmed status. On an agave test validator running TowerBFT, before 4.5.0-alpha.2 and started without the alpenglow flag, finalized simulations also read a root bank that trails, so a dependent follow-up can fail simulation until it catches up; start such a validator with the alpenglow flag, or raise TxMonitorConfig.webSocketConfirmationTimeout above the rooting time. A Surfpool surfnet simulates against its current state and only delays statuses, block hashes and heights, by a fixed 30 slots.

### Features

* **solana:** retune the transaction monitor defaults for 200 ms slots ([9a3c8eb](https://github.com/sava-software/ravina/commit/9a3c8eb5c11fd21739c110ef8117dfa79ac4ba0b))
* **solana:** settle transactions at the finalized commitment ([145452b](https://github.com/sava-software/ravina/commit/145452b1dd793181ac40fa24f6ec626472f3f79b))
* **solana:** wake the polling monitor when a queued transaction's resend is due ([90ae374](https://github.com/sava-software/ravina/commit/90ae3744063d9f4d81587e5e678892168cf5915a))


### Bug Fixes

* **solana:** ask for a pass's resends in ascending resend count, then oldest last send first ([2039506](https://github.com/sava-software/ravina/commit/2039506ccdbcf8b5590a9c6cce45280fea84af60))
* **solana:** end processInstructions when no send of an expired attempt was accepted ([b146ec5](https://github.com/sava-software/ravina/commit/b146ec5ac77719aabeba6e9c8575fb11ab99029c))
* **solana:** fail the pending futures when a transaction monitor stops, and ride out a failed pass ([0ffd989](https://github.com/sava-software/ravina/commit/0ffd989294f53c579523ae5d9108ef3d11cea94a))
* **solana:** keep the settled batches' results when a later batch throws ([1a74e72](https://github.com/sava-software/ravina/commit/1a74e72be6ea730bce1ff67bc7b4023a9f9cdddb))
* **solana:** monitor a send that may have left instead of throwing it ([e2fffd3](https://github.com/sava-software/ravina/commit/e2fffd36a5bda441668cd2835b9d862bbe8b944e))
* **solana:** write Helius request numbers in ASCII digits under any default locale ([39573aa](https://github.com/sava-software/ravina/commit/39573aad380ebab8d30aeb36c8d44ac6b5436276))

## [25.6.7](https://github.com/sava-software/ravina/compare/25.6.6...25.6.7) (2026-10-17)


### Bug Fixes

* **core:** keep the webhook secret out of the failure log and WebHookConfig.toString() ([04425bc](https://github.com/sava-software/ravina/commit/04425bc17a8ef78b5656db3d87ac55813768901f))
* **core:** key HTTP error groups by a digest of a non-root request path ([695b751](https://github.com/sava-software/ravina/commit/695b751992d1ef0f1b4279fd80eea758ae7f3c91))
* **core:** redact credential-bearing endpoints in every log line, message and toString ([05bf905](https://github.com/sava-software/ravina/commit/05bf905e792779a68fb35acb769ec55fd04c7aef))
* **core:** redact the endpoint in HttpErrorResponseRecord.toString ([8604b4c](https://github.com/sava-software/ravina/commit/8604b4c5a1eabb2abf9d562f7872a1b5c4a93251))
* **core:** redact the endpoint in RemoteHttpResourceConfig.toString ([e494bc8](https://github.com/sava-software/ravina/commit/e494bc802d3e1531c0be9ac33245b2d751a476ee))
* **core:** refuse a malformed endpoint without quoting it ([990dfc8](https://github.com/sava-software/ravina/commit/990dfc842cc99e7aa93cc13f78467df55912c4cf))
* **core:** refuse an endpoint without a host in the URI capacity and remote resource configs ([0bb6ccf](https://github.com/sava-software/ravina/commit/0bb6ccf5c19081357d22d44960f6c7fff58b68e6))
* **core:** refuse an unpostable webhook endpoint wherever the client is built ([0850371](https://github.com/sava-software/ravina/commit/08503712840d4bba5e547ec9d5eda4defb55c312))
* **gradle:** bump gradle-wrapper and solanaBOM versions ([7cd8a2f](https://github.com/sava-software/ravina/commit/7cd8a2f38debab42502d1ba573b264af003cc387))
* **kms:** close the HttpClient a parsed HTTP KMS config builds when the client refuses it ([33572e1](https://github.com/sava-software/ravina/commit/33572e1a284ec2213b5684c12a0e26415bcf676d))
* **kms:** refuse a malformed HTTP KMS endpoint without quoting it ([f8791fd](https://github.com/sava-software/ravina/commit/f8791fd4f123d64ea100933aab640daae3b2d2ef))
* **kms:** refuse an HTTP KMS endpoint without a host before building its first request ([16df494](https://github.com/sava-software/ravina/commit/16df49493145cccbe6594d3bd2bbd2e0f4d8e118))
* **soak:** keep a keyed SOAK_RPC and SOAK_WS out of the run directory and the logs ([9f4b36c](https://github.com/sava-software/ravina/commit/9f4b36ccbfa3c2fc08b1c0a8f98ab29993ee8739))
* **soak:** keep a malformed SOAK_RPC or SOAK_WS out of soak.jfr ([8029fed](https://github.com/sava-software/ravina/commit/8029feda4d11088a498f212644a12e6994137673))
* **soak:** print only a URI-shaped host from redact_endpoint, and redact echoed arguments ([029f3bd](https://github.com/sava-software/ravina/commit/029f3bd79a32620a254989d50d08c586acfbbda9))
* **soak:** record the RPC endpoint redacted in the Run event ([99a4c85](https://github.com/sava-software/ravina/commit/99a4c851df25b6b1eb7f43b69a93a7e155505556))
* **soak:** refuse a SOAK_RPC or SOAK_WS the JDK client would refuse with its URL ([b4cb01c](https://github.com/sava-software/ravina/commit/b4cb01c2cff0f66fe9953f1876a28f96d3d1a903))
* **solana:** redact the endpoint in HeliusConfig.toString and the send-response mismatch ([140b98b](https://github.com/sava-software/ravina/commit/140b98bf86d4406cacffeaa362cecb0e287006de))
* **solana:** refuse a Helius or websocket endpoint the JDK client would refuse with its URL ([c732b43](https://github.com/sava-software/ravina/commit/c732b4366c0834502c8588ea2a37387863151e55))
* **solana:** refuse a malformed Helius endpoint without quoting it ([301b614](https://github.com/sava-software/ravina/commit/301b614506a22da125a773a90ed644158014f15d))

## [25.6.6](https://github.com/sava-software/ravina/compare/25.6.5...25.6.6) (2026-10-09)


### ⚠ BREAKING CHANGES

* **solana:** WebSocketManager gains an abstract closed(), and checkConnection() no longer throws for a failed creation, a refused candidate or an Error out of connect(): the manager backs off and rebuilds instead of closing. A caller that treated null from the first webSocket() as a failed creation still can; a caller that relied on the rethrow to stop its poll loop must poll closed() instead.

### Bug Fixes

* **gradle:** adopt sava-build 21.6.4 ([21db21f](https://github.com/sava-software/ravina/commit/21db21f9c168b37016d53bf76cb409bb00d81aee))
* **gradle:** adopt sava-build 21.6.6 ([66af542](https://github.com/sava-software/ravina/commit/66af542a5a6d1fe8b2ae630002ffd90456c4fa7d))
* **gradle:** bump solanaBOMVersion to 25.30.32 ([f21fa34](https://github.com/sava-software/ravina/commit/f21fa34851eb4fe208313c5d5d54be0c4245c7ac))
* **soak:** certify a recovery only by a transaction settled before the next episode ([d2a44ae](https://github.com/sava-software/ravina/commit/d2a44ae2c5633b3abe29a4307e188ac6953f539a))
* **solana:** back off and rebuild after a failed websocket creation instead of closing the manager ([bdfc7d5](https://github.com/sava-software/ravina/commit/bdfc7d57e6bc7aab7bc5cf90959df4d5ab5ca90e))
* **solana:** guard every websocket collaborator against any throwable, and keep the failure path free of allocations ([d4bc80d](https://github.com/sava-software/ravina/commit/d4bc80ded33eae2a9824c50b8f11ec40e37c3fa1))

## [25.6.5](https://github.com/sava-software/ravina/compare/25.6.4...25.6.5) (2026-09-27)


### Features

* **soak:** inject faults through a proxy, and balance across two peers ([154c788](https://github.com/sava-software/ravina/commit/154c788a5e9899b964157759edeb07c9f7e528d2))
* **solana:** fail a first send over once, and decline resends while docked ([b2ca194](https://github.com/sava-software/ravina/commit/b2ca19467f7bd926b59c999da6881c878e346256))


### Bug Fixes

* **core:** forgive and probe an erred peer in the sorted balancer ([667cea7](https://github.com/sava-software/ravina/commit/667cea7e1c5e1a27e282ddf95e6dfacfa3d949e7))
* **core:** sort the balancer on a snapshot of each item's keys ([cf9bb3f](https://github.com/sava-software/ravina/commit/cf9bb3fe11eabdcec97e4776e73303183012e99e))
* **kms:** sign on a dedicated signer per thread ([9f66fb5](https://github.com/sava-software/ravina/commit/9f66fb5d31d3dc4528d87ee682e2bcaa2439aa0c))
* **soak:** close the websocket before the wait, and ask about unjoined signatures first ([1e3f315](https://github.com/sava-software/ravina/commit/1e3f315d34a7fbfd6f11ae9e7a1c8d0825000153))
* **soak:** commit a fault event even when its response fails ([de3aac1](https://github.com/sava-software/ravina/commit/de3aac12894ed279327dcc8508c10a889d48bb7b))
* **solana:** a refused websocket subscription polls at once ([d42b1d4](https://github.com/sava-software/ravina/commit/d42b1d4fe7873b3b7a58687ef155db572443f712))
* **solana:** hand a duplicate queue the pending future ([96aa38c](https://github.com/sava-software/ravina/commit/96aa38ca105e518c5f10709ce3c4cd24c1c67771))
* **solana:** keep expiration-stage duplicates honest about level and failure ([6171806](https://github.com/sava-software/ravina/commit/6171806b825e00847c706d5dedab6eb6e2b31264))

## [25.6.4](https://github.com/sava-software/ravina/compare/25.6.3...25.6.4) (2026-09-26)


### Features

* **soak:** add a JFR soak harness for the transaction pipeline ([7b9243b](https://github.com/sava-software/ravina/commit/7b9243b30d5e5e0efb07386ca85be865b5ceb0c6))


### Bug Fixes

* **core,kms:** bound every HTTP exchange with a whole-exchange deadline ([ad98988](https://github.com/sava-software/ravina/commit/ad98988d67f72fd9945457716ef568bf5308f54b))
* **core:** claim the peer a courteous wait was for ([21237c7](https://github.com/sava-software/ravina/commit/21237c7cc79b776be94cd4bebb135355b511e8d9))
* **core:** count a free failover retry toward the try budget ([a24a21d](https://github.com/sava-software/ravina/commit/a24a21dba0916b7da5f7b44dcd5dda0b95649fa4))
* **core:** make a courteous wait exact beyond two seconds ([078b327](https://github.com/sava-software/ravina/commit/078b327fea5352a7365ea51267e6dae8cd949876))
* **core:** subtract the refill time already accrued from a courteous wait ([e08be05](https://github.com/sava-software/ravina/commit/e08be056d04b8badf9c294ea551bcc04b7093d60))
* **core:** treat a 500 as a server error ([ec4d763](https://github.com/sava-software/ravina/commit/ec4d763bf903126aac143ef39ca9af1447f70178))
* **core:** wait for the peer that refills first ([e921cc2](https://github.com/sava-software/ravina/commit/e921cc2ffe68328ef2b62283bac084a8c2b31b95))
* **core:** wait one refill period past a deep overdraft ([3af1a43](https://github.com/sava-software/ravina/commit/3af1a438212ef68e6520567d10ec3751efcdd605))
* **soak:** let no submission slip past the stop ([e0ef9f9](https://github.com/sava-software/ravina/commit/e0ef9f9eaf8febd220be8de3c6bcc808564deee6))
* **soak:** record a send before its caller can see the result ([450d950](https://github.com/sava-software/ravina/commit/450d95087ecf7a6b315b73cfb99250b03990fe0c))

## [25.6.3](https://github.com/sava-software/ravina/compare/25.6.2...25.6.3) (2026-09-25)


### Bug Fixes

* **solana:** keep an unmodifiable copy of a result's instructions ([d0262bc](https://github.com/sava-software/ravina/commit/d0262bcff4e2efd84c9d4818e4e3328194fd38ef))

## [25.6.2](https://github.com/sava-software/ravina/compare/25.6.1...25.6.2) (2026-09-25)


### ⚠ BREAKING CHANGES

* **solana:** a FINALIZED await, including the default overloads of InstructionService and BatchInstructionService, now completes once the transaction is confirmed rather than rooted.
* **solana:** TransactionProcessor.createProcessor no longer takes a LookupTableCache. transactionFactory(...), legacyTransactionFactory() and lookupTableCache() are removed, as are every InstructionService and BatchInstructionService overload that took a Function<List<Instruction>, Transaction> factory. SimulationFutures loses its factory component, createTransaction(SolanaAccounts, ...) and capCuPrice. TransactionProcessor gains an abstract createTransaction(SimulationFutures, BigDecimal, int, int). The software.sava.services.solana.alt package is deleted. Callers that depended on ravina prepending two ComputeBudget instructions, for example to offset instruction error indexes, must stop.

### Features

* **solana:** build SIMD-0385 v1 transactions and drop lookup tables ([43008eb](https://github.com/sava-software/ravina/commit/43008eb68f95c37c6f3682562971233294f0dfb1))
* **solana:** treat a confirmed transaction as settled ([bb3db8e](https://github.com/sava-software/ravina/commit/bb3db8ecd4714e5f05ccd03ee2f65fc314bc25a7))


### Bug Fixes

* **ci:** restrict workflow token permissions ([fbf89a5](https://github.com/sava-software/ravina/commit/fbf89a5228b6f96f8acce895a6716902a6250549))
* **kms:** sign HttpKMSClient's (offset, length) window ([b344473](https://github.com/sava-software/ravina/commit/b344473b519d97b6697f334293e73f8dc738252c))
* **tests:** validate transaction signatures in SendTxContextTests ([5a61393](https://github.com/sava-software/ravina/commit/5a613934b75f08b528a529d99d40576361797c54))

## [25.6.1](https://github.com/sava-software/ravina/compare/25.6.0...25.6.1) (2026-08-14)


### Features

* **websocket:** supervise one reusable connection with an explicit state machine ([9577ab4](https://github.com/sava-software/ravina/commit/9577ab420e92038ac2fbd07d2726a22c3e7c4d12))


### Bug Fixes

* **solana:** harden reduced slot time handling ([5578c86](https://github.com/sava-software/ravina/commit/5578c860084d55d1db11c67b812d2711bcd2d9e8))
* **solana:** measure skip rate across epoch gaps ([dc459ea](https://github.com/sava-software/ravina/commit/dc459ea6813d3ed17ac1d26f20af4c69d2be1ea9))
* **solana:** refresh blockhash before signing ([9cc96ee](https://github.com/sava-software/ravina/commit/9cc96ee94be74fe61ab2fdd9191b95cf5408c94b))
* **solana:** support reduced slot times ([d40effb](https://github.com/sava-software/ravina/commit/d40effb03c63accd81efe07b1c12db3f78b0c170))
* **solana:** validate priority fee lookbacks ([f5b5ca4](https://github.com/sava-software/ravina/commit/f5b5ca483536ce78bf0bdd01afec53af11bd19cf))
* **websocket:** kill the connect-attempt install guard instead of accepting it ([d3ab95f](https://github.com/sava-software/ravina/commit/d3ab95ff993271b927924c2cf80430dfa41ebc8a))
* **websocket:** re-connect after enough pings fail on one connection ([9ba18c7](https://github.com/sava-software/ravina/commit/9ba18c7021a367c3fb722b0d391dc38ad9df8f64))

## [25.6.0](https://github.com/sava-software/ravina/compare/25.5.2...25.6.0) (2026-08-07)


### ⚠ BREAKING CHANGES

* **transactions:** Convenience overloads without explicit flags now resend pending transactions every retrySendDelay (default 5s) until the block hash expires, and every send claims the configured sendTransaction call weight (default 10, previously an unweighted 1) — revisit retrySend flags, retrySendDelay and CallWeights.sendTransaction if capacity budgets assumed the old behavior. Expiry verdicts also arrive ~60s sooner now that the horizon arithmetic is fixed, and TransactionProcessor.createProcessor gained a NanoClock overload.

### Features

* **pitest:** add audited timeout sets and enable additional mutators ([a1a5b78](https://github.com/sava-software/ravina/commit/a1a5b789452446e4e5bb6a4ee479eb56ea0131bd))
* **transactions:** rebroadcast by default, weighted sends, and skip-rate-aware timing ([eed0d38](https://github.com/sava-software/ravina/commit/eed0d38aaacbac42d4ce7a0596b35968c720099d))


### Bug Fixes

* **core:** bound the courteous claim loops with a long counter ([a74d6c7](https://github.com/sava-software/ravina/commit/a74d6c7ac16207dcde2b3f5530cdf40b3d30d266))
* **transactions:** break block-height ties by signature and gate expiry on chain progress ([3efb384](https://github.com/sava-software/ravina/commit/3efb38412b42b8d5ae3e75b009b73b093d546b0a))
* **transactions:** expire at lastValidBlockHeight instead of a block queue later ([c1fbba1](https://github.com/sava-software/ravina/commit/c1fbba1268e912cea297612e3bf4955c546a59c3))


### Miscellaneous Chores

* release 25.6.0 ([503261f](https://github.com/sava-software/ravina/commit/503261fcfaf0ba0fd17b30737a0d97ae5971c98f))

## [25.5.2](https://github.com/sava-software/ravina/compare/25.5.1...25.5.2) (2026-07-24)


### ⚠ BREAKING CHANGES

* configurations that relied on silent truncation — sub-unit backoff delays, sub-millisecond capacity reset durations or monitor delays, a slot sample window under 60 seconds — now throw IllegalArgumentException at parse/build time.

### Bug Fixes

* **fuzz:** commit configs seed corpora hidden by a bare gitignore pattern ([02ce084](https://github.com/sava-software/ravina/commit/02ce084a2085b7a7d236f2e6d55e8eca40a30b62))
* validate config durations and restore classpath service discovery ([78b1a3c](https://github.com/sava-software/ravina/commit/78b1a3cd453b984768bd7519c3a7be6b3d5d310a))

## [25.5.1](https://github.com/sava-software/ravina/compare/25.5.0...25.5.1) (2026-07-21)


### Bug Fixes

* **backoff:** Check for delay overflow on fibonacci backoff ([e88e05b](https://github.com/sava-software/ravina/commit/e88e05b6814a5ac384feabc335894f9e8a5a052b))
* **backoff:** Check for delay overflow on fibonacci backoff ([dac8472](https://github.com/sava-software/ravina/commit/dac84727b7bd7e112fd2b1194d565f3f41fb578b))
* **hardening:** Sync latest hardening context. ([a8acb6e](https://github.com/sava-software/ravina/commit/a8acb6ef70588dcd53380d4e6a6f2d667c8629dc))

## [25.5.0](https://github.com/sava-software/ravina/compare/25.4.1...25.5.0) (2026-07-21)


### ⚠ BREAKING CHANGES

* ErrorTracker extends BiPredicate<R, byte[]>; implementors must update test(), logResponse() and updateGroupedErrorResponseCount() to accept the response body. HTTP capacity monitors and client configs are now typed on HttpResponse<?> instead of HttpResponse<byte[]>. HeliusClient and its request and response types moved from software.sava.solana.web2.helius.client.http to software.sava.services.solana.helius.client.http.

### Features

* migrate to sava 25.28.0 and vendor the Helius client ([9d92e53](https://github.com/sava-software/ravina/commit/9d92e53f5ebc289a6ba0be672c6cfe7c129e6c3c))
* **tests:** add extensive unit tests for balanced calls and backoff strategies ([5fc99e6](https://github.com/sava-software/ravina/commit/5fc99e6d3d81a6817f3866825e2b756903830a0b))


### Bug Fixes

* Use NanoClock in RootErrorTracker instead of System.currentTimeMillis() ([216cf77](https://github.com/sava-software/ravina/commit/216cf771056f6d4b24d5508fe19d632926338606))


### Miscellaneous Chores

* release 25.5.0 ([90c90a5](https://github.com/sava-software/ravina/commit/90c90a502256f8d5f32c09271e2a8e90e84d75d0))

## [25.4.1](https://github.com/sava-software/ravina/compare/25.4.0...25.4.1) (2026-07-17)


### Bug Fixes

* **gradle:** correct task dependency names in GitHub publishing script ([ff9b55c](https://github.com/sava-software/ravina/commit/ff9b55ce43ecdbe483e648e15f8963bfa663a04b))

## [25.4.0](https://github.com/sava-software/ravina/compare/25.3.0...25.4.0) (2026-07-17)


### ⚠ BREAKING CHANGES

* **core:** JSON parsing implementations now rely on `FieldMatcher`. Ensure proper mapping of field names in all JSON parsing logic.
* **core:** Core modules now enforce stricter validation in fuzz-tested components. Update any code depending on lenient parsing or unchecked delays.
* **core:** Time-based operations now require `NanoClock` instead of direct use of system time. Update constructors and method calls to provide a `NanoClock` instance.

### Features

* **core:** add fuzz tests for backoff, capacity, and load balancing ([af72c32](https://github.com/sava-software/ravina/commit/af72c32063145585d8196807de36aeabf9c2b9b0))
* **core:** add NanoClock interface for time abstraction ([f48d39e](https://github.com/sava-software/ravina/commit/f48d39ec2888e4a7a4332c7ef3152163c1085f8d))
* **tests:** add extensive unit and fuzz tests for calls and configs ([42a333b](https://github.com/sava-software/ravina/commit/42a333bb6c145c46c304441e5ea3464abbecffc8))


### Miscellaneous Chores

* release 25.4.0 ([cc93fe0](https://github.com/sava-software/ravina/commit/cc93fe03fb9406d7edda60a17f7f9415b58baa09))


### Code Refactoring

* **core:** replace fieldEquals with FieldMatcher for JSON parsing ([1b3768a](https://github.com/sava-software/ravina/commit/1b3768a89ca12cac9632798f4f31d9409e0bd581))

## [25.3.0](https://github.com/sava-software/ravina/compare/25.2.2...25.3.0) (2026-06-01)


### ⚠ BREAKING CHANGES

* **solana:** The `software.sava.solana_programs` library has been removed in favor of `idl-clients`. Update affected imports and configurations accordingly.

### Miscellaneous Chores

* release 25.3.0 ([2f4d755](https://github.com/sava-software/ravina/commit/2f4d755e8c6706d704ea19a9c028785c72fad8aa))


### Code Refactoring

* **solana:** replace solana-programs with idl-clients modules ([b03a758](https://github.com/sava-software/ravina/commit/b03a758dbfb36aa549f67408c642709e2e8c8f8c))

## [25.2.2](https://github.com/sava-software/ravina/compare/25.2.1...25.2.2) (2026-05-30)


### ⚠ BREAKING CHANGES

* **build:** Solana spring and jetty modules are no longer available. Migrate any dependent functionality outside the repository or use alternative solutions.

### Code Refactoring

* **build:** remove unused solana spring and jetty modules ([ac1555f](https://github.com/sava-software/ravina/commit/ac1555fa686639403695d9da2bb7b22b439a3167))
