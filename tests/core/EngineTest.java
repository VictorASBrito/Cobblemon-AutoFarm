package autofarm;
import java.util.*;
import static autofarm.Engine.*;
public class EngineTest {
    static final UUID NPC=UUID.randomUUID(), P=UUID.randomUUID(), B=UUID.randomUUID();
    static class Mock implements Port {
        Snapshot s; int interact, moves, switches, release; String chosen;
        public Snapshot observe(Goal g){return s;}
        public void approach(Target t){}
        public void interact(Target t){interact++;}
        public void chooseMove(Battle b,Move m){moves++; chosen=m.id();}
        public void chooseSwitch(Battle b,String slot){switches++;}
        public void releaseMovement(){release++;}
    }
    static Snapshot snap(Progress p,List<Target> targets,Battle b,UUID ended,Outcome o){return new Snapshot(true,true,"world",true,p,targets,b,ended,o,0);}
    static Progress progress(){return new Progress(20,5,Map.of(),null,null,true);}
    static Target npc(){return new Target(NPC,true,true,Map.of(),false);}
    static Goal goal(){return new Goal(Mode.XP_BOTH,NPC,P,25,10,Map.of(),16,10);}
    static void check(boolean b,String label){if(!b)throw new AssertionError(label); System.out.println("PASS: "+label);}
    public static void main(String[] args){
        Mock m=new Mock(); Engine e=new Engine(m); e.start(goal()); m.s=snap(progress(),List.of(npc()),null,null,null); e.tick(); e.tick();
        check(m.interact==1,"no duplicate interaction while waiting");
        var b=new Battle(B,"turn-1",List.of(new Move("immune",200,1,1,0,10,true),new Move("low",40,1,1,1,10,true),new Move("best",80,1,1.5,2,10,true)),List.of(),false,true);
        m.s=snap(progress(),List.of(),b,null,null); e.tick(); e.tick(); check(m.moves==1&&m.chosen.equals("best"),"move scoring and request deduplication");
        m.s=snap(progress(),List.of(),new Battle(B,"turn-2",List.of(),List.of("slot2"),true,true),null,null);e.tick();check(m.switches==1,"forced switch");
        m.s=snap(new Progress(25,10,Map.of(),null,null,true),List.of(npc()),null,B,Outcome.WIN);e.tick();for(int i=0;i<40;i++)e.tick();check(e.state()==State.COMPLETED&&e.wins()==1,"confirmed win and combined goal");
        m=new Mock();e=new Engine(m);e.start(goal());m.s=snap(progress(),List.of(),b,null,null);e.tick();check(e.state()==State.ERROR&&m.moves==0,"unexpected battle rejected");
        m=new Mock();e=new Engine(m);e.start(goal());m.s=snap(progress(),List.of(npc()),null,null,null);e.tick();m.s=snap(progress(),List.of(),b,null,null);e.tick();m.s=snap(progress(),List.of(),null,B,Outcome.UNKNOWN);e.tick();check(e.unknown()==1&&e.wins()==0&&e.state()==State.STOPPED,"unknown outcome not counted as win");
        var ev=new EnumMap<Stat,Integer>(Stat.class);for(var stat:Stat.values())ev.put(stat,0);
        m=new Mock();e=new Engine(m);e.start(new Goal(Mode.EV,null,P,null,null,Map.of(Stat.SPEED,4),16,10));
        var p=new Progress(20,5,ev,252,510,true);var bad=new Target(NPC,true,true,Map.of(Stat.ATTACK,1),true);var untrusted=new Target(NPC,true,true,Map.of(Stat.SPEED,1),false);
        m.s=snap(p,List.of(bad,untrusted),null,null,null);e.tick();check(m.interact==0,"EV rejects undesired or untrusted yield");
        m.s=snap(p,List.of(new Target(NPC,true,true,Map.of(Stat.SPEED,1),true)),null,null,null);e.tick();check(m.interact==1,"EV accepts trusted matching yield");
        e.stop();check(e.state()==State.STOPPED&&m.release>0,"stop releases movement");
        m=new Mock();e=new Engine(m);e.start(new Goal(Mode.EV,null,P,null,null,Map.of(Stat.SPEED,253),16,10));m.s=snap(p,List.of(),null,null,null);e.tick();check(e.state()==State.ERROR,"confirmed cap enforced");
        m=new Mock();e=new Engine(m);e.start(goal());m.s=snap(progress(),List.of(npc()),null,null,null);e.tick();for(int i=0;i<1000;i++)e.tick();check(e.state()==State.ERROR&&m.interact==3,"bounded retry on missing battle");
    }
}
