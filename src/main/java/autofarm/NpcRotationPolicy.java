package autofarm;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Session-local identity and retry rules. The server remains authoritative. */
final class NpcRotationPolicy {
    private final Map<UUID,Long> blockedUntil=new HashMap<>();
    private UUID lastDefeated;
    void reset(){blockedUntil.clear();lastDefeated=null;}
    static boolean matches(String expectedName,String expectedType,String name,String type){
        return expectedName!=null&&expectedType!=null&&expectedName.equals(name)&&expectedType.equals(type);
    }
    static boolean inRadius(double squaredDistance,int radius){
        return radius>0&&squaredDistance>=0&&squaredDistance<=radius*(double)radius;
    }
    void defer(UUID id,long tick,long delay){
        if(id!=null)blockedUntil.merge(id,tick+Math.max(1,delay),Math::max);
    }
    void victory(UUID id,long tick,long delay){lastDefeated=id;defer(id,tick,delay);}
    boolean available(UUID id,long tick){return id!=null&&blockedUntil.getOrDefault(id,0L)<=tick;}
    void prune(long tick){blockedUntil.values().removeIf(until->until<=tick);}
    boolean wasLastDefeated(UUID id){return id!=null&&id.equals(lastDefeated);}
}
