package autofarm;

/** Bounded retries; callers still need a legitimate open request before sending. */
final class RecoveryPolicy {
    static final int LIMIT=3;
    private int starts, actions, stalls, restarts;
    void reset(){starts=actions=stalls=restarts=0;}
    void newBattle(){starts=0;newTurn();}
    void newTurn(){actions=stalls=0;}
    void confirmVictory(){starts=restarts=0;newTurn();}
    boolean canTryStart(){return starts<LIMIT;}
    boolean tryStart(){if(!canTryStart())return false;starts++;return true;}
    boolean canTryAction(){return actions<LIMIT;}
    boolean tryAction(){if(!canTryAction())return false;actions++;return true;}
    boolean recordStall(){if(stalls<LIMIT)stalls++;return stalls<LIMIT;}
    boolean tryRestart(){if(restarts>=LIMIT)return false;restarts++;starts=0;newTurn();return true;}
    int starts(){return starts;}
    int actions(){return actions;}
    int stalls(){return stalls;}
    int restarts(){return restarts;}
}
