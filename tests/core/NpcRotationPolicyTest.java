package autofarm;

import java.util.UUID;

public final class NpcRotationPolicyTest {
    static int count;
    static void check(boolean ok){if(!ok)throw new AssertionError("Check "+(count+1));count++;}
    public static void main(String[] args){
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();
        var p=new NpcRotationPolicy();
        check(NpcRotationPolicy.matches("Ash","rctmod:trainer","Ash","rctmod:trainer"));
        check(!NpcRotationPolicy.matches("Ash","rctmod:trainer","ash","rctmod:trainer"));
        check(!NpcRotationPolicy.matches("Ash","rctmod:trainer","Ash Ketchum","rctmod:trainer"));
        check(!NpcRotationPolicy.matches("Ash","rctmod:trainer","Ash","minecraft:villager"));
        check(!NpcRotationPolicy.matches(null,"rctmod:trainer","Ash","rctmod:trainer"));
        check(NpcRotationPolicy.inRadius(1024,32));
        check(!NpcRotationPolicy.inRadius(1024.01,32));
        check(!NpcRotationPolicy.inRadius(-1,32));
        check(p.available(a,0));
        p.victory(a,100,300);
        check(!p.available(a,399));
        check(p.available(b,100));
        check(p.available(a,400));
        check(p.wasLastDefeated(a)&&!p.wasLastDefeated(b));
        p.defer(b,100,600);p.defer(b,200,10);
        check(!p.available(b,699));
        check(p.available(b,700));
        p.prune(700);
        check(p.available(a,700)&&p.available(b,700));
        p.victory(b,800,300);
        check(!p.wasLastDefeated(a)&&p.wasLastDefeated(b));
        p.reset();
        check(p.available(b,800)&&!p.wasLastDefeated(b));
        System.out.println("NpcRotationPolicy: "+count+" checks passed");
    }
}
