package com.sports.rulesv2;
import java.util.*;
import static com.sports.rulesv2.State.*;
public final class CycleGuard {
    public static String distribution(State s){return distribution(s,null);}
    public static String distribution(State s,Map<String,Integer> working){
        StringBuilder b=new StringBuilder();s.racers.values().stream().filter(r->r.status.equals("ACTIVE")).sorted(Comparator.comparing(r->r.id)).forEach(r->b.append(r.id).append('=').append(working==null?r.position:working.getOrDefault(r.id,r.position)).append(';'));return b.toString();
    }
    public static String effect(String source,String component,Collection<String> targets){return source+"/"+component+"/"+String.join(",",new TreeSet<>(targets));}
    public static String receipt(String source,String actor,String ability){return source+"/"+actor+"/"+ability;}
    public static String admit(State s,String key,String receipt,Map<String,Integer> working){
        if(receipt!=null&&s.receipts.contains(receipt))return "IMAGE_9B";
        String distribution=distribution(s,working);
        if(distribution.equals(s.lastDistribution.get(key)))return "IMAGE_9A";
        s.lastDistribution.put(key,distribution);if(receipt!=null)s.receipts.add(receipt);return "";
    }
}
