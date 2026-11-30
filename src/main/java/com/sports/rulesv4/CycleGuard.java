package com.sports.rulesv4;
import java.util.*;
import static com.sports.rulesv4.State.*;
public final class CycleGuard {
    public static String distribution(State s){return distribution(s,null);}
    public static String distribution(State s,Map<String,Integer> working){
        StringBuilder b=new StringBuilder();s.racers.values().stream().filter(r->r.status.equals("ACTIVE")).sorted(Comparator.comparing(r->r.id)).forEach(r->b.append(r.id).append('=').append(working==null?r.position:working.getOrDefault(r.id,r.position)).append(';'));return b.toString();
    }
    public static String effect(String source,String component,Collection<String> targets){return source+"/"+component+"/"+String.join(",",new TreeSet<>(targets));}
    public static String receipt(String source,String actor,String ability){return source+"/"+actor+"/"+ability;}
    public static boolean exhausted(State s,String receipt){return s.receiptCounts.getOrDefault(receipt,0)>=2;}
    public static String admit(State s,String key,String receipt,Map<String,Integer> working){
        if(receipt!=null&&exhausted(s,receipt))return "TWO_ROUNDS_SOURCE";
        if(s.effectCounts.getOrDefault(key,0)>=2)return "TWO_ROUNDS_EFFECT";
        String distribution=distribution(s,working);
        int repeats=distribution.equals(s.lastDistribution.get(key))?s.distributionCounts.getOrDefault(key,1):0;
        if(repeats>=2)return "TWO_ROUNDS_DISTRIBUTION";
        s.effectCounts.merge(key,1,Integer::sum);s.lastDistribution.put(key,distribution);s.distributionCounts.put(key,repeats+1);
        if(receipt!=null){s.receipts.add(receipt);s.receiptCounts.merge(receipt,1,Integer::sum);}return "";
    }
}
