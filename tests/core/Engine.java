package autofarm;

import java.util.*;

/** Independent task engine. No Minecraft or network code; a verified client adapter is required. */
public final class Engine {
    public enum State { IDLE, SEARCHING_TARGET, APPROACHING_TARGET, INTERACTING, WAITING_BATTLE, IN_BATTLE, WAITING_TURN, CHECKING_PROGRESS, WAITING_COOLDOWN, COMPLETED, ERROR, STOPPED }
    public enum Stat { HP, ATTACK, DEFENSE, SPECIAL_ATTACK, SPECIAL_DEFENSE, SPEED }
    public enum Outcome { WIN, LOSS, UNKNOWN }
    public enum Mode { XP_POKEMON, XP_PLAYER, XP_BOTH, EV }
    public record Goal(Mode mode, UUID npc, UUID pokemon, Integer level, Integer playerLevel,
                       Map<Stat,Integer> ev, int radius, int maxBattles) {
        public Goal {
            Objects.requireNonNull(mode); ev = Map.copyOf(ev);
            if (radius < 1 || radius > 64 || maxBattles < 1) throw new IllegalArgumentException("Invalid bounds");
            if (mode != Mode.EV && npc == null) throw new IllegalArgumentException("NPC required");
            if (mode == Mode.EV && (pokemon == null || ev.isEmpty())) throw new IllegalArgumentException("Pokemon and EV goals required");
            if (level != null && (level < 1 || pokemon == null)) throw new IllegalArgumentException("Pokemon goal requires Pokemon");
            if (playerLevel != null && playerLevel < 0) throw new IllegalArgumentException("Invalid player level");
            if (ev.values().stream().anyMatch(v -> v <= 0)) throw new IllegalArgumentException("Invalid EV goal");
        }
    }
    /** Confirmed values only. Null means unknown; do not substitute estimates. */
    public record Progress(Integer pokemonLevel, Integer playerLevel, Map<Stat,Integer> ev,
                           Integer perStatCap, Integer totalCap, boolean ableToBattle) {
        public Progress { ev = Map.copyOf(ev); }
    }
    /** EV yields are provided only if the adapter has a trusted source for this server. */
    public record Target(UUID id, boolean inReach, boolean safePath, Map<Stat,Integer> evYield, boolean yieldTrusted) {
        public Target { Objects.requireNonNull(id); evYield = Map.copyOf(evYield); }
    }
    public record Move(String id, int power, double accuracy, double stab, double effectiveness, int pp, boolean legal) {
        public double score() { return legal && pp > 0 && power > 0 && accuracy > 0 && effectiveness > 0 ? power * accuracy * stab * effectiveness : 0; }
    }
    public record Battle(UUID id, String requestId, List<Move> moves, List<String> switches, boolean forceSwitch, boolean supported) {
        public Battle { Objects.requireNonNull(id); moves = List.copyOf(moves); switches = List.copyOf(switches); }
    }
    public record Snapshot(boolean connected, boolean alive, String dimension, boolean safeToAct, Progress progress,
                           List<Target> targets, Battle battle, UUID endedBattle, Outcome outcome, long cooldownTicks) {
        public Snapshot { targets = List.copyOf(targets); }
    }
    public interface Port {
        Snapshot observe(Goal goal);
        void approach(Target target);
        void interact(Target target);
        void chooseMove(Battle battle, Move move);
        void chooseSwitch(Battle battle, String slot);
        void releaseMovement();
    }
    private final Port port;
    private State state = State.IDLE;
    private Goal goal;
    private String dimension, message = "Idle";
    private UUID targetId, battleId;
    private final Set<String> sent = new HashSet<>();
    private long tick, deadline;
    private int battles, wins, losses, unknown, failures;
    private static final int MAX_FAILURES = 3;
    public Engine(Port port) { this.port = Objects.requireNonNull(port); }
    public State state() { return state; }
    public String message() { return message; }
    public int battles() { return battles; }
    public int wins() { return wins; }
    public int losses() { return losses; }
    public int unknown() { return unknown; }
    public boolean active() { return switch(state) { case IDLE, STOPPED, COMPLETED, ERROR -> false; default -> true; }; }
    public void start(Goal goal) {
        if (active()) throw new IllegalStateException("Task already active");
        this.goal = Objects.requireNonNull(goal); dimension = null; targetId = null; battleId = null;
        sent.clear(); tick = deadline = 0; battles = wins = losses = unknown = failures = 0;
        enter(State.SEARCHING_TARGET, "Searching", 600);
    }
    public void stop() { terminal(State.STOPPED, "Stopped by player"); }
    private void terminal(State next, String reason) { state = next; message = reason; port.releaseMovement(); }
    private void enter(State next, String reason, long timeout) { state = next; message = reason; deadline = tick + timeout; }
    private void retry(String reason) {
        port.releaseMovement(); targetId = null;
        if (++failures >= MAX_FAILURES) terminal(State.ERROR, reason);
        else enter(State.WAITING_COOLDOWN, reason, 100);
    }
    public void tick() {
        if (!active()) return;
        tick++;
        try { advance(Objects.requireNonNull(port.observe(goal))); }
        catch (RuntimeException ex) { terminal(State.ERROR, "Adapter failure: " + ex.getClass().getSimpleName() + ": " + ex.getMessage()); }
    }
    private void advance(Snapshot s) {
        if (!s.connected || !s.alive || s.dimension == null) { terminal(State.ERROR, "Disconnected or dead"); return; }
        if (dimension == null) dimension = s.dimension;
        if (!dimension.equals(s.dimension)) { terminal(State.ERROR, "Dimension changed"); return; }
        if (s.battle != null) {
            port.releaseMovement();
            if (battleId == null) {
                if (state != State.WAITING_BATTLE) { terminal(State.ERROR, "Unexpected battle"); return; }
                battleId = s.battle.id; sent.clear(); failures = 0; enter(State.IN_BATTLE, "Battle active", 1200);
            }
            if (!battleId.equals(s.battle.id) || !s.battle.supported) { terminal(State.ERROR, "Unexpected or unsupported battle"); return; }
            if (tick >= deadline) { terminal(State.ERROR, "Battle request timeout"); return; }
            if (!s.safeToAct || s.battle.requestId == null || sent.contains(s.battle.requestId)) return;
            var b = s.battle;
            if (b.forceSwitch) {
                if (b.switches.isEmpty()) { terminal(State.ERROR, "No legal switch"); return; }
                port.chooseSwitch(b, b.switches.getFirst());
            } else {
                var best = b.moves.stream().filter(m -> m.score() > 0).max(Comparator.comparingDouble(Move::score));
                if (best.isPresent()) port.chooseMove(b, best.get());
                else if (!b.switches.isEmpty()) port.chooseSwitch(b, b.switches.getFirst());
                else { terminal(State.ERROR, "No supported legal action"); return; }
            }
            sent.add(b.requestId); enter(State.WAITING_TURN, "Waiting for turn", 1200); return;
        }
        if (battleId != null) {
            if (!battleId.equals(s.endedBattle)) {
                if (tick >= deadline) terminal(State.ERROR, "Battle end not confirmed");
                return;
            }
            battles++; battleId = null; sent.clear(); targetId = null;
            if (s.outcome == Outcome.WIN) wins++;
            else if (s.outcome == Outcome.LOSS) { losses++; terminal(State.STOPPED, "Defeat"); return; }
            else { unknown++; terminal(State.STOPPED, "Battle result unknown"); return; }
            enter(State.CHECKING_PROGRESS, "Waiting for synchronized progress", 40); return;
        }
        if (state == State.CHECKING_PROGRESS && tick < deadline) return;
        if (state == State.WAITING_BATTLE) { if (tick >= deadline) retry("Battle did not start"); return; }
        if (state == State.WAITING_COOLDOWN && tick < deadline) return;
        if (s.progress == null) { terminal(State.ERROR, "Progress unavailable"); return; }
        if (battles >= goal.maxBattles || reached(s.progress)) { terminal(State.COMPLETED, "Goal or battle limit reached"); return; }
        if (!active()) return;
        if (!s.progress.ableToBattle) { terminal(State.STOPPED, "No eligible Pokemon"); return; }
        if (!s.safeToAct) { port.releaseMovement(); if (tick >= deadline) terminal(State.ERROR, "Client not ready"); return; }
        if (s.cooldownTicks > 0) { port.releaseMovement(); enter(State.WAITING_COOLDOWN, "Server cooldown", Math.min(1200, s.cooldownTicks)); return; }
        var candidate = s.targets.stream().filter(t -> goal.mode == Mode.EV ? allowedEV(t,s.progress) : t.id.equals(goal.npc))
                .filter(t -> targetId == null || t.id.equals(targetId)).findFirst();
        if (candidate.isEmpty()) {
            port.releaseMovement();
            if (state == State.APPROACHING_TARGET) { retry("Target disappeared"); return; }
            if (state != State.SEARCHING_TARGET) enter(State.SEARCHING_TARGET, "Searching", 600);
            else if (tick >= deadline) terminal(State.ERROR, "Target unavailable");
            return;
        }
        var t = candidate.get(); targetId = t.id;
        if (!t.inReach) {
            if (!t.safePath) { retry("No safe route"); return; }
            if (state != State.APPROACHING_TARGET) enter(State.APPROACHING_TARGET, "Approaching", 200);
            if (tick >= deadline) { retry("Approach timeout"); return; }
            port.approach(t); return;
        }
        port.releaseMovement(); port.interact(t); enter(State.WAITING_BATTLE, "Waiting for battle", 200);
    }
    private boolean reached(Progress p) {
        if (goal.mode == Mode.EV) {
            if (p.perStatCap == null || p.totalCap == null || p.ev.size() != Stat.values().length) { terminal(State.ERROR,"EV data or caps unknown"); return false; }
            long total = p.ev.values().stream().mapToLong(Integer::longValue).sum();
            long need = goal.ev.entrySet().stream().mapToLong(e -> Math.max(0,e.getValue()-p.ev.get(e.getKey()))).sum();
            if (goal.ev.values().stream().anyMatch(v -> v > p.perStatCap) || total + need > p.totalCap) { terminal(State.ERROR,"EV goals exceed confirmed caps"); return false; }
            return need == 0;
        }
        if ((goal.level != null && p.pokemonLevel == null) || (goal.playerLevel != null && p.playerLevel == null)) { terminal(State.ERROR,"Requested level unavailable"); return false; }
        return (goal.level != null || goal.playerLevel != null) && (goal.level == null || p.pokemonLevel >= goal.level) && (goal.playerLevel == null || p.playerLevel >= goal.playerLevel);
    }
    private boolean allowedEV(Target t, Progress p) {
        if (!t.yieldTrusted || t.evYield.isEmpty()) return false;
        boolean positive = false;
        for (var e : t.evYield.entrySet()) {
            if (e.getValue() <= 0) continue;
            var current = p.ev.get(e.getKey()); var desired = goal.ev.get(e.getKey());
            if (current == null || desired == null || current + (long)e.getValue() > desired) return false;
            positive = true;
        }
        return positive;
    }
}
