package com.sports.game;
import com.sports.rulesv6.*;
import com.sports.domain.RuleException;
import com.sports.platform.*;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class InitialExpandedSportsModule implements GameModule {
    private final Json json;
    public final String rulesHash,trackHash,abilityHash;
    public InitialExpandedSportsModule(Json json){this.json=json;AbilityRegistry.validate();abilityHash=json.hash(AbilityRegistry.specs());rulesHash="09f5a9deb92bdd3a27fc5f13611e522e2bd03c2725b4b0eefe2d73ecd5ce9fcc";trackHash=json.hash(List.of(TrackManifest.test(false),TrackManifest.test(true)));}
    private String implementationHash(){
        try{StringBuilder material=new StringBuilder();for(Class<?> type:List.of(GameEngine.class,State.class,CycleGuard.class,ModePolicy.class,Role.class,TrackManifest.class)){
            try(var in=type.getResourceAsStream("/"+type.getName().replace('.','/')+".class")){if(in==null)throw new IllegalStateException("Missing rule bytecode");material.append(Base64.getEncoder().encodeToString(in.readAllBytes()));}
        }return Json.sha(material.toString());}catch(Exception e){throw new IllegalStateException(e);}
    }
    public String type(){return "SPORTS_MEET";}
    public Map<String,Object> catalog(){return Map.of("type",type(),"name","胡闹运动会","minPlayers",2,"maxPlayers",6,"rulesHash",rulesHash,"trackHash",trackHash,"testTracks",true,"playable",AbilityRegistry.specs().size()==36&&TrackManifest.test(false).logicalSpaces().size()==31&&TrackManifest.test(true).logicalSpaces().size()==31);}
    public String create(String gameId,List<String> players,byte[] seed){State s=new GameEngine().create(gameId,players,source(seed));s.rulesHash=rulesHash;s.trackHash=trackHash;s.abilityHash=abilityHash;return json.write(s);}
    public boolean supports(String hash){return Set.of(rulesHash).contains(hash);}
    public String recreate(String initial,List<String> players,byte[] seed){State s=json.read(create(Objects.toString(json.map(initial).get("id")),players,seed),State.class);s.rulesHash=Objects.toString(json.map(initial).get("rulesHash"));return json.write(s);}
    public String execute(String snapshot,String player,String command,Map<String,Object> p,byte[] seed){State s=state(snapshot);try{new GameEngine().execute(s,player,command,p,source(seed));}catch(com.sports.rulesv6.RuleException e){throw new RuleException(e.code,e.getMessage());}s.version++;return json.write(s);}
    public Map<String,Object> view(String snapshot,String member){State s;try{s=state(snapshot);}catch(RuleException mismatch){s=json.read(snapshot,State.class);s.phase="ENGINE_PAUSED";s.pauseReason=mismatch.code;}Map<String,Object> view=GameView.project(s,member);view.put("turnOrderMode","CHOOSE_EACH_SEGMENT");return view;}
    public Map<String,Object> metadata(String snapshot){State s=state(snapshot);Map<String,Object> m=new LinkedHashMap<>();m.put("version",s.version);m.put("seq",s.seq);m.put("phase",s.phase);m.put("yielded",s.yielded);m.put("events",s.events);m.put("draws",s.draws);m.put("decision",s.decision);m.put("rulesHash",s.rulesHash);m.put("trackHash",s.trackHash);m.put("engineVersion",s.engineVersion);return m;}
    public State state(String snapshot){State s=json.read(snapshot,State.class);if(!"IMAGE_RULES_V1".equals(s.rulesetId)||!supports(s.rulesHash)||!trackHash.equals(s.trackHash)||!abilityHash.equals(s.abilityHash)||s.schemaVersion!=1||!s.engineVersion.equals("1.0.0"))throw new RuleException("RULE_VERSION_MISMATCH","规则或引擎版本不匹配，已拒绝加载旧局");return s;}
    public static RandomSource source(byte[] seed){return (s,bound,purpose)->{
        try{
            long before=s.rngCursor;int value;Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(seed,"HmacSHA256"));long ceiling=(1L<<32)-((1L<<32)%bound);
            while(true){byte[] id=s.id.getBytes(StandardCharsets.UTF_8);ByteBuffer input=ByteBuffer.allocate(4+id.length+8).order(ByteOrder.BIG_ENDIAN).putInt(id.length).put(id).putLong(s.rngCursor++);byte[] result=mac.doFinal(input.array());long n=Integer.toUnsignedLong(ByteBuffer.wrap(result).getInt());if(n<ceiling){value=(int)(n%bound);break;}}
            State.Draw d=new State.Draw();d.cursorBefore=before;d.cursorAfter=s.rngCursor;d.bound=bound;d.value=value;d.purpose=purpose;s.draws.add(d);return value;
        }catch(Exception e){throw new IllegalStateException(e);}
    };}
}
