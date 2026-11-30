package autofarm;

/** A missing reward is not a session limit when the player has selected no XP goal. */
final class ProgressPolicy {
    static final int LIMIT=3;
    private ProgressPolicy(){}
    static int nextStreak(int streak,int previous,int current){
        return current>previous?0:Math.min(LIMIT,streak+1);
    }
    static boolean shouldStop(int streak,boolean hasGoal){return hasGoal&&streak>=LIMIT;}
    static boolean shouldWarn(int oldStreak,int streak,boolean hasGoal){return !hasGoal&&oldStreak<LIMIT&&streak>=LIMIT;}
}
