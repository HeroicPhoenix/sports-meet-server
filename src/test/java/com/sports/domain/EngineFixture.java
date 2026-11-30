package com.sports.domain;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static com.sports.domain.State.*;
import static org.junit.jupiter.api.Assertions.*;

abstract class EngineFixture {
    State s;int dice=2;
    RandomSource rng=(state,bound,purpose)->{state.rngCursor++;return Math.floorMod(dice-1,bound);};
    @BeforeEach void init(){s=new State();s.id="fixture";s.phase="RACING";s.series="S1";s.players.addAll(List.of("P1","P2","P3","P4"));s.players.forEach(p->{s.scores.put(p,0);s.hands.put(p,new ArrayList<>());});}
    Racer add(String id,Role role,int pos){Racer r=new Racer(id,"P"+(s.racers.size()+1),role.name());r.position=pos;s.racers.put(id,r);s.order.add(id);if(s.active.isEmpty())s.active=id;return r;}
    Frame f(String kind,String actor){Frame f=new Frame(kind);f.actor=actor;return f;}
    Frame ability(String id,String component,String choice,String... targets){Frame f=f("ABILITY",id);f.ability=s.racers.get(id).ability;f.binding=s.racers.get(id).binding;f.component=component;f.choice=choice;f.targets.addAll(List.of(targets));return f;}
    Frame move(String id,int n,String mode){Frame f=new Frame("MOVE");f.targets.add(id);f.amounts.add(n);f.mode=mode;f.source="MAIN_ACTION:"+id+":"+mode;return f;}
    void run(Frame... fs){s.frames.addAll(List.of(fs));new GameEngine().runFixture(s,rng);}
    void answer(String option){var d=s.decision;assertNotNull(d);new GameEngine().execute(s,d.player,"DECIDE",Map.of("decisionId",d.id,"option",option),rng);}
    int pos(String id){return s.racers.get(id).position;}
    long events(String type,String actor){return s.events.stream().filter(e->e.type.equals(type)&&(actor==null||e.actor.equals(actor))).count();}
    void neutral(){add("b",Role.TWIN,20);}
}
