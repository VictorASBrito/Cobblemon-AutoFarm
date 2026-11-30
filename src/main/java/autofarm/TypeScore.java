package autofarm;
import java.util.*;
final class TypeScore {
    private static final Map<String,String[]> CHART = Map.ofEntries(
        e("normal","","rock steel","ghost"),e("fire","grass ice bug steel","fire water rock dragon",""),
        e("water","fire ground rock","water grass dragon",""),e("electric","water flying","electric grass dragon","ground"),
        e("grass","water ground rock","fire grass poison flying bug dragon steel",""),e("ice","grass ground flying dragon","fire water ice steel",""),
        e("fighting","normal ice rock dark steel","poison flying psychic bug fairy","ghost"),e("poison","grass fairy","poison ground rock ghost","steel"),
        e("ground","fire electric poison rock steel","grass bug","flying"),e("flying","grass fighting bug","electric rock steel",""),
        e("psychic","fighting poison","psychic steel","dark"),e("bug","grass psychic dark","fire fighting poison flying ghost steel fairy",""),
        e("rock","fire ice flying bug","fighting ground steel",""),e("ghost","psychic ghost","dark","normal"),
        e("dragon","dragon","steel","fairy"),e("dark","psychic ghost","fighting dark fairy",""),
        e("steel","ice rock fairy","fire water electric steel",""),e("fairy","fighting dragon dark","fire poison steel",""));
    private static Map.Entry<String,String[]> e(String t,String a,String b,String c){return Map.entry(t,new String[]{a,b,c});}
    static double multiplier(String attack, Collection<String> defenders){
        String[] row=CHART.get(attack.toLowerCase(Locale.ROOT)); if(row==null)return 1;
        double v=1; for(String d:defenders){d=d.toLowerCase(Locale.ROOT);if(d.isBlank())continue;
            if(Arrays.asList(row[2].split(" ")).contains(d))return 0;
            if(Arrays.asList(row[0].split(" ")).contains(d))v*=2;
            if(Arrays.asList(row[1].split(" ")).contains(d))v*=.5; }return v;
    }
    static double score(double power,double accuracy,String type,Collection<String> own,Collection<String> foe){
        if(power<=0)return 0; double a=accuracy<=0?1:Math.min(100,accuracy)/100;
        return power*a*(own.stream().anyMatch(type::equalsIgnoreCase)?1.5:1)*multiplier(type,foe);
    }
}
