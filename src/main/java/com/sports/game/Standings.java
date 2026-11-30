package com.sports.game;
import java.util.*;
/** A shared server projection for current results and historical replays. */
public final class Standings {
 private Standings(){}
 public static List<Map<String,Object>> rank(Map<String,Object> state){
  var scores=(Map<String,Number>)state.get("scores");var awards=(List<Map<String,Object>>)state.getOrDefault("awards",List.of());
  List<Map<String,Object>> rows=new ArrayList<>();
  for(String player:(List<String>)state.get("players")){
   long first=awards.stream().filter(a->player.equals(a.get("player"))&&((Number)a.get("rank")).intValue()==1).count();
   long second=awards.stream().filter(a->player.equals(a.get("player"))&&((Number)a.get("rank")).intValue()==2).count();
   rows.add(new LinkedHashMap<>(Map.of("player",player,"score",scores.getOrDefault(player,0).intValue(),"champions",first,"runnersUp",second,"podiums",first+second)));
  }
  Comparator<Map<String,Object>> order=Comparator.<Map<String,Object>>comparingLong(r->((Number)r.get("score")).longValue()).thenComparingLong(r->((Number)r.get("podiums")).longValue()).thenComparingLong(r->((Number)r.get("champions")).longValue()).thenComparingLong(r->((Number)r.get("runnersUp")).longValue()).reversed();
  rows.sort(order);int rank=0;Map<String,Object> previous=null;
  for(int i=0;i<rows.size();i++){var row=rows.get(i);if(previous==null||order.compare(previous,row)!=0)rank=i+1;row.put("rank",rank);previous=row;}
  return rows;
 }
}
