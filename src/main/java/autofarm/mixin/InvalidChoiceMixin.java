package autofarm.mixin;
import autofarm.AutoFarmClient;
import com.cobblemon.mod.common.client.net.battle.BattleMadeInvalidChoiceHandler;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMadeInvalidChoicePacket;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=BattleMadeInvalidChoiceHandler.class,remap=false)
abstract class InvalidChoiceMixin {
    @Inject(target=@Desc(value="handle",args={BattleMadeInvalidChoicePacket.class,MinecraftClient.class}),at=@At("HEAD"),remap=false)
    private void autofarm$observe(BattleMadeInvalidChoicePacket packet,MinecraftClient client,CallbackInfo ci){
        if(client.isOnThread())AutoFarmClient.INSTANCE.invalidChoice();
    }
}
