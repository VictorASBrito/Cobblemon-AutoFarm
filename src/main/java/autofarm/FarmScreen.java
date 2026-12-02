package autofarm;

import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import java.util.function.IntConsumer;

final class FarmScreen extends Screen {
    private final AutoFarmClient farm;
    private int x,y,w;
    private boolean locked;
    private final String[] names={"HP","Attack","Defense","Sp. Attack","Sp. Defense","Speed"};
    FarmScreen(AutoFarmClient farm){super(Text.literal("Cobblemon AutoFarm"));this.farm=farm;}
    @Override protected void init(){
        w=Math.min(width-12,420);x=(width-w)/2;y=Math.max(4,(height-263)/2);locked=farm.running();
        int t=(w-12)/4;
        btn("XP Pokémon",x,y+20,t,()->mode(AutoFarmClient.Mode.POKEMON),!locked);
        btn("XP jogador",x+t+4,y+20,t,()->mode(AutoFarmClient.Mode.PLAYER),!locked);
        btn("EVs",x+2*(t+4),y+20,t,()->mode(AutoFarmClient.Mode.EV),!locked);
        btn("Selvagens",x+3*(t+4),y+20,t,()->{farm.mode=AutoFarmClient.Mode.BOTH;farm.wildFarm=true;farm.levelGoal=farm.playerGoal=0;clearAndInit();},!locked);
        btn(pokemonLabel(),x,y+45,w,()->{farm.slot=(farm.slot+1)%6;clearAndInit();},!locked);
        if(farm.wildFarm){
            btn(farm.catchCommon?"Capturar comuns: SIM":"Capturar comuns: NÃO (apenas shiny)",x,y+70,w,()->{farm.catchCommon=!farm.catchCommon;clearAndInit();},!locked);
            numeric(x+w-48,y+94,44,farm.huntRadius,48,n->farm.huntRadius=Math.max(8,n));
            btn("Bolas: "+WildHunt.ballLabel(client,farm.ballId),x,y+115,w,()->{farm.ballId=WildHunt.nextBall(client,farm.ballId);clearAndInit();},!locked);
        }else if(farm.mode==AutoFarmClient.Mode.EV){
            for(int i=0;i<6;i++){
                Stats stat=AutoFarmClient.STATS[i];int bx=x+(i%2)*(w/2);int by=y+72+(i/2)*21;
                numeric(bx+w/2-48,by,44,farm.goals.getOrDefault(stat,0),252,n->{if(n==0)farm.goals.remove(stat);else farm.goals.put(stat,n);});
            }
            numeric(x+w-48,y+136,44,farm.radius,48,n->farm.radius=Math.max(1,n));
        }else{
            btn(farm.mode==AutoFarmClient.Mode.BOTH?"XP simultâneo: SIM":"XP simultâneo: NÃO",x,y+70,w,()->mode(farm.mode==AutoFarmClient.Mode.BOTH?AutoFarmClient.Mode.POKEMON:AutoFarmClient.Mode.BOTH),!locked);
            if(farm.mode!=AutoFarmClient.Mode.PLAYER)numeric(x+w-48,y+94,44,farm.levelGoal,100,n->farm.levelGoal=n);
            if(farm.mode!=AutoFarmClient.Mode.POKEMON)numeric(x+w-48,y+115,44,farm.playerGoal,10000,n->farm.playerGoal=n);
            numeric(x+w-48,y+136,44,farm.cooldown,300,n->farm.cooldown=Math.max(5,n));
            numeric(x+w-48,y+155,44,farm.npcRadius,64,n->farm.npcRadius=Math.max(8,n));
        }
        btn(farm.autoHeal?"Cura automática: SIM":"Cura automática: NÃO",x,y+176,w,()->{farm.autoHeal=!farm.autoHeal;clearAndInit();},!locked);
        btn("START",x,y+236,(w-8)/2,()->{if(client!=null&&farm.start(client))close();else clearAndInit();},!locked);
        btn("STOP",x+(w+8)/2,y+236,(w-8)/2,()->{farm.halt("Interrompido pelo menu");clearAndInit();},locked);
    }
    private void mode(AutoFarmClient.Mode mode){farm.wildFarm=false;farm.mode=mode;clearAndInit();}
    private String pokemonLabel(){Pokemon p=AutoFarmClient.party(farm.slot);return "Slot "+(farm.slot+1)+": "+(p==null?"vazio":p.getDisplayName(false).getString()+" - Lv. "+p.getLevel());}
    private void btn(String label,int bx,int by,int bw,Runnable action,boolean enabled){var b=ButtonWidget.builder(Text.literal(label),v->action.run()).dimensions(bx,by,bw,19).build();b.active=enabled;addDrawableChild(b);}
    private void numeric(int bx,int by,int bw,int value,int max,IntConsumer setter){var f=new TextFieldWidget(textRenderer,bx,by,bw,18,Text.literal("Meta"));f.setMaxLength(5);f.setTextPredicate(s->s.isEmpty()||s.matches("[0-9]{1,5}"));f.setText(Integer.toString(value));f.setEditable(!locked);f.setChangedListener(s->{try{setter.accept(Math.min(max,s.isEmpty()?0:Integer.parseInt(s)));}catch(NumberFormatException ignored){}});addDrawableChild(f);}
    @Override public void tick(){super.tick();if(locked!=farm.running())clearAndInit();}
    @Override public boolean shouldPause(){return false;}
    // O fundo personalizado ja e desenhado em render(); evita o blur vanilla
    // sobre textos desenhados antes de Screen.render().
    @Override public void renderBackground(DrawContext context,int mouseX,int mouseY,float delta){}
    @Override public void render(DrawContext context,int mouseX,int mouseY,float delta){
        context.fill(0,0,width,height,0xCF10151D);context.fill(x-4,y-3,x+w+4,y+258,0xF025303C);
        context.drawCenteredTextWithShadow(textRenderer,title,width/2,y+3,0xF0F5FF);
        if(farm.wildFarm){
            context.drawTextWithShadow(textRenderer,"Raio da caça (8–48 blocos)",x+2,y+99,0xDDE5EE);
            drawTrimmed(context,"Loot: configure Pickup Upgrade na mochila",x+2,y+141,0xDDE5EE);
        }else if(farm.mode==AutoFarmClient.Mode.EV){
            for(int i=0;i<6;i++){int bx=x+(i%2)*(w/2);int by=y+72+(i/2)*21;context.drawTextWithShadow(textRenderer,names[i],bx+2,by+5,0xDDE5EE);}
            context.drawTextWithShadow(textRenderer,"Raio (limitado ao alcance real)",x+2,y+141,0xDDE5EE);
        }else{
            if(farm.mode!=AutoFarmClient.Mode.PLAYER)context.drawTextWithShadow(textRenderer,"Meta nível Pokémon (0 = sem meta)",x+2,y+99,0xDDE5EE);
            if(farm.mode!=AutoFarmClient.Mode.POKEMON)context.drawTextWithShadow(textRenderer,"Meta nível jogador (0 = sem meta)",x+2,y+120,0xDDE5EE);
            context.drawTextWithShadow(textRenderer,"Espera mínima por treinador (s)",x+2,y+141,0xDDE5EE);
            context.drawTextWithShadow(textRenderer,"Raio de busca NPC (8–64 blocos)",x+2,y+160,0xDDE5EE);
        }
        drawTrimmed(context,((farm.wildFarm||farm.mode==AutoFarmClient.Mode.EV)?"Alvo: "+farm.targetName:"NPC: "+farm.npcName)+" | "+farm.displayStatus(),x+2,y+200,0xF6D98A);
        if(client!=null){drawTrimmed(context,farm.stats(client),x+2,y+212,0xA9D9C6);drawTrimmed(context,farm.gains(client),x+2,y+224,0xDDE5EE);}
        super.render(context,mouseX,mouseY,delta);
    }
    private void drawTrimmed(DrawContext c,String s,int px,int py,int color){c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,w-4),px,py,color);}
}
