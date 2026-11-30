package com.sports.rulesv6;
import java.util.*;
import static com.sports.rulesv6.State.*;
/** Explicit allow-list: never serializes interpreter, random state, deck or another player's choice. */
public final class GameView {
    public static Map<String,Object> project(State s,String player){
        Map<String,Object> v=new LinkedHashMap<>();
        v.put("id",s.id);v.put("version",s.version);v.put("seq",s.seq);v.put("phase",s.phase);v.put("race",s.race);v.put("scores",s.scores);
        v.put("rulesetId",s.rulesetId);v.put("rulesHash",s.rulesHash);v.put("trackHash",s.trackHash);v.put("pauseReason",s.pauseReason);v.put("yielded",s.yielded);
        v.put("players",s.players);v.put("active",s.active);v.put("turn",s.turnNo);v.put("die",s.rawDie);v.put("trackId",s.trackId);v.put("finish",s.finish);v.put("track",s.track);
        v.put("hand",s.hands.getOrDefault(player,List.of()));v.put("lockedPlayers",new ArrayList<>(s.selections.keySet()));v.put("mySelection",s.selections.getOrDefault(player,List.of()));
        v.put("turnOrderMode","CHOOSE_EACH_SEGMENT");v.put("entrants",new ModePolicy(s.players.size()).entrants());v.put("display",s.display);v.put("draftBatch",s.draftBatch+1);
        v.put("mode",s.players.size()==1?"PRACTICE":new ModePolicy(s.players.size()).largeRoom()?"LARGE":"NORMAL");v.put("draftStage",s.race>=3&&new ModePolicy(s.players.size()).largeRoom()?2:1);v.put("draftOwners",s.draftOwners);
        v.put("draftPlayer",s.phase.equals("DRAFT")?s.draftOrder.get(s.draftCursor):"");v.put("awards",s.awards);
        List<Map<String,Object>> racers=new ArrayList<>();
        for(String id:s.order){Racer r=s.racers.get(id);if(r==null)continue;Map<String,Object> rv=new LinkedHashMap<>();rv.put("id",r.id);rv.put("player",r.player);rv.put("template",r.template);rv.put("ability",r.ability);rv.put("position",r.position);rv.put("status",r.status);rv.put("trip",r.trip);racers.add(rv);}
        v.put("racers",racers);v.put("decision",null);v.put("waitingFor",s.decision==null?"":s.decision.player);
        if(s.decision!=null&&s.decision.player.equals(player)){Decision d=s.decision;v.put("decision",Map.of("id",d.id,"actor",d.actor,"kind",d.kind,"prompt",d.prompt,"options",d.options));}
        v.put("events",s.events.stream().filter(e->e.visibility.equals("PUBLIC")||e.visibility.equals(player)).toList());
        int max=s.scores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        v.put("winners",s.phase.equals("MATCH_RESULT")?s.players.stream().filter(p->s.scores.get(p)==max).toList():List.of());return v;
    }
}
