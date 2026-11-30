package autofarm;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.item.PokeBallItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import java.util.*;

/** Walks with normal movement keys, uses normal inventory and item interactions. */
final class WildHunt {
    enum Result { WAIT, BATTLE, CAPTURED, FAIL }
    private Vec3d home;
    private UUID target;
    private boolean protectedTarget, walking, capture, sent, success, brokeFree;
    private long next, expires, stuckAt, scanAt;
    private int attempts, patrol, blocked, swaps;
    private Vec3d lastPosition;
    private String refusal, status="";
    PokemonEntity battleTarget;

    void reset(MinecraftClient c,long tick){release(c);home=c.player.getPos();target=null;capture=sent=success=brokeFree=protectedTarget=false;attempts=patrol=blocked=swaps=0;next=scanAt=tick;lastPosition=home;stuckAt=tick;refusal=null;battleTarget=null;}
    void release(MinecraftClient c){if(walking){c.options.forwardKey.setPressed(false);walking=false;}}
    void cancel(MinecraftClient c){release(c);target=null;capture=sent=false;battleTarget=null;}
    String status(){return status;}
    boolean capturing(){return capture||sent;}
    static boolean shiny(PokemonEntity e){return HuntPolicy.shiny(e.getPokemon().getShiny(),e.getAspects().contains("shiny"));}
    static String itemId(ItemStack s){return Registries.ITEM.getId(s.getItem()).toString();}
    static SortedMap<String,Integer> balls(MinecraftClient c){
        SortedMap<String,Integer> result=new TreeMap<>();if(c==null||c.player==null)return result;
        for(int i=0;i<36;i++){var s=c.player.getInventory().getStack(i);if(s.getItem() instanceof PokeBallItem)result.merge(itemId(s),s.getCount(),Integer::sum);}
        return result;
    }
    static String nextBall(MinecraftClient c,String current){var ids=new ArrayList<>(balls(c).keySet());ids.addFirst("");return ids.get((ids.indexOf(current)+1)%ids.size());}
    static String ballLabel(MinecraftClient c,String id){var b=balls(c);if(id.isEmpty())return "Auto (sem Master Ball): "+b.entrySet().stream().filter(e->!e.getKey().endsWith(":master_ball")).mapToInt(Map.Entry::getValue).sum();return id+" x"+b.getOrDefault(id,0);}
    private boolean match(ItemStack s,String id){return s.getItem() instanceof PokeBallItem&&!s.isEmpty()&&(id.isEmpty()?!itemId(s).endsWith(":master_ball"):itemId(s).equals(id));}
    private boolean eligible(PokemonEntity e,MinecraftClient c,int radius){return e.isAlive()&&e.getPokemon().isWild()&&!e.isBattling()&&!e.isBattleClone()&&e.getPos().squaredDistanceTo(home)<=radius*(double)radius&&e.getPos().squaredDistanceTo(c.player.getPos())<=radius*(double)radius;}
    private PokemonEntity find(MinecraftClient c,int radius){return c.world.getEntitiesByClass(PokemonEntity.class,c.player.getBoundingBox().expand(radius),e->eligible(e,c,radius)).stream().filter(e->e.getUuid().equals(target)).findFirst().orElse(null);}
    private PokemonEntity pick(MinecraftClient c,int radius){return c.world.getEntitiesByClass(PokemonEntity.class,c.player.getBoundingBox().expand(radius),e->eligible(e,c,radius)&&!e.isBusy()&&(shiny(e)||e.canBattle(c.player)))
        .stream().min(Comparator.<PokemonEntity,Boolean>comparing(e->!shiny(e)).thenComparingDouble(e->e.squaredDistanceTo(c.player))).orElse(null);}
    private Result fail(MinecraftClient c,String s){release(c);status=s;return Result.FAIL;}
    private void aim(MinecraftClient c,Vec3d pos){var d=pos.subtract(c.player.getEyePos());c.player.setYaw((float)Math.toDegrees(Math.atan2(-d.x,d.z)));c.player.setPitch((float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));}
    private boolean hazard(MinecraftClient c,BlockPos p){var s=c.world.getBlockState(p);String name=Registries.BLOCK.getId(s.getBlock()).getPath();return !s.getFluidState().isEmpty()||name.contains("lava")||name.contains("fire")||name.contains("cactus")||name.contains("magma")||name.contains("powder_snow")||name.contains("campfire")||name.contains("berry_bush");}
    private boolean walk(MinecraftClient c,Vec3d dest,int radius){
        release(c);var p=c.player;var diff=dest.subtract(p.getPos());double n=Math.hypot(diff.x,diff.z);if(n<0.6)return false;
        var d=new Vec3d(diff.x/n*0.85,0,diff.z/n*0.85);var nextPos=p.getPos().add(d);if(nextPos.squaredDistanceTo(home)>radius*(double)radius)return false;
        var feet=BlockPos.ofFloored(nextPos);var support=BlockPos.ofFloored(nextPos.add(0,-0.2,0));
        if(!p.isOnGround()||!c.world.isChunkLoaded(feet)||!c.world.isSpaceEmpty(p,p.getBoundingBox().offset(d))||c.world.getBlockState(support).getCollisionShape(c.world,support).isEmpty()||hazard(c,feet)||hazard(c,feet.up())||hazard(c,support))return false;
        aim(c,new Vec3d(dest.x,p.getEyePos().y,dest.z));c.options.forwardKey.setPressed(true);walking=true;return true;
    }
    Result step(MinecraftClient c,long tick,int radius,double battleReach,String ballId,boolean catchCommon){
        release(c);battleTarget=null;
        if(c.currentScreen!=null){status="Caça pausada: tela aberta";return Result.WAIT;}
        if(home==null)return fail(c,"Área de caça não iniciada");
        if(c.player.getPos().squaredDistanceTo(home)>radius*(double)radius+4)return fail(c,"Saiu da área de caça");
        if(tick<next)return Result.WAIT;
        if(success){target=null;capture=sent=success=protectedTarget=false;status="Captura confirmada por mensagem do jogo";next=tick+40;return Result.CAPTURED;}
        if(refusal!=null)return fail(c,refusal);
        PokemonEntity e=target==null?null:find(c,radius);
        if(sent){
            if(brokeFree){sent=brokeFree=false;next=tick+20;return Result.WAIT;}
            if(tick<expires){status="Aguardando resultado da captura ("+attempts+"/3)";return Result.WAIT;}
            return fail(c,"Captura sem confirmação; confira o Pokémon antes de retomar");
        }
        if(target!=null&&e==null){if(protectedTarget||capture)return fail(c,"Alvo de captura saiu de alcance; procure-o manualmente");target=null;}
        if(tick>=scanAt&&!capture){scanAt=tick+10;var candidate=pick(c,radius);if(e==null||(candidate!=null&&shiny(candidate)&&!protectedTarget)){e=candidate;if(e!=null){target=e.getUuid();protectedTarget=shiny(e);capture=HuntPolicy.capture(protectedTarget,catchCommon);attempts=swaps=0;stuckAt=tick;lastPosition=c.player.getPos();blocked=0;}}}
        if(e==null){
            if(c.player.getPos().squaredDistanceTo(lastPosition)>0.25){lastPosition=c.player.getPos();stuckAt=tick;blocked=0;}
            if(tick-stuckAt>100){patrol=(patrol+1)%8;stuckAt=tick;if(++blocked>=8)return fail(c,"Exploração sem avanço; verifique o terreno");}
            double a=patrol*Math.PI/4;Vec3d dest=home.add(Math.cos(a)*radius*0.7,0,Math.sin(a)*radius*0.7);
            if(Math.hypot(dest.x-c.player.getX(),dest.z-c.player.getZ())<0.8){patrol=(patrol+1)%8;blocked=0;stuckAt=tick;return Result.WAIT;}
            if(!walk(c,dest,radius)){patrol=(patrol+1)%8;next=tick+10;if(++blocked>=8)return fail(c,"Sem caminho seguro para explorar; use terreno aberto");}
            status="Explorando área em busca de selvagens";return Result.WAIT;
        }
        if(shiny(e)){protectedTarget=true;capture=true;}
        status=(capture?"Captura: ":"Perseguindo: ")+e.getName().getString()+(protectedTarget?" [SHINY]":"");
        double dist=e.squaredDistanceTo(c.player);double reach=capture?2.5:Math.max(1,Math.min(3.5,battleReach));
        if(e.isBusy()||e.isBattling()){if(tick-stuckAt>300)return fail(c,"Alvo ocupado por tempo excessivo");return Result.WAIT;}
        if(dist>reach*reach||!c.player.canSee(e)){
            if(c.player.getPos().squaredDistanceTo(lastPosition)>0.25){lastPosition=c.player.getPos();stuckAt=tick;}
            if(tick-stuckAt>200){if(capture)return fail(c,"Sem caminho seguro até o alvo de captura");target=null;patrol=(patrol+1)%8;next=tick+20;return Result.WAIT;}
            if(!walk(c,e.getPos(),radius)){next=tick+5;}return Result.WAIT;
        }
        if(!capture){if(!e.canBattle(c.player)){target=null;next=tick+20;return Result.WAIT;}battleTarget=e;target=null;return Result.BATTLE;}
        if(e.isUncatchable())return fail(c,"Alvo não pode ser capturado pelo servidor");
        if(!HuntPolicy.canThrow(attempts))return fail(c,"Três tentativas de captura; controle manual para proteger o alvo");
        var inv=c.player.getInventory();
        int chosen=-1;for(int i=0;i<36;i++)if(match(inv.getStack(i),ballId)){chosen=i;break;}
        if(chosen<0)return fail(c,"Sem Pokébolas selecionadas no inventário; reabasteça pela mochila");
        if(chosen>=9){
            if(++swaps>3)return fail(c,"Transferência de Pokébola não confirmada");
            // Normal vanilla SWAP with current hotbar slot; no direct stack mutation.
            var handler=c.player.playerScreenHandler;
            if(c.player.currentScreenHandler!=handler||!handler.getCursorStack().isEmpty())return fail(c,"Inventário não está pronto para trocar a Pokébola");
            for(var slot:handler.slots)if(slot.inventory==inv&&slot.getIndex()==chosen){c.interactionManager.clickSlot(handler.syncId,slot.id,inv.selectedSlot,SlotActionType.SWAP,c.player);next=tick+8;return Result.WAIT;}
            return fail(c,"Slot de Pokébola não encontrado");
        }
        swaps=0;inv.selectedSlot=chosen;
        // Aim at center of hitbox. Normal throw has a small upward offset.
        aim(c,e.getBoundingBox().getCenter());c.player.setPitch(c.player.getPitch()+5);
        if(!match(c.player.getMainHandStack(),ballId))return fail(c,"Pokébola não confirmada na mão");
        attempts++;sent=true;success=brokeFree=false;expires=tick+300;next=tick+10;
        c.interactionManager.interactItem(c.player,Hand.MAIN_HAND);status="Pokébola lançada ("+attempts+"/3)";return Result.WAIT;
    }
    void message(Text t){if(!sent)return;if(t.getContent() instanceof TranslatableTextContent tr){switch(tr.getKey()){
        case "cobblemon.capture.succeeded" -> success=true;
        case "cobblemon.capture.broke_free" -> brokeFree=true;
        case "cobblemon.capture.busy", "cobblemon.capture.cannot_be_caught", "cobblemon.capture.in_battle", "cobblemon.capture.not_single", "cobblemon.capture.not_wild", "cobblemon.capture.not_your_turn", "cobblemon.capture.you_in_battle" -> refusal="Servidor recusou a captura: "+t.getString();
        default -> {}
    }}for(Text child:t.getSiblings())message(child);}
}
