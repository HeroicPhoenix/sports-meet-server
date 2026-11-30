package com.sports.game;
import com.sports.domain.*;
import com.sports.platform.*;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
@Component
public class SportsModule implements GameModule {
    private org.springframework.jdbc.core.JdbcTemplate historyDb;
    @org.springframework.beans.factory.annotation.Autowired
    public SportsModule(Json json,org.springframework.jdbc.core.JdbcTemplate db){this(json);historyDb=db;}
    private final PreSurvivorSportsModule preSurvivor;private final ControllerRankSportsModule controllerRank;private final SmallRoomSportsModule smallRoom;private final InitialExpandedSportsModule initialExpanded;private final Json json;private final LegacySportsModule legacy;private final PreviousSportsModule previous;private final ArchivedSportsModule archived;
    public final String rulesHash,trackHash,abilityHash;
    public SportsModule(Json json){this.json=json;preSurvivor=new PreSurvivorSportsModule(json);initialExpanded=new InitialExpandedSportsModule(json);smallRoom=new SmallRoomSportsModule(json);controllerRank=new ControllerRankSportsModule(json);legacy=new LegacySportsModule(json);previous=new PreviousSportsModule(json);archived=new ArchivedSportsModule(json);AbilityRegistry.validate();abilityHash=json.hash(AbilityRegistry.specs());rulesHash=Json.sha("IMAGE_RULES_V1:D01-D17:engine-1.0.0:"+abilityHash+implementationHash());trackHash=json.hash(List.of(TrackManifest.test(false),TrackManifest.test(true)));}
    private String implementationHash(){
        try{StringBuilder material=new StringBuilder();for(Class<?> type:List.of(GameEngine.class,State.class,CycleGuard.class,ModePolicy.class,Role.class,TrackManifest.class)){
            try(var in=type.getResourceAsStream("/"+type.getName().replace('.','/')+".class")){if(in==null)throw new IllegalStateException("Missing rule bytecode");material.append(Base64.getEncoder().encodeToString(in.readAllBytes()));}
        }return Json.sha(material.toString());}catch(Exception e){throw new IllegalStateException(e);}
    }
    public String type(){return "SPORTS_MEET";}
    public Map<String,Object> catalog(){return Map.of("type",type(),"name","胡闹运动会","minPlayers",1,"maxPlayers",10,"rulesHash",rulesHash,"trackHash",trackHash,"testTracks",true,"playable",AbilityRegistry.specs().size()==36&&TrackManifest.test(false).logicalSpaces().size()==31&&TrackManifest.test(true).logicalSpaces().size()==31);}
    public String create(String gameId,List<String> players,byte[] seed){State s=new GameEngine().create(gameId,players,source(seed));s.rulesHash=rulesHash;s.trackHash=trackHash;s.abilityHash=abilityHash;return json.write(s);}
    public String execute(String snapshot,String player,String command,Map<String,Object> p,byte[] seed){if(isPreSurvivor(snapshot))return preSurvivor.execute(snapshot,player,command,p,seed);if(isInitialExpanded(snapshot))return initialExpanded.execute(snapshot,player,command,p,seed);if(isSmallRoom(snapshot))return smallRoom.execute(snapshot,player,command,p,seed);if(isControllerRank(snapshot))return controllerRank.execute(snapshot,player,command,p,seed);if(isArchived(snapshot))return archived.execute(snapshot,player,command,p,seed);if(isPrevious(snapshot))return previous.execute(snapshot,player,command,p,seed);if(isLegacy(snapshot))return legacy.execute(snapshot,player,command,p,seed);State s=state(snapshot);new GameEngine().execute(s,player,command,p,source(seed));s.version++;return json.write(s);}
    public Map<String,Object> view(String snapshot,String member){if(isPreSurvivor(snapshot))return enrich(preSurvivor.view(snapshot,member),snapshot);if(isInitialExpanded(snapshot))return enrich(initialExpanded.view(snapshot,member),snapshot);if(isSmallRoom(snapshot))return enrich(smallRoom.view(snapshot,member),snapshot);if(isControllerRank(snapshot))return enrich(controllerRank.view(snapshot,member),snapshot);if(isArchived(snapshot))return enrich(archived.view(snapshot,member),snapshot);if(isPrevious(snapshot))return enrich(previous.view(snapshot,member),snapshot);if(isLegacy(snapshot))return enrich(legacy.view(snapshot,member),snapshot);State s;try{s=state(snapshot);}catch(RuleException mismatch){s=json.read(snapshot,State.class);s.phase="ENGINE_PAUSED";s.pauseReason=mismatch.code;}return enrich(GameView.project(s,member),snapshot);}
    public Map<String,Object> metadata(String snapshot){if(isPreSurvivor(snapshot))return preSurvivor.metadata(snapshot);if(isInitialExpanded(snapshot))return initialExpanded.metadata(snapshot);if(isSmallRoom(snapshot))return smallRoom.metadata(snapshot);if(isControllerRank(snapshot))return controllerRank.metadata(snapshot);if(isArchived(snapshot))return archived.metadata(snapshot);if(isPrevious(snapshot))return previous.metadata(snapshot);if(isLegacy(snapshot))return legacy.metadata(snapshot);State s=state(snapshot);Map<String,Object> m=new LinkedHashMap<>();m.put("version",s.version);m.put("seq",s.seq);m.put("phase",s.phase);m.put("yielded",s.yielded);m.put("events",s.events);m.put("draws",s.draws);m.put("decision",s.decision);m.put("rulesHash",s.rulesHash);m.put("trackHash",s.trackHash);m.put("engineVersion",s.engineVersion);return m;}
    private boolean isPreSurvivor(String snapshot){return preSurvivor.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private boolean isInitialExpanded(String snapshot){return initialExpanded.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private boolean isSmallRoom(String snapshot){return smallRoom.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private boolean isControllerRank(String snapshot){return controllerRank.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private boolean isArchived(String snapshot){return archived.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private boolean isPrevious(String snapshot){return previous.supports(Objects.toString(json.map(snapshot).get("rulesHash")));}
    private Map<String,Object> enrich(Map<String,Object> view,String snapshot){
        Map<String,Object> state=json.map(snapshot);
        var standings=Standings.rank(state);view.put("standings",standings);
        view.put("winners",Objects.equals(view.get("phase"),"MATCH_RESULT")?standings.stream().filter(r->Integer.valueOf(1).equals(r.get("rank"))).map(r->r.get("player")).toList():List.of());
        // Draft ownership is public; unconfirmed current-round selections remain private.
        Map<String,Object> owned=(Map<String,Object>)state.getOrDefault("owned",Map.of());
        if(owned.isEmpty()&&historyDb!=null){
            owned=new LinkedHashMap<>();
            for(String raw:historyDb.queryForList("SELECT event_json FROM game_event WHERE game_id=? AND seq<=? AND visibility='PUBLIC' AND JSON_UNQUOTE(JSON_EXTRACT(event_json,'$.type'))='DraftPicked' ORDER BY seq",String.class,view.get("id"),view.get("seq"))){
                Map<String,Object> event=json.map(raw);((List<String>)owned.computeIfAbsent((String)event.get("actor"),k->new ArrayList<String>())).add((String)((Map<String,Object>)event.get("data")).get("card"));
            }
        }
        Map<String,Object> hands=(Map<String,Object>)state.get("hands");
        List<Map<String,Object>> rosters=new ArrayList<>();
        List<Map<String,Object>> racers=(List<Map<String,Object>>)view.get("racers");
        for(String player:(List<String>)view.get("players")){
            List<Map<String,Object>> onField=racers.stream().filter(r->!Objects.toString(view.get("phase")).endsWith("RESULT")&&Objects.toString(r.get("status")).equals("ACTIVE")).toList();
            List<String> active=onField.stream().filter(r->player.equals(r.get("player"))).map(r->(String)r.get("template")).toList();
            List<String> remaining=(List<String>)hands.getOrDefault(player,List.of());
            List<String> cards=(List<String>)owned.getOrDefault(player,List.of());
            List<String> used=new ArrayList<>(cards);remaining.forEach(used::remove);onField.stream().filter(r->player.equals(r.get("player"))).forEach(r->used.remove(((Map<String,Object>)((Map<String,Object>)state.get("racers")).get(r.get("id"))).get("card")));
            rosters.add(Map.of("player",player,"active",active,"remaining",remaining,"used",new ArrayList<>(new LinkedHashSet<>(used))));
        }
        view.put("rosters",rosters);
        view.put("draftDisplay",state.getOrDefault("draftDisplay",view.get("display")));
        view.put("cyclePolicy",isPrevious(snapshot)||isLegacy(snapshot)?"LEGACY_ONCE":"TWO_ROUNDS");
        return view;
    }
    private boolean isLegacy(String snapshot){return legacy.rulesHash.equals(json.map(snapshot).get("rulesHash"));}
    public String recreate(String initial,List<String> players,byte[] seed){String id=Objects.toString(json.map(initial).get("id"));return isPreSurvivor(initial)?preSurvivor.recreate(initial,players,seed):isInitialExpanded(initial)?initialExpanded.recreate(initial,players,seed):isSmallRoom(initial)?smallRoom.recreate(initial,players,seed):isControllerRank(initial)?controllerRank.recreate(initial,players,seed):isArchived(initial)?archived.recreate(initial,players,seed):isPrevious(initial)?previous.recreate(initial,players,seed):isLegacy(initial)?legacy.create(id,players,seed):create(id,players,seed);}
    public State state(String snapshot){State s=json.read(snapshot,State.class);if(!"IMAGE_RULES_V1".equals(s.rulesetId)||!rulesHash.equals(s.rulesHash)||!trackHash.equals(s.trackHash)||!abilityHash.equals(s.abilityHash)||s.schemaVersion!=1||!s.engineVersion.equals("1.0.0"))throw new RuleException("RULE_VERSION_MISMATCH","规则或引擎版本不匹配，已拒绝加载旧局");return s;}
    public static RandomSource source(byte[] seed){return (s,bound,purpose)->{
        try{
            long before=s.rngCursor;int value;Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(seed,"HmacSHA256"));long ceiling=(1L<<32)-((1L<<32)%bound);
            while(true){byte[] id=s.id.getBytes(StandardCharsets.UTF_8);ByteBuffer input=ByteBuffer.allocate(4+id.length+8).order(ByteOrder.BIG_ENDIAN).putInt(id.length).put(id).putLong(s.rngCursor++);byte[] result=mac.doFinal(input.array());long n=Integer.toUnsignedLong(ByteBuffer.wrap(result).getInt());if(n<ceiling){value=(int)(n%bound);break;}}
            State.Draw d=new State.Draw();d.cursorBefore=before;d.cursorAfter=s.rngCursor;d.bound=bound;d.value=value;d.purpose=purpose;s.draws.add(d);return value;
        }catch(Exception e){throw new IllegalStateException(e);}
    };}
}
