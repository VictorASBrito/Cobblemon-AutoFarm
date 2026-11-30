package autofarm;

/** Pure, bounded healing policy. All times are client ticks, except server cooldown seconds. */
final class HealingPolicy {
    static final int MAX_ATTEMPTS = 3;
    static final long CONFIRM_TIMEOUT = 300, OPEN_DELAY = 10, SETTLE = 20;
    static boolean needsHealing(int hp, int maxHp, boolean status, boolean exhaustedPp) {
        return hp < maxHp || status || exhaustedPp;
    }
    private int attempts;
    void reset() { attempts=0; }
    int attempts() { return attempts; }
    boolean canTry() { return attempts < MAX_ATTEMPTS; }
    boolean trySend() { if(!canTry()) return false; attempts++; return true; }
    /** Server supplies seconds, not ticks. Reject malformed or excessively long waits. */
    static long cooldownTicks(Object arg) {
        long seconds;
        if(arg instanceof Number n) seconds=n.longValue();
        else if(arg instanceof String s && s.matches("[0-9]{1,4}")) seconds=Long.parseLong(s);
        else return -1;
        if (seconds < 0 || seconds > 3600) return -1;
        return (seconds+1)*20L;
    }
}
