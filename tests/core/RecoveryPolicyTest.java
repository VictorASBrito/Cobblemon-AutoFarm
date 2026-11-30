package autofarm;
public final class RecoveryPolicyTest {
    private static int count;
    private static void check(boolean ok,String desc){if(!ok)throw new AssertionError(desc);count++;System.out.println("PASS: "+desc);}
    public static void main(String[] args){
        var p=new RecoveryPolicy();
        check(p.tryStart()&&p.starts()==1,"primeiro inicio");
        check(p.tryStart()&&p.tryStart()&&p.starts()==3,"tres inicios permitidos");
        check(!p.tryStart()&&p.starts()==3,"quarto inicio bloqueado");
        check(p.tryRestart()&&p.restarts()==1&&p.starts()==0,"reinicio libera novo lote de inicios");
        check(p.tryStart()&&p.tryStart()&&p.tryStart()&&!p.tryStart(),"novo lote limitado a tres");
        check(p.tryRestart()&&p.tryRestart()&&!p.tryRestart(),"limite de tres reinicios consecutivos");
        p.newBattle();check(p.starts()==0&&p.restarts()==3,"inicio de batalha nao restaura reinicios");
        check(p.tryAction()&&p.tryAction()&&p.tryAction()&&!p.tryAction(),"tres acoes por assinatura");
        check(p.actions()==3,"quarta acao nao altera contador");
        p.newTurn();check(p.actions()==0&&p.tryAction(),"novo turno libera escolhas");
        check(p.recordStall()&&p.recordStall()&&!p.recordStall(),"terceira verificacao parada dispara recuperacao");
        check(!p.recordStall()&&p.stalls()==3,"contador de verificacoes limitado");
        p.confirmVictory();check(p.restarts()==0&&p.actions()==0&&p.stalls()==0,"vitoria confirmada restaura orcamento");
        check(p.tryRestart(),"reinicio disponivel depois de vitoria");
        p.tryAction();p.tryStart();p.recordStall();p.reset();check(p.starts()==0&&p.actions()==0&&p.stalls()==0&&p.restarts()==0,"nova sessao zera todos os contadores");
        System.out.println("RecoveryPolicy: "+count+" verificacoes aprovadas");
    }
}
