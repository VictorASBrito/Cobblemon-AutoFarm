package autofarm;

/** Observes the existing RCT client speech bubble, never the server-only cooldown field. */
final class RctAvailability {
    enum Hint {
        UNKNOWN("Disponibilidade desconhecida"), COOLDOWN("NPC em cooldown (mensagem observada)"), BUSY("NPC ocupado (mensagem observada)");
        final String label;
        Hint(String label){this.label=label;}
    }
    private Object last;
    private Class<?> trainerClass;
    private java.lang.reflect.Method active;
    private boolean unavailable;
    void reset(){last=null;trainerClass=null;active=null;unavailable=false;}
    void beforeInteraction(Object trainer){last=message(trainer);}
    Hint observe(Object trainer){
        Object current=message(trainer);
        if(current==last)return Hint.UNKNOWN;
        last=current;
        if(current==null)return Hint.UNKNOWN;
        try{return classify((String)current.getClass().getMethod("langKey").invoke(current));}
        catch(ReflectiveOperationException|RuntimeException|LinkageError ex){return Hint.UNKNOWN;}
    }
    private Object message(Object trainer){
        if(trainer==null||unavailable)return null;
        try{
            if(trainerClass==null){trainerClass=Class.forName("com.gitlab.srcmc.rctmod.world.entities.TrainerMob",false,trainer.getClass().getClassLoader());active=trainerClass.getMethod("getActiveMessage");}
            return trainerClass.isInstance(trainer)?active.invoke(trainer):null;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){unavailable=true;return null;}
    }
    static Hint classify(String key){
        if(key==null)return Hint.UNKNOWN;
        if(key.matches("dialogs\\.rctmod\\.[^.]+\\.on_cooldown\\.\\d+"))return Hint.COOLDOWN;
        if(key.matches("dialogs\\.rctmod\\.[^.]+\\.trainer_busy\\.\\d+"))return Hint.BUSY;
        return Hint.UNKNOWN;
    }
    static long retryDelay(long base,Hint hint){return hint==Hint.UNKNOWN?base:Math.min(6000,Math.max(base,base*2));}
}
