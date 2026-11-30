package autofarm;
public class RctAvailabilityTest {
    public static void main(String[] args){
        check(RctAvailability.classify("dialogs.rctmod.default.on_cooldown.0")==RctAvailability.Hint.COOLDOWN);
        check(RctAvailability.classify("dialogs.rctmod.default.trainer_busy.15")==RctAvailability.Hint.BUSY);
        check(RctAvailability.classify("dialogs.rctmod.default.player_busy.0")==RctAvailability.Hint.UNKNOWN);
        check(RctAvailability.classify(null)==RctAvailability.Hint.UNKNOWN);
        check(RctAvailability.retryDelay(300,RctAvailability.Hint.COOLDOWN)==600);
        check(RctAvailability.retryDelay(6000,RctAvailability.Hint.BUSY)==6000);
        check(RctAvailability.retryDelay(300,RctAvailability.Hint.UNKNOWN)==300);
        System.out.println("RCT availability: 7 verificacoes aprovadas");
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
}
