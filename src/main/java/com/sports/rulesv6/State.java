package com.sports.rulesv6;

import java.util.*;

/** Persistence-neutral, explicit continuation. No closures, clocks, database or framework objects. */
public class State {
    public String id, rulesetId="IMAGE_RULES_V1", engineVersion="1.0.0", rulesHash, trackHash, abilityHash;
    public int schemaVersion=1, race=1, starter=0, draftBatch=0, draftCursor=0, normalCursor=0, turnNo=0, turnStart=0;
    public long serial=0, rngCursor=0, seq=0, version=0;
    public String phase="DRAFT", active="", nextOverride="", series="", pauseReason="";
    public boolean cancelled=false, wholeSkip=false, yielded=false;
    public int yieldCount=0, rawDie=0, prediction=0;
    // awarded stores one controller per podium slot; a controller may appear twice.
    public List<String> players=new ArrayList<>(), deck=new ArrayList<>(), display=new ArrayList<>(), draftOrder=new ArrayList<>(), used=new ArrayList<>(), discarded=new ArrayList<>(), history=new ArrayList<>(), order=new ArrayList<>(), extras=new ArrayList<>(), eliminated=new ArrayList<>(), awarded=new ArrayList<>();
    public List<String> draftDisplay=new ArrayList<>();
    public Map<String,String> draftOwners=new LinkedHashMap<>();
    public Map<String,List<String>> owned=new LinkedHashMap<>();
    public Map<String,Integer> effectCounts=new LinkedHashMap<>(), receiptCounts=new LinkedHashMap<>(), distributionCounts=new LinkedHashMap<>();
    public List<String> pendingNormal=new ArrayList<>();
    public Map<String,List<String>> hands=new LinkedHashMap<>(), selections=new LinkedHashMap<>();
    public Map<String,Integer> scores=new LinkedHashMap<>(), rerolls=new LinkedHashMap<>();
    public Map<String,Racer> racers=new LinkedHashMap<>();
    public List<Frame> frames=new ArrayList<>();
    public Decision decision;
    public Map<String,String> lastDistribution=new LinkedHashMap<>();
    public LinkedHashSet<String> receipts=new LinkedHashSet<>(), completed=new LinkedHashSet<>();
    public List<Event> events=new ArrayList<>();
    public List<Draw> draws=new ArrayList<>();
    public List<Award> awards=new ArrayList<>();
    public Map<Integer,String> track=new LinkedHashMap<>();
    public String trackId="TEST_STRAIGHT_30";
    public int finish=30;

    public static class Racer {
        public String id, player, card, template, ability, binding="", copyTarget="", copyCandidates="", status="ACTIVE", forecast="";
        public String arrivalToken="";
        public int position=0;
        public boolean trip=false, firstTurn=true;
        public LinkedHashSet<String> initialized=new LinkedHashSet<>(), visited=new LinkedHashSet<>();
        public Racer() {}
        public Racer(String id,String player,String card) {this.id=id;this.player=player;this.card=card;this.template=card;this.ability=card;this.binding=card+":0";}
    }
    public static class Frame {
        public String kind="", actor="", ability="", component="effect", source="", text="", choice="", token="", use="", binding="", mode="";
        public int stage=0,value=0;
        public boolean flag=false;
        public List<String> targets=new ArrayList<>(), followers=new ArrayList<>(), options=new ArrayList<>();
        public List<Integer> amounts=new ArrayList<>();
        public Map<String,Integer> before=new LinkedHashMap<>(), after=new LinkedHashMap<>(), planned=new LinkedHashMap<>();
        public Map<String,String> observers=new LinkedHashMap<>(), arrivals=new LinkedHashMap<>();
        public List<Completion> completions=new ArrayList<>();
        public Frame() {}
        public Frame(String kind) {this.kind=kind;}
    }
    public static class Completion {
        public String actor,ability,component,use,source;
        public Completion() {}
        public Completion(String actor,String ability,String component,String use) {
            this.actor=actor;this.ability=ability;this.component=component;this.use=use;this.source="CHARACTER:"+actor+":"+ability+":"+component;
        }
    }
    public static class Decision {
        public String id, player, actor, kind, prompt, defaultOption;
        public Map<String,String> options=new LinkedHashMap<>();
        public Frame resume;
    }
    public static class Event {
        public long seq,commandVersion;
        public int schemaVersion=1;
        public String gameId,eventId,rootActionId,sourceRef="",rulingRef="D01-D17";
        public String type,actor,source,series,visibility="PUBLIC",text;
        public int race,turn;
        public Map<String,Object> data=new LinkedHashMap<>();
    }
    public static class Draw {
        public long cursorBefore,cursorAfter;
        public String purpose;
        public int bound,value;
    }
    public static class Award {
        public int race,rank,points;
        public String player,racer,reason,template;
        public Award() {}
        public Award(int race,int rank,int points,Racer r,String reason) {this.race=race;this.rank=rank;this.points=points;player=r.player;racer=r.id;template=r.template;this.reason=reason;}
    }
}
