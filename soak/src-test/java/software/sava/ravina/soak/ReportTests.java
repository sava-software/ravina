package software.sava.ravina.soak;

import org.junit.jupiter.api.Test;
import software.sava.ravina.soak.Report.CallRow;
import software.sava.ravina.soak.Report.Swallowed;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class ReportTests {

  private static CallRow call(final long nanos, final Object... signatureThenSends) {
    final var signatures = new String[signatureThenSends.length / 2];
    final var sends = new long[signatureThenSends.length / 2];
    for (int i = 0; i < signatures.length; ++i) {
      signatures[i] = (String) signatureThenSends[i * 2];
      sends[i] = (Integer) signatureThenSends[i * 2 + 1];
    }
    return new CallRow(signatures, sends, nanos);
  }

  @Test
  void callsAndAttemptsDivideByWhatTheProxySwallowed() {
    final var swallowed = Map.of("every", 2L, "rebuilt-1", 3L, "some", 1L, "no-call-names-this", 5L);
    final var split = Report.swallowedSplit(swallowed, List.of(
        call(11, "every", 2),
        call(13, "rebuilt-1", 3, "rebuilt-2", 2),
        call(17, "some", 4),
        call(19, "none", 1),
        call(23)
    ));

    assertArrayEquals(new long[]{1, 2, 1}, split.calls, "a call whose rebuild got through lost only some sends");
    assertArrayEquals(new long[]{2, 1, 1}, split.firstAttempts);
    assertArrayEquals(new long[]{0, 0, 1}, split.rebuiltAttempts);
    assertEquals(12, split.sent);
    assertEquals(6, split.tied, "a swallowed signature no call names is not tied");
    assertEquals(0, split.overSwallowed);
    assertArrayEquals(new long[]{11}, split.durations[Swallowed.EVERY.ordinal()].sorted());
    assertArrayEquals(new long[]{13, 17}, split.durations[Swallowed.SOME.ordinal()].sorted());
    assertArrayEquals(new long[]{19}, split.durations[Swallowed.NONE.ordinal()].sorted());
  }

  @Test
  void anAttemptSwallowedMoreThanItsLedgerRecordedIsCounted() {
    final var split = Report.swallowedSplit(Map.of("late-resend", 3L), List.of(call(7, "late-resend", 2)));

    assertEquals(1, split.overSwallowed);
    assertArrayEquals(new long[]{1, 0, 0}, split.calls);
    assertEquals(3, split.tied);
  }

  @Test
  void anAttemptsExcessDoesNotHideARebuildThatGotThrough() {
    final var split = Report.swallowedSplit(Map.of("late-resend", 3L), List.of(call(7, "late-resend", 2, "rebuilt", 1)));

    assertEquals(1, split.overSwallowed);
    assertArrayEquals(new long[]{0, 1, 0}, split.calls);
    assertArrayEquals(new long[]{1, 0, 0}, split.firstAttempts);
    assertArrayEquals(new long[]{0, 0, 1}, split.rebuiltAttempts);
  }

  @Test
  void aRebuildWithTheSameSignatureIsOneAttempt() {
    final var split = Report.swallowedSplit(Map.of("same", 3L), List.of(call(7, "same", 2, "same", 2)));

    assertArrayEquals(new long[]{0, 1, 0}, split.firstAttempts, "three of the four sends, counted once");
    assertArrayEquals(new long[]{0, 0, 0}, split.rebuiltAttempts);
    assertEquals(4, split.sent);
    assertEquals(3, split.tied);
    assertEquals(0, split.overSwallowed);
  }
}
