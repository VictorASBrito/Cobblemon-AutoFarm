package autofarm;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.battle.*;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.api.battles.model.actor.ActorType;
import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.entity.npc.NPCEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.server.BattleChallengePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.EVs;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import java.util.*;

public final class AutoFarmClient implements ClientModInitializer {
    static final Logger LOG=LoggerFactory.getLogger("Cobblemon AutoFarm");
    static final Stats[] STATS={Stats.HP,Stats.ATTACK,Stats.DEFENCE,Stats.SPECIAL_ATTACK,Stats.SPECIAL_DEFENCE,Stats.SPEED};
    enum Mode { POKEMON, PLAYER, BOTH, EV }
    enum State { IDLE, SEARCH, WAIT_BATTLE, BATTLE, COOLDOWN, HEAL, RECOVER_BATTLE, STOPPED, COMPLETE }
    public static final AutoFarmClient INSTANCE=new AutoFarmClient();
    private KeyBinding menu,select,stop;
    State state=State.IDLE; Mode mode=Mode.POKEMON;
    String status="Pronto", targetName="Nenhum", npcName="Nenhum";
    UUID npc, pokemon, expectedWild, battleId; Object world;
    int slot=0,levelGoal=0,playerGoal=0,radius=12,cooldown=15;
    final EnumMap<Stats,Integer> goals=new EnumMap<>(Stats.class);
    final EnumMap<Stats,Integer> initialEvs=new EnumMap<>(Stats.class);
    int wins,losses,unknown,battles,initialXp,initialLevel,initialPlayerXp,initialPlayerLevel;
    private long tick,deadline,nextAction,startedAt;
    private int outcome, noProgress;
    private long battleStart, finishedAt; private int previousProgress;
    private final RecoveryPolicy recovery=new RecoveryPolicy();
    private final SmartphoneHealing healing=new SmartphoneHealing();
    private final WildHunt hunt=new WildHunt();
    boolean wildFarm=false, catchCommon=false;
    int huntRadius=24;
    String ballId="";
    private int captures;
    private boolean wildBattle(){return wildFarm||mode==Mode.EV;}
    boolean autoHeal=true;
    private int heals;
    private final RctAvailability rct=new RctAvailability();
    private RctAvailability.Hint npcHint=RctAvailability.Hint.UNKNOWN;
    private int abandoned, restarts;
    private boolean challengePending, forfeitSent, rejected;
    private long nextCheck, recoveryDeadline;
    private String choiceSignature="";
    private final Set<String> rejectedMoves=new HashSet<>();
    private String lastMove;
    private static final long TURN_CHECK=300, ACTION_INTERVAL=20, RECOVERY_TIMEOUT=600;
    private Object npcWorld;
    private UUID selectedNpc;
    private String npcType;
    int npcRadius=32;
    private final NpcRotationPolicy npcRotation=new NpcRotationPolicy();
    private final NpcApproach npcApproach=new NpcApproach();
    boolean running(){return switch(state){case SEARCH,WAIT_BATTLE,BATTLE,COOLDOWN,HEAL,RECOVER_BATTLE->true;default->false;};}
    @Override public void onInitializeClient(){
        // Fabric creates the entrypoint instance. The singleton holds the session.
        INSTANCE.register();
    }
    private void register(){
        menu=key("menu",GLFW.GLFW_KEY_F8); select=key("target",GLFW.GLFW_KEY_F7); stop=key("stop",GLFW.GLFW_KEY_F9);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientReceiveMessageEvents.GAME.register((message,overlay)->{healing.message(message,tick);if(running()&&wildFarm&&state==State.SEARCH)hunt.message(message);});
        ScreenEvents.BEFORE_INIT.register((client, screen, w, h)->ScreenKeyboardEvents.allowKeyPress(screen).register((sc,key,scan,mods)->{
            if(stop.matchesKey(key,scan)){halt("Interrompido por atalho");say(client,status);return false;}return true;
        }));
    }
    private KeyBinding key(String id,int code){return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.autofarm."+id,InputUtil.Type.KEYSYM,code,"category.autofarm"));}
    private void set(State s,String msg){state=s;status=msg;if(s==State.STOPPED||s==State.COMPLETE)finishedAt=System.currentTimeMillis();LOG.info("{}: {}",s,msg);}
    void halt(String reason){npcApproach.reset(MinecraftClient.getInstance());hunt.cancel(MinecraftClient.getInstance());healing.cancel(MinecraftClient.getInstance());set(State.STOPPED,reason);battleId=null;expectedWild=null;challengePending=false;}
    private void finish(String reason){npcApproach.reset(MinecraftClient.getInstance());hunt.cancel(MinecraftClient.getInstance());set(State.COMPLETE,reason);battleId=null;}
    private void say(MinecraftClient c,String text){if(c.player!=null)c.player.sendMessage(Text.literal("[AutoFarm] "+text),false);}
    private void selectNpc(MinecraftClient c){
        if(running()){say(c,"Pare a tarefa antes de trocar o alvo.");return;}
        if(c.crosshairTarget instanceof EntityHitResult hit){Entity e=hit.getEntity();
            if(e instanceof NPCEntity || Registries.ENTITY_TYPE.getId(e.getType()).getNamespace().equals("rctmod")){
                selectedNpc=npc=e.getUuid();npcType=Registries.ENTITY_TYPE.getId(e.getType()).toString();npcWorld=c.world;npcName=e.getName().getString();targetName=npcName;say(c,"Treinador selecionado: "+npcName);return;
            }
        }say(c,"Mire em um treinador Cobblemon/RCT e pressione F7.");
    }
    static Pokemon party(int index){return CobblemonClient.INSTANCE.getStorage().getParty().get(index);}
    Pokemon selected(){for(Pokemon p:CobblemonClient.INSTANCE.getStorage().getParty())if(p!=null&&p.getUuid().equals(pokemon))return p;return null;}
    static int ev(Pokemon p,Stats s){return p.getEvs().getOrDefault(s);}
    boolean start(MinecraftClient c){
        if(running())return false;
        if(c.player==null||c.world==null||c.interactionManager==null){halt("Entre no mundo primeiro.");return false;}
        if(CobblemonClient.INSTANCE.getBattle()!=null){halt("Finalize a batalha atual antes de iniciar.");return false;}
        if(!wildBattle()&&(selectedNpc==null||npcType==null||npcWorld!=c.world)){halt("Selecione um treinador com F7.");return false;}
        Pokemon p=party(slot);if(p==null||(!autoHeal&&p.isFainted())){halt("Escolha um Pokémon apto.");return false;}
        if(mode==Mode.EV){
            int total=0; for(Stats s:STATS){int v=goals.getOrDefault(s,0);if(v<0||v>EVs.MAX_STAT_VALUE){halt("Meta de EV inválida.");return false;}total+=Math.max(ev(p,s),v);}
            if(goals.isEmpty()||total>EVs.MAX_TOTAL_VALUE){halt("Metas de EV incompatíveis com os valores atuais.");return false;}
            if(!p.heldItem().isEmpty()){halt("Remova o item segurado no modo EV para evitar modificadores não verificados.");return false;}
        }
        npc=selectedNpc;npcRotation.reset();npcApproach.reset(c);
        pokemon=p.getUuid();world=c.world;targetName=wildBattle()?"Nenhum":npcName;captures=0;if(wildFarm)hunt.reset(c,tick);finishedAt=0;recovery.reset();abandoned=restarts=heals=0;challengePending=forfeitSent=rejected=false;npcHint=RctAvailability.Hint.UNKNOWN;rct.reset();wins=losses=unknown=battles=noProgress=0;initialXp=p.getExperience();initialLevel=p.getLevel();initialPlayerXp=c.player.totalExperience;initialPlayerLevel=c.player.experienceLevel;
        initialEvs.clear();for(Stats s:STATS)initialEvs.put(s,ev(p,s));
        startedAt=System.currentTimeMillis();previousProgress=progress(c,p);nextAction=tick+10;deadline=tick+1200;set(State.SEARCH,"Buscando alvo");return true;
    }
    int progress(MinecraftClient c,Pokemon p){if(mode==Mode.EV)return goals.keySet().stream().mapToInt(s->ev(p,s)).sum();if(mode==Mode.PLAYER)return c.player.totalExperience;return p.getExperience()+ (mode==Mode.BOTH?c.player.totalExperience:0);}
    private boolean hasProgressGoal(){
        return switch(mode){case POKEMON->levelGoal>0;case PLAYER->playerGoal>0;case BOTH->levelGoal>0||playerGoal>0;case EV->true;};
    }
    boolean goalReached(MinecraftClient c,Pokemon p){
        if(mode==Mode.EV)return goals.entrySet().stream().allMatch(e->ev(p,e.getKey())>=e.getValue());
        boolean pg=levelGoal>0&&p.getLevel()>=levelGoal, ug=playerGoal>0&&c.player.experienceLevel>=playerGoal;
        return switch(mode){case POKEMON->pg;case PLAYER->ug;case BOTH->(levelGoal>0||playerGoal>0)&&(levelGoal==0||pg)&&(playerGoal==0||ug);default->false;};
    }
    private void tick(MinecraftClient c){
        tick++;
        hunt.release(c);npcApproach.release(c);
        while(stop.wasPressed()){halt("Interrompido por F9");say(c,status);}
        while(select.wasPressed())selectNpc(c);
        while(menu.wasPressed())if(c.player!=null&&(c.currentScreen==null||c.currentScreen instanceof FarmScreen))c.setScreen(new FarmScreen(this));
        if(!running())return;
        try{step(c);}catch(RuntimeException|LinkageError ex){LOG.error("Falha na automação",ex);halt("Erro: "+ex.getClass().getSimpleName()+" (veja latest.log)");}
    }
    private void step(MinecraftClient c){
        if(c.world==null||c.world!=world||c.player==null||!c.player.isAlive()||c.interactionManager==null){halt("Desconexão, morte ou mudança de dimensão.");return;}
        Pokemon p=selected();if(p==null){halt("Pokémon selecionado saiu da equipe.");return;}
        ClientBattle b=CobblemonClient.INSTANCE.getBattle();
        if(state==State.HEAL){
            var result=healing.step(c,tick);
            if(!status.equals(healing.status())){status=healing.status();LOG.info("Cura: {}",status);}
            if(result==SmartphoneHealing.Result.FAIL){halt(status);return;}
            if(result==SmartphoneHealing.Result.DONE){heals++;nextAction=tick+20;deadline=tick+1200;set(State.SEARCH,"Cura confirmada; buscando alvo");}
            return;
        }
        if(state==State.RECOVER_BATTLE){
            if(b==null){
                battles++;if(forfeitSent||outcome==0)abandoned++;if(outcome==-1)losses++;else if(outcome==1)wins++;
                challengePending=false;restart(c,"Batalha encerrada durante recuperação");return;
            }
            if(!b.getBattleId().equals(battleId)){halt("Batalha diferente durante recuperação.");return;}
            if(tick>=recoveryDeadline){halt("Servidor não confirmou encerramento. Finalize a batalha manualmente.");return;}
            if(!forfeitSent&&b.getMustChoose()&&b.getFirstUnansweredRequest()!=null&&(c.currentScreen==null||c.currentScreen instanceof BattleGUI)){
                var req=b.getFirstUnansweredRequest();
                // Desistência/fuga nativa; somente quando o servidor aceita escolhas.
                submit(c,b,req,b.isPvW()?new FleeAttemptActionResponse():new ForfeitActionResponse());
                forfeitSent=true;status="Desistência enviada; aguardando servidor";LOG.info("{}",status);
            }
            return;
        }
        if(state==State.BATTLE){
            if(b==null){
                battles++;if(outcome==1){wins++;recovery.confirmVictory();if(!wildBattle()){npcRotation.victory(npc,tick,waitTicks());npc=null;npcApproach.reset(c);}}else if(outcome==-1){losses++;challengePending=false;if(autoHeal){restart(c,"Derrota confirmada; preparando recuperação e cura");}else halt("Derrota confirmada.");return;}else{unknown++;halt("Resultado não confirmado; sessão interrompida.");return;}
                battleId=null;challengePending=false;set(State.COOLDOWN,"Aguardando recompensa e cooldown");nextAction=tick+(wildFarm||!wildBattle()?100:Math.max(100,cooldown*20L));return;
            }
            if(!b.getBattleId().equals(battleId)){halt("Batalha diferente.");return;}
            if(tick-battleStart>12000){beginRecovery("Tempo máximo de batalha excedido");return;}
            // Não depende da GUI aberta. Nunca reenvia uma escolha já respondida.
            if(b.getMustChoose()&&tick>=nextCheck&&(c.currentScreen==null||c.currentScreen instanceof BattleGUI)){
                var req=b.getFirstUnansweredRequest();
                if(req!=null){
                    String signature=signature(req);
                    if(!signature.equals(choiceSignature)&&!rejected){
                        choiceSignature=signature;recovery.newTurn();rejectedMoves.clear();lastMove=null;
                    }else if(!signature.equals(choiceSignature)){choiceSignature=signature;}
                    rejected=false;
                    if(recovery.canTryAction()){
                        nextCheck=tick+ACTION_INTERVAL;
                        if(choose(c,b,req)){deadline=tick+TURN_CHECK;return;}
                        if(state!=State.BATTLE)return;
                        // A troca pode deixar o alvo nulo/desmaiado por alguns ticks.
                        // Só contabiliza falha se continuar sem solução por 15 segundos.
                    }else{beginRecovery("Três tentativas de ação sem avanço");return;}
                }
            }
            if(tick>=deadline){
                deadline=tick+TURN_CHECK;
                if(!recovery.recordStall()){beginRecovery("Três verificações sem avanço do turno");return;}
                status="Aguardando turno / troca ("+recovery.stalls()+"/3)";LOG.warn("{}; mustChoose={}, req={}, tela={}",status,b.getMustChoose(),b.getFirstUnansweredRequest()!=null,c.currentScreen==null?"nenhuma":c.currentScreen.getClass().getSimpleName());
            }
            return;
        }
        if(state==State.WAIT_BATTLE||(state==State.SEARCH&&challengePending&&b!=null)){
            if(b!=null){
                var actor=b.getParticipatingActor(c.player.getUuid());
                if(actor==null||b.getSpectating()||b.getBattleFormat().getBattleType().getPokemonPerSide()!=1){halt("Somente batalhas individuais próprias são suportadas.");return;}
                var opponents=Arrays.stream(b.getSides()).filter(s->s!=actor.getSide()).flatMap(s->s.getActors().stream()).toList();
                if(opponents.size()!=1||opponents.getFirst().getType()!=(wildBattle()?ActorType.WILD:ActorType.NPC)){halt("Tipo de batalha inesperado.");return;}
                if(wildBattle()&&!opponents.getFirst().getUuid().equals(expectedWild)){halt("Alvo selvagem não confirmado.");return;}
                if(!wildBattle()&&!opponents.getFirst().getUuid().equals(npc)&&!opponents.getFirst().getDisplayName().getString().equals(targetName)){halt("Treinador da batalha não corresponde ao selecionado.");return;}
                battleId=b.getBattleId();outcome=0;deadline=tick+TURN_CHECK;battleStart=tick;nextCheck=tick+10;choiceSignature="";recovery.newBattle();rejectedMoves.clear();rejected=false;lastMove=null;challengePending=false;set(State.BATTLE,"Batalha em andamento");return;
            }
            if(!wildBattle()){
                Entity trainer=findNpc(c);
                RctAvailability.Hint hint=rct.observe(trainer);
                if(hint!=RctAvailability.Hint.UNKNOWN&&hint!=npcHint){npcHint=hint;status=hint.label+"; aguardando confirmação de batalha";LOG.info("RCT: {}",status);}
            }
            if(tick>=deadline){
                if(wildFarm)challengePending=false;
                // A new RCT busy/cooldown hint is only an observation. Give the
                // original request its full timeout, defer that UUID and wait
                // before any further interaction. Without a hint, keep it pinned.
                if(!wildBattle()&&npcHint!=RctAvailability.Hint.UNKNOWN){
                    npcRotation.defer(npc,tick,Math.max(1200,RctAvailability.retryDelay(waitTicks(),npcHint)));
                    LOG.info("Treinador {} ({}) adiado: {}",npcName,npc,npcHint.label);
                    npc=null;challengePending=false;npcApproach.reset(c);
                    if(recovery.canTryStart()){
                        nextAction=tick+100;deadline=nextAction+1200;
                        set(State.SEARCH,"Treinador ocupado/em cooldown; procurando outro após espera");
                    }else restart(c,"Limite de tentativas com treinadores indisponíveis");
                    return;
                }
                if(recovery.canTryStart()){
                    long wait=wildFarm?100:RctAvailability.retryDelay(waitTicks(),npcHint);
                    nextAction=tick+wait;deadline=nextAction+1200;set(State.SEARCH,(npcHint==RctAvailability.Hint.UNKNOWN?"NPC/Alvo sem resposta":npcHint.label)+"; nova tentativa "+(recovery.starts()+1)+"/3 após espera");
                }else restart(c,"Três tentativas de iniciar sem resposta");
            }
            return;
        }
        if(b!=null){halt("Batalha não solicitada pela tarefa.");return;}
        if(state==State.COOLDOWN){
            if(tick<nextAction)return;
            if(mode==Mode.EV)for(Stats s:STATS)if(!goals.containsKey(s)&&ev(p,s)>initialEvs.get(s)){halt("Ganho de EV indesejado detectado.");return;}
            int now=progress(c,p), oldStreak=noProgress;
            noProgress=ProgressPolicy.nextStreak(noProgress,previousProgress,now);previousProgress=now;
            if(goalReached(c,p)){finish("Meta alcançada.");return;}
            boolean hasGoal=hasProgressGoal();
            if(ProgressPolicy.shouldStop(noProgress,hasGoal)){halt("Três batalhas sem progresso confirmado para a meta.");return;}
            if(ProgressPolicy.shouldWarn(oldStreak,noProgress,hasGoal))LOG.warn("Três batalhas sem ganho de XP detectado; continuando farm sem meta. Verifique o level cap e as recompensas do servidor.");
            set(State.SEARCH,"Buscando próximo alvo");deadline=tick+1200;
        }
        if(goalReached(c,p)){finish("Meta alcançada.");return;}
        if(autoHeal&&!challengePending&&tick>=nextAction&&c.currentScreen==null&&(!wildFarm||!hunt.capturing())&&SmartphoneHealing.teamNeedsHealing()){
            healing.begin(tick);set(State.HEAL,"Equipe precisa de cura (HP, PP ou status)");return;
        }
        if(autoHeal&&challengePending&&tick>=nextAction&&SmartphoneHealing.teamNeedsHealing()){halt("Equipe precisa de cura, mas desafio anterior não foi confirmado; reinicie manualmente.");return;}
        if(p.isFainted()&&!autoHeal){halt("Pokémon selecionado desmaiou.");return;}
        if(c.currentScreen!=null){if(tick>deadline)halt("Tela aberta; ação manual necessária.");return;}
        if(tick<nextAction)return;
        if(p.isFainted()&&(!wildFarm||!hunt.capturing())){halt("Pokémon desmaiado e início anterior não confirmado; reinicie manualmente.");return;}
        if(wildFarm){
            // The client performs ordinary movement/item use. Never launch a new
            // battle while a prior start could still be pending.
            if(challengePending){halt("Desafio anterior ainda pendente; controle manual.");return;}
            var result=hunt.step(c,tick,huntRadius,Cobblemon.INSTANCE.getConfig().getBattleWildMaxDistance(),ballId,catchCommon);
            status=hunt.status();
            if(result==WildHunt.Result.FAIL){halt(status);return;}
            if(result==WildHunt.Result.CAPTURED){captures++;recovery.confirmVictory();return;}
            if(result==WildHunt.Result.BATTLE){
                PokemonEntity e=hunt.battleTarget;
                if(e==null||WildHunt.shiny(e)){halt("Alvo brilhante protegido; nenhum ataque enviado.");return;}
                if(!recovery.tryStart()){restart(c,"Limite de início");return;}
                challengePending=true;expectedWild=e.getPokemon().getUuid();targetName=e.getName().getString();
                new BattleChallengePacket(e.getId(),p.getUuid(),BattleFormat.Companion.getGEN_9_SINGLES()).sendToServer();
                set(State.WAIT_BATTLE,"Desafio selvagem enviado a "+targetName);deadline=tick+300;
            }
            return;
        }
        if(mode==Mode.EV){
            nextAction=tick+20;
            if(!p.heldItem().isEmpty()){halt("Item segurado alterado.");return;}
            for(Stats s:STATS)if(!goals.containsKey(s)&&ev(p,s)>initialEvs.get(s)){halt("Ganho de EV indesejado detectado.");return;}
            double reach=Math.min(radius,Cobblemon.INSTANCE.getConfig().getBattleWildMaxDistance());
            PokemonEntity e=c.world.getEntitiesByClass(PokemonEntity.class,c.player.getBoundingBox().expand(reach),x->x.isAlive()&&x.squaredDistanceTo(c.player)<=reach*reach&&x.getPokemon().isWild()&&!x.isBattling()&&x.canBattle(c.player)&&c.player.canSee(x)&&!WildHunt.shiny(x)&&eligible(x,p)).stream().min(Comparator.comparingDouble(x->x.squaredDistanceTo(c.player))).orElse(null);
            if(e!=null){if(!recovery.tryStart()){restart(c,"Limite de início");return;}challengePending=true;expectedWild=e.getPokemon().getUuid();targetName=e.getName().getString();new BattleChallengePacket(e.getId(),p.getUuid(),BattleFormat.Companion.getGEN_9_SINGLES()).sendToServer();set(State.WAIT_BATTLE,"Desafio "+recovery.starts()+"/3 enviado a "+targetName);deadline=tick+300;return;}
        }else{
            if(tick>deadline){halt("Nenhum treinador idêntico e acessível no raio. Aproxime-se ou aumente o raio.");return;}
            Entity e=findNpc(c);
            // A pending request is pinned to its original UUID; never retarget an ambiguous challenge.
            if(!challengePending){
                if(!matchesNpc(c,e)||!npcRotation.available(npc,tick)){
                    e=pickNpc(c);npc=e==null?null:e.getUuid();npcApproach.reset(c);
                    if(e!=null)LOG.info("Treinador selecionado automaticamente: {} ({})",npcName,npc);
                }
            }
            if(e==null||!matchesNpc(c,e)){
                status=challengePending?"Aguardando treinador da tentativa anterior":"Procurando "+npcName+" em "+npcRadius+" blocos";
                nextAction=tick+10;return;
            }
            if(c.player.isSneaking()){halt("Solte Shift para evitar batalha cooperativa.");return;}
            if(c.player.canInteractWithEntity(e,0)&&c.player.canSee(e)){
                npcApproach.reset(c);
                if(!recovery.tryStart()){restart(c,"Limite de início");return;}
                challengePending=true;npcHint=RctAvailability.Hint.UNKNOWN;rct.beforeInteraction(e);
                c.interactionManager.interactEntity(c.player,e,Hand.MAIN_HAND);
                set(State.WAIT_BATTLE,"Interação "+recovery.starts()+"/3 enviada a "+npcName);deadline=tick+300;return;
            }
            if(challengePending){status="Treinador anterior fora do alcance; aguardando";nextAction=tick+10;return;}
            if(npcApproach.step(c,e,tick)){
                status="Aproximando de "+npcName+" ("+Math.round(Math.sqrt(e.squaredDistanceTo(c.player)))+" blocos)";
                return;
            }
            npcRotation.defer(npc,tick,waitTicks());npc=null;npcApproach.reset(c);
            status="Caminho inseguro ou bloqueado; procurando outro "+npcName;
            nextAction=tick+10;return;
        }
        if(tick>deadline)halt("Nenhum alvo válido no alcance. Aproxime-se manualmente.");
    }
    private boolean eligible(PokemonEntity entity,Pokemon p){
        var yields=entity.getForm().getEvYield();boolean useful=false;
        for(var entry:yields.entrySet()){if(entry.getValue()==null||entry.getValue()<=0)continue;
            if(!(entry.getKey() instanceof Stats s)||!goals.containsKey(s))return false;
            int remaining=goals.get(s)-ev(p,s);if(remaining<=0||entry.getValue()>remaining)return false;useful=true;}
        return useful;
    }
    private boolean choose(MinecraftClient c,ClientBattle b,SingleActionRequest req){
        if(req.getResponse()!=null)return false;
        var own=b.getParticipatingActor(c.player.getUuid());if(own==null)return false;
        ShowdownActionResponse response=null;lastMove=null;
        if(req.getForceSwitch()){
            if(mode==Mode.EV){beginRecovery("Troca necessária durante treino de EV");return false;}
            if(req.getSide()!=null)for(var candidate:req.getSide().getPokemon()){
                if(!candidate.getActive()&&!candidate.getReviving()&&!candidate.getCondition().contains("fnt")&&!candidate.getCondition().startsWith("0")){response=new SwitchActionResponse(candidate.getUuid());break;}}
        }else if(req.getMoveSet()!=null&&req.getActivePokemon()!=null){
            var active=req.getActivePokemon();if(active.getBattlePokemon()==null||active.getBattlePokemon().getHpValue()<=0)return false;var enemy=active.getOppositeOpponent();
            if(!(enemy instanceof ActiveClientBattlePokemon foe)||foe.getBattlePokemon()==null||foe.getBattlePokemon().getHpValue()<=0)return false;
            var opp=foe.getBattlePokemon();
            if(wildBattle()&&(Boolean.TRUE.equals(opp.getProperties().getShiny())||opp.getProperties().getAspects().contains("shiny"))){halt("Shiny detectado na batalha: nenhum golpe será enviado. Capture manualmente.");return false;}
            var form=opp.getSpecies().getForm(opp.getProperties().getAspects());
            List<String> foeTypes=new ArrayList<>();form.getTypes().forEach(t->foeTypes.add(t.getName()));
            List<String> ownTypes=new ArrayList<>();if(req.getSide()!=null)for(var sp:req.getSide().getPokemon())if(sp.getActive())ownTypes.addAll(sp.getTypes());
            if(mode==Mode.EV&&(active.getBattlePokemon()==null||!active.getBattlePokemon().getUuid().equals(pokemon))){beginRecovery("Pokémon ativo diferente do escolhido para EV");return false;}
            double best=0;
            for(var move:req.getMoveSet().getMoves()){
                if(move.getDisabled()||move.getPp()<=0||rejectedMoves.contains(move.getId()))continue;var template=Moves.getByName(move.getId());if(template==null)continue;
                var kind=move.getTarget();if(kind==MoveTarget.self||kind==MoveTarget.allies||kind==MoveTarget.allySide||kind==MoveTarget.allyTeam||kind==MoveTarget.adjacentAlly||kind==MoveTarget.adjacentAllyOrSelf)continue;
                String target=null;var fn=kind.getTargetList();if(fn!=null){var targets=fn.invoke(active);if(targets==null||targets.isEmpty())continue;else if(targets.contains(foe))target=foe.getPNX();else continue;}
                double value=TypeScore.score(template.getPower(),template.getAccuracy(),template.getElementalType().getName(),ownTypes,foeTypes);
                if(value>best){best=value;response=new MoveActionResponse(move.getId(),target,null);lastMove=move.getId();}
            }
        }
        if(response==null){
            if(autoHeal&&req.getMoveSet()!=null&&!req.getMoveSet().getMoves().isEmpty()&&req.getMoveSet().getMoves().stream().allMatch(m->m.getPp()<=0))beginRecovery("PP esgotado; preparando cura após batalha");
            return false;
        }
        if(!recovery.tryAction())return false;
        submit(c,b,req,response);
        status="Ação "+recovery.actions()+"/3 enviada";LOG.info("{}: {}",status,response.getClass().getSimpleName());return true;
    }
    public void readOutcome(Text t){
        if(state!=State.BATTLE&&state!=State.RECOVER_BATTLE)return;var c=MinecraftClient.getInstance();if(c.player==null)return;
        var b=CobblemonClient.INSTANCE.getBattle();if(b==null||!b.getBattleId().equals(battleId))return;
        if(t.getContent() instanceof TranslatableTextContent tr){String key=tr.getKey();if((key.equals("cobblemon.battle.win")||key.equals("cobblemon.battle.lose"))&&tr.getArgs().length==1){Object arg=tr.getArgs()[0];String name=arg instanceof Text tx?tx.getString():String.valueOf(arg);
            var own=b.getParticipatingActor(c.player.getUuid());if(own!=null){boolean local=name.equals(own.getDisplayName().getString())||name.equals(c.player.getName().getString());boolean enemy=Arrays.stream(b.getSides()).filter(s->s!=own.getSide()).flatMap(s->s.getActors().stream()).anyMatch(a->name.equals(a.getDisplayName().getString()));
                if(local&&!enemy)outcome=key.endsWith(".win")?1:-1;else if(enemy&&!local)outcome=key.endsWith(".win")?-1:1;}}
        }
        for(Text child:t.getSiblings())readOutcome(child);
    }
    public void invalidChoice(){
        if(state==State.RECOVER_BATTLE){halt("Servidor recusou a desistência; controle manual.");return;}
        if(state==State.BATTLE){rejected=true;if(lastMove!=null)rejectedMoves.add(lastMove);nextCheck=tick+ACTION_INTERVAL;LOG.warn("Servidor recusou ação {}/3",recovery.actions());}
    }
    private String signature(SingleActionRequest req){
        StringBuilder s=new StringBuilder().append(req.getForceSwitch());
        if(req.getActivePokemon()!=null){var active=req.getActivePokemon();appendPokemon(s,active.getBattlePokemon());var foe=active.getOppositeOpponent();if(foe instanceof ActiveClientBattlePokemon other)appendPokemon(s,other.getBattlePokemon());}
        if(req.getMoveSet()!=null)for(var m:req.getMoveSet().getMoves())s.append('|').append(m.getId()).append(':').append(m.getPp()).append(':').append(m.getDisabled());
        if(req.getSide()!=null)for(var sp:req.getSide().getPokemon())s.append('|').append(sp.getUuid()).append(':').append(sp.getCondition()).append(':').append(sp.getActive());
        return s.toString();
    }
    private void appendPokemon(StringBuilder s,ClientBattlePokemon p){if(p!=null)s.append('|').append(p.getUuid()).append(':').append(p.getHpValue());else s.append("|null");}
    private void submit(MinecraftClient c,ClientBattle b,SingleActionRequest req,ShowdownActionResponse response){
        if(c.currentScreen instanceof BattleGUI gui)gui.selectAction(req,response);
        else{req.setResponse(response);b.checkForFinishedChoosing();}
    }
    private Entity findNpc(MinecraftClient c){if(c.world!=null&&npc!=null)for(Entity e:c.world.getEntities())if(npc.equals(e.getUuid()))return e;return null;}
    private boolean matchesNpc(MinecraftClient c,Entity e){
        return e!=null&&e.isAlive()&&NpcRotationPolicy.matches(npcName,npcType,e.getName().getString(),Registries.ENTITY_TYPE.getId(e.getType()).toString())&&NpcRotationPolicy.inRadius(e.squaredDistanceTo(c.player),npcRadius);
    }
    private Entity pickNpc(MinecraftClient c){
        npcRotation.prune(tick);Entity best=null;
        Comparator<Entity> order=Comparator.<Entity,Boolean>comparing(e->npcRotation.wasLastDefeated(e.getUuid()))
            .thenComparing(e->!(c.player.canInteractWithEntity(e,0)&&c.player.canSee(e)))
            .thenComparingDouble(e->e.squaredDistanceTo(c.player))
            .thenComparing(Entity::getUuid);
        for(Entity e:c.world.getEntities())if(matchesNpc(c,e)&&npcRotation.available(e.getUuid(),tick)&&(best==null||order.compare(e,best)<0))best=e;
        return best;
    }
    private long waitTicks(){return Math.max(100,cooldown*20L);}
    private void beginRecovery(String reason){
        if(state!=State.BATTLE)return;
        forfeitSent=false;recoveryDeadline=tick+RECOVERY_TIMEOUT;set(State.RECOVER_BATTLE,reason+"; aguardando oportunidade de desistir");
    }
    private void restart(MinecraftClient c,String reason){
        if(CobblemonClient.INSTANCE.getBattle()!=null){halt("Batalha ainda ativa; reinício inseguro.");return;}
        if(!recovery.tryRestart()){halt(reason+"; limite de 3 reinícios consecutivos.");return;}
        restarts++;battleId=null;forfeitSent=rejected=false;choiceSignature="";rejectedMoves.clear();
        long delay=Math.min(6000,waitTicks()*(1L<<Math.min(3,recovery.restarts())));
        nextAction=tick+delay;deadline=nextAction+1200;set(State.SEARCH,reason+"; reinício "+recovery.restarts()+"/3 em ~"+delay/20+"s");say(c,status);
    }
    String displayStatus(){
        if(state==State.HEAL)return healing.display(tick);
        if((state==State.SEARCH||state==State.COOLDOWN)&&tick<nextAction)return status+" (~"+((nextAction-tick+19)/20)+"s)";
        return status;
    }
    String stats(MinecraftClient c){return "Batalhas: "+battles+" | Capt: "+captures+" | V: "+wins+" | D: "+losses+" | ?: "+unknown+" | Ab: "+abandoned+" | R: "+restarts+" | Curas: "+heals+" | "+(startedAt==0?0:((running()?System.currentTimeMillis():finishedAt)-startedAt)/1000)+"s";}
    String gains(MinecraftClient c){Pokemon p=pokemon==null?null:selected();if(p==null||c.player==null)return "Progresso indisponível";if(mode==Mode.EV){StringJoiner j=new StringJoiner(" | ");for(Stats s:goals.keySet())j.add(s.name()+": "+ev(p,s)+"/"+goals.get(s));return j.toString();}return "Pokémon XP Δ "+(p.getExperience()-initialXp)+" | Lv "+p.getLevel()+" | Jogador XP Δ "+(c.player.totalExperience-initialPlayerXp)+" | Lv "+c.player.experienceLevel;}
}
