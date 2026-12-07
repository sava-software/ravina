# Agave: the node behaviour ravina relies on

[`agave-claims.tsv`](agave-claims.tsv) has one row for each thing ravina's code or notes
take for granted about a node, with the ravina files that rest on it and where Agave's
source decides it. It exists so that checking a new Agave release is a diff against the
last one, not a fresh read of ravina. sava's `AGAVE_SYNC.md` covers what sava mirrors
(layouts, ids, error codes, method names); this covers behaviour.

Last pass: 2026-12-07 at `v4.5.0-rc.1` (`a114a93bab`), which the public RPC endpoints of
mainnet-beta, testnet and devnet reported that day. Master was read at `5426d0eec8` for
what is coming; a note that names master decides nothing until a tag carries it.

## Columns

- `evidence`: how ravina came to hold the claim. `source-read`, `spec` and `constant`
  were stated with a source; `implicit-in-code` is relied on, or stated, with none;
  `measured` is a measurement. A `measured` row that `holds` is a record the source
  still agrees with. It was not measured again.
- `read_at`: the version or date ravina gives for the claim, `unstated` when it gives
  none.
- `verdict`: `holds`; `partly`, where the note says which part does not; `unverified`,
  where source cannot decide it; `not-agave`, a provider's or another server's
  behaviour, which has no `source`.
- `source`: `path:line` in Agave at the last pass's tag, or `repo@rev:path:line` for
  another repository (`agave` at another revision, `agave-sdk`, `solana-sdk`, `simd`,
  `sava`). Every line was compared with the quoted source text when the row was written;
  a pointer with no line is a file whose line was not confirmed.
- `note`: what the statement leaves out, including the owner's rulings.
- `ravina`: the files that state the claim or depend on it.

## A pass against a new tag

1. Fast-forward the Agave checkout. After that the reference checkouts are read with
   `git show`, `git grep`, `git diff` and `git log` only. Diff the files the rows name:

   ```sh
   cut -f7 docs/agave-claims.tsv | tail -n +2 | tr ';' '\n' | grep -v -e '@' -e '^$' \
     | sed 's/:[0-9]*$//' | sort -u \
     | xargs git -C <agave> diff --stat <last tag>..<new tag> --
   ```

   Verify again, at the new tag, every row that names a file the diff lists.
2. Read the rest of the diff for behaviour no row covers: `rpc/`,
   `send-transaction-service/`, `tpu-client-next/`, `core/src/sigverify*`, `votor/`,
   `feature-set/src/lib.rs` and `CHANGELOG.md`. A change that a sender, a status reader
   or a subscriber can observe gets a row.
3. Add rows for what ravina has come to rely on since:
   `git log -1 --format=%h -- docs/agave-claims.tsv` is the last pass, and
   `git diff --stat <that commit>.. -- docs soak HARDENING.md ravina-core ravina-solana`
   is what to read.
4. Ask the clusters what source cannot say: `getVersion`, and for a feature gate a row
   depends on, `getAccountInfo` on its id from `feature-set/src/lib.rs`. No account
   means the gate is not scheduled.
5. Update verdicts, pointers, notes and the "Last pass" paragraph. A sentence in ravina
   that source contradicts is deleted, and its row with it when nothing else in ravina
   rests on the claim.
