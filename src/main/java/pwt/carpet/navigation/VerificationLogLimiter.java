package pwt.carpet.navigation;

/** Per-level limit of ten messages per twenty game ticks. */
public final class VerificationLogLimiter {
	private long start;
	private int count;

	public boolean allow(long now) {
		if (count == 0 || now < start || now - start >= 20L) {
			start = now;
			count = 0;
		}
		if (count >= 10) {
			return false;
		}
		count++;
		return true;
	}
}
