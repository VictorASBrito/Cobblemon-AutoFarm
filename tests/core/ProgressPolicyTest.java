package autofarm;
public final class ProgressPolicyTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("Check "+(count+1));count++;}
    public static void main(String[] args){
        check(ProgressPolicy.nextStreak(0,100,100)==1);
        check(ProgressPolicy.nextStreak(2,100,100)==3);
        check(ProgressPolicy.nextStreak(3,100,100)==3);
        check(ProgressPolicy.nextStreak(3,100,101)==0);
        check(ProgressPolicy.nextStreak(1,100,90)==2);
        check(!ProgressPolicy.shouldStop(2,true));
        check(ProgressPolicy.shouldStop(3,true));
        check(!ProgressPolicy.shouldStop(3,false));
        check(ProgressPolicy.shouldWarn(2,3,false));
        check(!ProgressPolicy.shouldWarn(3,3,false));
        check(!ProgressPolicy.shouldWarn(2,3,true));
        int streak=0,warnings=0;
        for(int i=0;i<10000;i++){
            int old=streak;streak=ProgressPolicy.nextStreak(streak,100,100);
            if(ProgressPolicy.shouldStop(streak,false))throw new AssertionError("Stopped at battle "+i);
            if(ProgressPolicy.shouldWarn(old,streak,false))warnings++;
        }
        check(streak==3&&warnings==1);
        System.out.println("ProgressPolicy: "+count+" checks passed (including 10000 simulated battles)");
    }
}
