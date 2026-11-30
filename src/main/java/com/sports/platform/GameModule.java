package com.sports.platform;
import java.util.*;
/** Platform extension point. Account and room code know no athlete, dice or scoring rule. */
public interface GameModule {
    String type();
    Map<String,Object> catalog();
    String create(String gameId,List<String> memberIds,byte[] seed);
    default String recreate(String initial,List<String> members,byte[] seed){throw new UnsupportedOperationException("Replay initialization not provided");}
    String execute(String snapshot,String member,String command,Map<String,Object> params,byte[] seed);
    Map<String,Object> view(String snapshot,String member);
    Map<String,Object> metadata(String snapshot);
}
