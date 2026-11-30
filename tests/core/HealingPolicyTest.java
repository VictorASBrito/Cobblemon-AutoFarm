package autofarm;
public final class HealingPolicyTest {
    private static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("Check "+(count+1));count++;}
    public static void main(String[] args){
        check(!HealingPolicy.needsHealing(100,100,false,false));
        check(HealingPolicy.needsHealing(99,100,false,false));
        check(HealingPolicy.needsHealing(0,100,false,false));
        check(HealingPolicy.needsHealing(100,100,true,false));
        check(HealingPolicy.needsHealing(100,100,false,true));
        check(HealingPolicy.cooldownTicks(15)==320);
        check(HealingPolicy.cooldownTicks(0)==20);
        check(HealingPolicy.cooldownTicks(3600)==72020);
        check(HealingPolicy.cooldownTicks(3601)==-1);
        check(HealingPolicy.cooldownTicks(-1)==-1);
        check(HealingPolicy.cooldownTicks("15")==320);
        check(HealingPolicy.cooldownTicks("x15")==-1);
        check(HealingPolicy.cooldownTicks(null)==-1);
        HealingPolicy p=new HealingPolicy();
        check(p.trySend()&&p.attempts()==1);check(p.trySend()&&p.trySend()&&!p.trySend());
        check(p.attempts()==3&&!p.canTry());p.reset();check(p.canTry()&&p.attempts()==0);
        System.out.println("HealingPolicy: "+count+" verificacoes aprovadas");
    }
}
