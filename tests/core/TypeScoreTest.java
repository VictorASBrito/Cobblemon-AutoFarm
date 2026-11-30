package autofarm;
import java.util.List;
public final class TypeScoreTest {
 public static void main(String[] args){
  check(TypeScore.multiplier("electric",List.of("ground"))==0,"immunity");
  check(TypeScore.multiplier("ice",List.of("ground","flying"))==4,"double weakness");
  check(TypeScore.multiplier("fire",List.of("grass","water"))==1,"mixed types");
  check(TypeScore.score(80,100,"water",List.of("water"),List.of("fire"))==240,"STAB score");
  check(TypeScore.score(65,95,"ice",List.of("water"),List.of("fire"))==30.875,"accuracy");
  check(TypeScore.score(0,100,"normal",List.of("normal"),List.of("normal"))==0,"status moves");
  System.out.println("TypeScore: 6 verificações aprovadas");
 }
 private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);}
}
