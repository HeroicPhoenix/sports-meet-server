package com.sports.rulesv7;
import java.util.*;
public record ModePolicy(int players) {
    public ModePolicy {if(players<1||players>10) throw new IllegalArgumentException("需要 1～10 名玩家");}
    public int entrants(){return players<=3?2:1;}
    public boolean largeRoom(){return players>9;}
    public int roster(){return largeRoom()?2:entrants()*4;}
    public int batchSize(){return players<=2?8:players*2;}
    public int batches(){return largeRoom()||players==1?1:players==3?4:2;}
    public List<String> draftOrder(List<String> members,int batch){
        List<String> base=new ArrayList<>();
        for(int i=0;i<players;i++)base.add(members.get(players<=3?(batch+i)%players:batch==0?i:players-1-i));
        List<String> order=new ArrayList<>();
        for(int k=0;k<batchSize()/players;k++)for(int i=0;i<players;i++)order.add(base.get(k%2==0?i:players-1-i));
        return order;
    }
}
