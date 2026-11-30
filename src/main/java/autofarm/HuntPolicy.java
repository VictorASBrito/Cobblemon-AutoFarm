package autofarm;
/** Pure decisions shared by the hunt adapter and tests. */
final class HuntPolicy {
    private HuntPolicy(){}
    static boolean shiny(boolean pokemonFlag,boolean aspect){return pokemonFlag||aspect;}
    static boolean capture(boolean shiny,boolean catchCommon){return shiny||catchCommon;}
    static boolean canThrow(int attempts){return attempts>=0&&attempts<3;}
}
