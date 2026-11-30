package autofarm;
public final class HuntPolicyTest {
    private static int checks;
    private static void check(boolean value){if(!value)throw new AssertionError("Check "+(checks+1));checks++;}
    public static void main(String[] args){
        check(HuntPolicy.shiny(true,false));check(HuntPolicy.shiny(false,true));check(!HuntPolicy.shiny(false,false));
        check(HuntPolicy.capture(true,false));check(HuntPolicy.capture(true,true));check(HuntPolicy.capture(false,true));check(!HuntPolicy.capture(false,false));
        check(HuntPolicy.canThrow(0));check(HuntPolicy.canThrow(1));check(HuntPolicy.canThrow(2));check(!HuntPolicy.canThrow(3));check(!HuntPolicy.canThrow(-1));
        System.out.println("HuntPolicy: "+checks+" checks passed");
    }
}
