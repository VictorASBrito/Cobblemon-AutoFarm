package autofarm;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;

/** Conservative straight-line approach on loaded, supported terrain. No teleport or pathfinder. */
final class NpcApproach {
    private boolean walking;
    private UUID target;
    private Vec3d lastPosition;
    private long lastProgress;
    void release(MinecraftClient c){
        if(walking){c.options.forwardKey.setPressed(false);walking=false;}
    }
    void reset(MinecraftClient c){release(c);target=null;lastPosition=null;}
    private boolean hazard(MinecraftClient c,BlockPos pos){
        var state=c.world.getBlockState(pos);
        String id=Registries.BLOCK.getId(state.getBlock()).getPath();
        return !state.getFluidState().isEmpty()||id.contains("fire")||id.contains("lava")||
            id.contains("cactus")||id.contains("magma")||id.contains("powder_snow")||
            id.contains("campfire")||id.contains("berry_bush");
    }
    boolean step(MinecraftClient c,Entity npc,long tick){
        var p=c.player;
        if(p==null||c.world==null||c.currentScreen!=null||p.isSneaking())return false;
        if(!npc.getUuid().equals(target)){
            target=npc.getUuid();lastPosition=p.getPos();lastProgress=tick;
        }
        if(p.getPos().squaredDistanceTo(lastPosition)>0.25){
            lastPosition=p.getPos();lastProgress=tick;
        }
        if(tick-lastProgress>100)return false;
        var delta=npc.getPos().subtract(p.getPos());
        double distance=Math.hypot(delta.x,delta.z);
        if(distance<0.75)return false;
        var step=new Vec3d(delta.x/distance*0.85,0,delta.z/distance*0.85);
        var next=p.getPos().add(step);
        var feet=BlockPos.ofFloored(next);
        var support=BlockPos.ofFloored(next.add(0,-0.2,0));
        if(!p.isOnGround()||!c.world.isChunkLoaded(feet)||!c.world.isSpaceEmpty(p,p.getBoundingBox().offset(step))||
            c.world.getBlockState(support).getCollisionShape(c.world,support).isEmpty()||
            hazard(c,feet)||hazard(c,feet.up())||hazard(c,support))return false;
        p.setYaw((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        p.setPitch(0);
        c.options.forwardKey.setPressed(true);walking=true;
        return true;
    }
}
