package autofarm.mixin;
import autofarm.AutoFarmClient;
import com.cobblemon.mod.common.client.net.battle.BattleMessageHandler;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMessagePacket;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=BattleMessageHandler.class,remap=false)
abstract class BattleMessageMixin {
    @Inject(target=@Desc(value="handle",args={BattleMessagePacket.class,MinecraftClient.class}),at=@At("HEAD"),remap=false)
    private void autofarm$observe(BattleMessagePacket packet,MinecraftClient client,CallbackInfo ci){
        if(client.isOnThread())packet.getMessages().forEach(AutoFarmClient.INSTANCE::readOutcome);
    }
}
