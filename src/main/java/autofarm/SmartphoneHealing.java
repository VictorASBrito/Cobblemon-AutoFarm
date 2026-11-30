package autofarm;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.nbp.cobblemon_smartphone.CobblemonSmartphone;
import com.nbp.cobblemon_smartphone.actions.HealAction;
import com.nbp.cobblemon_smartphone.api.SmartphoneActionRegistry;
import com.nbp.cobblemon_smartphone.api.SmartphoneHiddenActions;
import com.nbp.cobblemon_smartphone.client.FabricSmartphoneKeybindHandler;
import com.nbp.cobblemon_smartphone.client.gui.SmartphoneScreen;
import com.nbp.cobblemon_smartphone.client.gui.SmartphoneBatteryRenderer;
import com.nbp.cobblemon_smartphone.compat.SmartphoneCompatManager;
import com.nbp.cobblemon_smartphone.energy.SmartphoneEnergyHelperKt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;

/** Calls the existing phone UI action; the server alone performs and authorizes healing. */
final class SmartphoneHealing {
    enum Result { WAIT, DONE, FAIL }
    private enum Phase { IDLE, OPEN, CLICK, CONFIRM }
    private final HealingPolicy policy = new HealingPolicy();
    private Phase phase=Phase.IDLE;
    private Screen ownedScreen;
    private long next, deadline, sentAt, healthySince=-1, cooldown=-1;
    private String refusal, status="";
    private boolean successMessage;

    static boolean needsHealing(Pokemon p) {
        return p!=null && HealingPolicy.needsHealing(p.getCurrentHealth(),p.getMaxHealth(),p.getStatus()!=null,
            p.getMoveSet().getMoves().stream().anyMatch(m->m.getCurrentPp()<=0));
    }
    static boolean teamNeedsHealing() {
        for(Pokemon p:CobblemonClient.INSTANCE.getStorage().getParty()) if(needsHealing(p)) return true;
        return false;
    }
    void begin(long tick) {
        policy.reset(); phase=Phase.OPEN; next=tick; deadline=tick+HealingPolicy.CONFIRM_TIMEOUT;
        ownedScreen=null; refusal=null; cooldown=-1; successMessage=false; healthySince=-1; status="Preparando cura pelo celular";
    }
    String status(){return status;}
    String display(long tick){return phase==Phase.OPEN&&tick<next?status+" (~"+((next-tick+19)/20)+"s)":status;}
    void cancel(MinecraftClient c){
        if(ownedScreen!=null&&c.currentScreen==ownedScreen)c.setScreen(null);
        ownedScreen=null;phase=Phase.IDLE;
    }
    private Result fail(MinecraftClient c,String reason){cancel(c);status=reason;return Result.FAIL;}
    private Result done(MinecraftClient c){cancel(c);status="Cura confirmada pelos dados da equipe";return Result.DONE;}
    private String checkPhone(MinecraftClient c){
        if(c.player==null)return "Jogador indisponível";
        ItemStack phone=SmartphoneCompatManager.INSTANCE.getSmartphone(c.player);
        if(phone==null||phone.isEmpty())return "Celular não encontrado no inventário/acessórios";
        var action=HealAction.INSTANCE;
        if(!action.isEnabled()||SmartphoneHiddenActions.INSTANCE.isHidden(action.getId())||
           SmartphoneActionRegistry.INSTANCE.getEnabledActions().stream().noneMatch(a->a.getId().equals(action.getId())))return "Ação de cura desativada ou oculta no celular";
        var energy=CobblemonSmartphone.INSTANCE.getConfig().getEnergy();
        ItemStack actual=SmartphoneBatteryRenderer.INSTANCE.resolveSmartphone(phone);
        if(actual==null||actual.isEmpty())return "Celular indisponível";
        int cost=energy.getCost(action.getId());
        if(energy.getEnableEnergy()&&cost>0&&!SmartphoneEnergyHelperKt.hasEnoughEnergy(actual,cost))return "Bateria insuficiente para curar ("+cost+" FE)";
        return null;
    }
    Result step(MinecraftClient c,long tick){
        if(phase==Phase.IDLE)return fail(c,"Estado de cura inválido");
        if(CobblemonClient.INSTANCE.getBattle()!=null)return fail(c,"Batalha ativa; cura não permitida");
        if(refusal!=null)return fail(c,refusal);
        if(phase==Phase.CONFIRM){
            if(!teamNeedsHealing()){
                if(healthySince<0)healthySince=tick;
                if(tick-healthySince>=HealingPolicy.SETTLE)return done(c);
            }else healthySince=-1;
            if(cooldown>=0){
                if(!policy.canTry())return fail(c,"Limite de 3 solicitações de cura atingido");
                next=tick+cooldown;deadline=next+HealingPolicy.CONFIRM_TIMEOUT;cooldown=-1;phase=Phase.OPEN;
                status="Celular em cooldown; aguardando servidor";return Result.WAIT;
            }
            if(tick>=deadline)return fail(c,successMessage?"Servidor informou cura, mas a equipe não confirmou HP/PP/status":"Sem confirmação de cura; verifique o celular manualmente");
            return Result.WAIT;
        }
        if(!teamNeedsHealing())return done(c);
        if(tick>=deadline)return fail(c,"Não foi possível abrir/acionar o celular no prazo");
        if(tick<next)return Result.WAIT;
        if(phase==Phase.OPEN){
            if(c.currentScreen!=null)return Result.WAIT;
            String problem=checkPhone(c);if(problem!=null)return fail(c,problem);
            if(!policy.canTry())return fail(c,"Limite de cura atingido");
            FabricSmartphoneKeybindHandler.INSTANCE.handleKeybind();
            if(!(c.currentScreen instanceof SmartphoneScreen))return fail(c,"O celular não abriu pelo atalho nativo");
            ownedScreen=c.currentScreen; phase=Phase.CLICK;next=tick+HealingPolicy.OPEN_DELAY;status="Celular aberto; preparando cura";
            return Result.WAIT;
        }
        if(c.currentScreen!=ownedScreen)return fail(c,"Tela do celular foi fechada ou substituída");
        String problem=checkPhone(c);if(problem!=null)return fail(c,problem);
        if(!policy.trySend())return fail(c,"Limite de cura atingido");
        phase=Phase.CONFIRM;sentAt=tick;deadline=tick+HealingPolicy.CONFIRM_TIMEOUT;healthySince=-1;successMessage=false;
        status="Cura solicitada ("+policy.attempts()+"/3); aguardando HP/PP/status";
        HealAction.INSTANCE.onClick(); // same operation as the actual healing button
        ownedScreen=null;
        return Result.WAIT;
    }
    void message(Text message,long tick){
        if(phase!=Phase.CONFIRM||tick<sentAt)return;
        if(message.getContent() instanceof TranslatableTextContent tr){
            switch(tr.getKey()){
                case "message.nbp.heal.cooldown" -> {
                    Object[] args=tr.getArgs();long wait=args.length==1?HealingPolicy.cooldownTicks(args[0]):-1;
                    if(wait<0)refusal="Cooldown da cura não pôde ser interpretado com segurança";else cooldown=wait;
                }
                case "message.nbp.heal.disabled" -> refusal="Servidor desativou a cura do celular";
                case "message.nbp.heal.battle_error" -> refusal="Servidor recusou cura durante batalha";
                case "message.cobblemon_smartphone.insufficient_energy" -> refusal="Servidor informou energia insuficiente";
                case "message.nbp.heal.success" -> successMessage=true;
                default -> {}
            }
        }
        for(Text child:message.getSiblings())message(child,tick);
    }
}
