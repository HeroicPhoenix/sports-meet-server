package com.sports.rulesv2;
import com.sports.domain.RuleException;
import java.util.*;
/** The unprovided original maps are never inferred from screenshot colors. */
public record TrackManifest(String id,int version,int finishIndex,String contentStatus,String sourceEvidence,List<Space> logicalSpaces) {
    public record Space(int index,int x,int y,List<Effect> effects){}
    public record Effect(String type,int amount){}
    public TrackManifest {
        RuleException.require(finishIndex>1&&logicalSpaces.size()==finishIndex+1,"INVALID_TRACK","地图格子必须完整");
        Set<Integer> seen=new HashSet<>();
        for(Space space:logicalSpaces){RuleException.require(space.index>=0&&space.index<=finishIndex&&seen.add(space.index),"INVALID_TRACK","地图格号重复或越界");for(Effect e:space.effects)RuleException.require(Set.of("SCORE","TRIP","MOVE").contains(e.type)&&Math.abs(e.amount)<=30,"INVALID_TRACK","地图效果不合法");}
    }
    public Map<Integer,String> effects(){Map<Integer,String> result=new LinkedHashMap<>();for(Space s:logicalSpaces)if(!s.effects.isEmpty()){Effect e=s.effects.getFirst();result.put(s.index,e.type+":"+e.amount);}return result;}
    public static TrackManifest test(boolean wild){
        Map<Integer,Effect> special=wild?Map.of(5,new Effect("SCORE",1),9,new Effect("MOVE",2),13,new Effect("TRIP",1),18,new Effect("MOVE",-2),23,new Effect("SCORE",1),27,new Effect("MOVE",-1)):Map.of();
        List<Space> spaces=new ArrayList<>();for(int i=0;i<=30;i++)spaces.add(new Space(i,(i/8)%2==0?i%8:7-i%8,i/8,special.containsKey(i)?List.of(special.get(i)):List.of()));
        return new TrackManifest(wild?"TEST_WILD_30":"TEST_STRAIGHT_30",1,30,"TEST_ONLY","开发手册 31.2；狂野格为明确的测试夹具，不是原图正式地图",spaces);
    }
}
