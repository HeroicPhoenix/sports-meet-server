package com.sports.domain;

import java.util.*;
import java.util.stream.*;
import static com.sports.domain.State.*;
import static com.sports.domain.RuleException.require;

/** Deterministic stack machine. Each command runs only to a durable choice or phase boundary. */
public final class GameEngine {
    private State s;
    private RandomSource random;
    private final int budget;
    public GameEngine(){this(2400);}
    public GameEngine(int budget){this.budget=budget;}

    public State create(String id,List<String> players,RandomSource random){
        State state=new State();this.s=state;this.random=random;s.id=id;s.players.addAll(players);new ModePolicy(players.size());
        for(String p:players){s.hands.put(p,new ArrayList<>());s.scores.put(p,0);}
        for(Role r:Role.values())s.deck.add(r.name());
        for(int i=s.deck.size()-1;i>0;i--)Collections.swap(s.deck,i,draw(i+1,"DRAFT_SHUFFLE"));
        nextDraftBatch();emit("MatchCreated","", "四轮运动会开始选秀");return s;
    }
    public State execute(State state,String player,String command,Map<String,Object> p,RandomSource random){
        this.s=state;this.random=random;s.events.clear();s.draws.clear();
        require(s.players.contains(player)||player.equals("SYSTEM"),"NOT_CONTROLLER","你不是本局玩家");
        switch(command){
            case "PICK_DRAFT" -> {
                require(s.phase.equals("DRAFT"),"ILLEGAL_PHASE","当前不是选秀阶段");
                require(s.draftOrder.get(s.draftCursor).equals(player),"NOT_CONTROLLER","请等待轮到你选秀");
                String card=str(p,"card");require(s.display.remove(card),"ILLEGAL_TARGET","这张卡已不可选择");
                s.draftOwners.put(card,player);s.hands.get(player).add(card);s.owned.computeIfAbsent(player,k->new ArrayList<>()).add(card);s.draftCursor++;emit("DraftPicked",player,"选择了 "+Role.valueOf(card).displayName,Map.of("card",card));
                if(s.display.isEmpty()){s.draftBatch++;if(s.draftBatch<new ModePolicy(s.players.size()).batches())nextDraftBatch();else {s.phase="SELECT_RACERS";emit("DraftCompleted","","选秀完成，请私密选择本轮阵容");}}
            }
            case "SELECT_RACERS" -> {
                require(s.phase.equals("SELECT_RACERS"),"ILLEGAL_PHASE","当前不能选择参赛者");
                require(!s.selections.containsKey(player),"DECISION_ALREADY_RESOLVED","你已经锁定了阵容");
                List<String> cards=list(p.get("cards"));int n=new ModePolicy(s.players.size()).entrants();
                require(cards.size()==n&&new HashSet<>(cards).size()==n&&s.hands.get(player).containsAll(cards),"ILLEGAL_TARGET","请选择足额且不同的未使用手牌");
                s.selections.put(player,new ArrayList<>(cards));emit("SelectionLocked",player,"已锁定本轮阵容");
                if(s.selections.size()==s.players.size())prepareRace();
            }
            case "DECIDE" -> {
                require(s.decision!=null,"DECISION_ALREADY_RESOLVED","当前选择已经结束");
                Decision d=s.decision;
                require(d.player.equals(player)||player.equals("SYSTEM"),"NOT_CONTROLLER","不能替其他玩家选择");
                require(d.id.equals(str(p,"decisionId")),"DECISION_ALREADY_RESOLVED","选择已过期");
                String option=str(p,"option");require(d.options.containsKey(option),"ILLEGAL_TARGET","不在合法选项中");
                s.decision=null;Frame f=d.resume;f.choice=option;
                emit("DecisionAccepted",d.actor,"已提交选择",Map.of("decisionId",d.id));
                push(f);
            }
            case "NEXT_RACE" -> {
                require(s.phase.equals("RACE_RESULT"),"ILLEGAL_PHASE","当前不能进入下一轮");
                if(s.race==4){s.phase="MATCH_RESULT";emit("MatchEnded","","四轮结束，按积分、冠亚军总次数、冠军次数、亚军次数确定排名");}
                else {s.race++;s.phase="SELECT_RACERS";s.selections.clear();s.racers.clear();s.order.clear();s.active="";if(s.race==3&&new ModePolicy(s.players.size()).largeRoom()){s.phase="DRAFT";s.draftBatch=0;s.draftOwners.clear();s.deck.clear();for(Role role:Role.values())s.deck.add(role.name());for(int i=s.deck.size()-1;i>0;i--)Collections.swap(s.deck,i,draw(i+1,"MID_MATCH_DRAFT_SHUFFLE"));nextDraftBatch();emit("DraftRestarted","","后两轮重新选秀，每人选择两个角色");}else emit("NextRace","","请选择第 "+s.race+" 轮参赛者");}
            }
            case "CONTINUE" -> {require(player.equals("SYSTEM")&&s.yielded,"ILLEGAL_ACTION","只允许系统恢复分片");s.yielded=false;}
            case "PAUSE" -> {require(player.equals("SYSTEM"),"FORBIDDEN","只允许系统保存故障暂停");pause(str(p,"reason"));}
            case "RESUME" -> {require(player.equals("SYSTEM")&&s.phase.equals("ENGINE_PAUSED")&&s.pauseReason.equals("BUDGET"),"ILLEGAL_ACTION","只有计算预算暂停可直接恢复；规则缺口需要新裁定");s.phase="RACING";s.pauseReason="";s.yieldCount=0;}
            default -> throw new RuleException("ILLEGAL_ACTION","未知游戏命令");
        }
        run();return s;
    }
    public void runFixture(State state,RandomSource random){this.s=state;this.random=random;run();}
    private void nextDraftBatch(){
        s.display.clear();for(int i=0;i<new ModePolicy(s.players.size()).batchSize();i++)s.display.add(s.deck.remove(0));
        s.draftDisplay=new ArrayList<>(s.display);
        s.draftOrder=new ModePolicy(s.players.size()).draftOrder(s.players,s.draftBatch+(new ModePolicy(s.players.size()).largeRoom()&&s.race>=3?1:0));s.draftCursor=0;
    }
    private void prepareRace(){
        s.phase="RACING";s.pendingNormal.clear();s.awarded.clear();s.eliminated.clear();s.extras.clear();s.nextOverride="";s.normalCursor=0;s.active="";s.racers.clear();s.order.clear();s.frames.clear();
        TrackManifest track=TrackManifest.test(s.race%2==0);s.track=track.effects();s.trackId=track.id();s.finish=track.finishIndex();
        for(int i=0;i<s.players.size();i++){
            String player=s.players.get((s.starter+i)%s.players.size());
            for(String card:s.selections.get(player)){
                Racer r=new Racer("r"+s.race+"-"+(s.order.size()+1),player,card);s.racers.put(r.id,r);s.order.add(r.id);s.hands.get(player).remove(card);
            }
        }
        emit("RacePrepared","","第 "+s.race+" 轮阵容公开 · "+s.trackId);
        List<Frame> frames=new ArrayList<>();frames.add(root("RACE_START"));frames.add(f("SYNC"));
        for(String id:s.order){Frame start=f("START_ABILITY",id);frames.add(start);}
        frames.add(f("NEXT_TURN"));push(frames);
    }
    private void run(){
        int steps=0;
        while(s.decision==null&&!s.frames.isEmpty()&&!s.phase.equals("ENGINE_PAUSED")&&!s.phase.endsWith("RESULT")){
            if(++steps>budget){s.yielded=true;s.yieldCount++;emit("EngineYielded","","计算分片，已保存进度");if(s.yieldCount>=16)pause("BUDGET");return;}
            Frame f=s.frames.remove(0);
            switch(f.kind){
                case "ROOT" -> {s.series=uid("series");s.lastDistribution.clear();s.receipts.clear();s.effectCounts.clear();s.receiptCounts.clear();s.distributionCounts.clear();s.completed.clear();}
                case "SYNC" -> sync(f);
                case "START_ABILITY" -> startAbility(f);
                case "NEXT_TURN" -> nextTurn();
                case "CHOOSE_RUNNER" -> chooseRunner(f);
                case "TURN_START" -> turnStart();
                case "GATE" -> gate();
                case "MAIN" -> main(f);
                case "ROLL" -> roll(f);
                case "REROLL" -> reroll(f);
                case "FINAL" -> finalRoll();
                case "PLAN" -> plan(f);
                case "END_TURN" -> endTurn();
                case "ABILITY" -> ability(f);
                case "MOVE" -> move(f);
                case "REACTIONS" -> reactions(f);
                case "TRACK" -> track(f);
                case "COMPLETE" -> complete(f);
                case "TRIP" -> {if(alive(f.actor)){r(f.actor).trip=true;emit("Tripped",f.actor,"绊倒");}if(!f.completions.isEmpty())push(completionWindow(f.completions));}
                default -> throw new IllegalStateException("Unknown frame "+f.kind);
            }
        }
        if(!s.yielded)s.yieldCount=0;
    }
    private void nextTurn(){
        if(checkGap())return;
        String selected="";
        if(alive(s.nextOverride)){selected=s.nextOverride;s.pendingNormal.clear();s.normalCursor=(s.order.indexOf(selected)+1)%s.order.size();}
        s.nextOverride="";
        while(selected.isEmpty()&&!s.extras.isEmpty()){String id=s.extras.remove(0);if(alive(id))selected=id;}
        while(selected.isEmpty()&&!s.pendingNormal.isEmpty()){String id=s.pendingNormal.remove(0);if(alive(id))selected=id;}
        if(selected.isEmpty())for(int i=0;i<s.order.size();i++){
            int index=s.normalCursor;String id=s.order.get(index);
            if(s.players.size()<=3 && index%2==0 && index+1<s.order.size()){
                String partner=s.order.get(index+1);
                if(alive(id)&&alive(partner)&&r(id).player.equals(r(partner).player)){
                    Frame choice=f("CHOOSE_RUNNER",id);choice.value=index;
                    ask(choice,"TURN_ORDER","本次先让哪位角色行动？",opts(id,label(id)+" 先行动",partner,label(partner)+" 先行动"),id);return;
                }
            }
            s.normalCursor=(index+1)%s.order.size();if(alive(id)){selected=id;break;}
        }
        if(selected.isEmpty()){pause("RULE_GAP/NO_ACTIVE_RACERS");return;}
        beginTurn(selected);
    }
    private void chooseRunner(Frame f){
        int index=f.value;String first=s.order.get(index),second=s.order.get(index+1);
        require((f.choice.equals(first)||f.choice.equals(second))&&alive(f.choice),"ILLEGAL_TARGET","请选择本行动段尚未行动的角色");
        String remaining=f.choice.equals(first)?second:first;s.pendingNormal.add(remaining);
        s.normalCursor=(index+2)%s.order.size();emit("TurnOrderChosen",f.choice,"选择先行动角色",Map.of("first",f.choice,"second",remaining));
        beginTurn(f.choice);
    }
    private void beginTurn(String selected){
        s.active=selected;s.turnNo++;s.turnStart=r(selected).position;s.cancelled=false;s.wholeSkip=false;s.rawDie=0;s.prediction=0;s.rerolls.clear();
        emit("TurnStarted",selected,"开始行动");push(root("TURN_START"),f("SYNC"),f("TURN_START"),f("GATE"));
    }
    private void turnStart(){
        if(!alive(s.active))return;Racer a=r(s.active);Role role=role(a);Frame af=af(a.id,"turnStart");
        if(role==Role.HARE&&active().size()>1&&active().stream().allMatch(x->x.id.equals(a.id)||x.position<a.position)){s.wholeSkip=true;signal(a.id,Role.HARE,a.id);emit("TurnSkipped",a.id,"飞兔独自领先，跳过整个回合");}
        else if(role==Role.CHEERLEADER||role==Role.GENIUS||role==Role.HYPNOTIST||role==Role.PARTY_ANIMAL||role==Role.THIRD_WHEEL)push(af);
        else if(role==Role.MASTERMIND&&a.firstTurn)push(af);
        else if(role==Role.LOVEABLE_LOSER&&active().stream().allMatch(x->x.id.equals(a.id)||x.position>a.position))push(af);
        a.firstTurn=false;
    }
    private void gate(){
        if(!alive(s.active)||s.cancelled||s.wholeSkip){push(root("TURN_END"),f("END_TURN"));return;}
        if(r(s.active).trip){r(s.active).trip=false;emit("Recovered",s.active,"起身并消耗本次行动");push(root("TURN_END"),f("END_TURN"));return;}
        push(f("MAIN",s.active));
    }
    private void main(Frame f){
        if(!alive(f.actor)){push(root("TURN_END"),f("END_TURN"));return;}
        if(f.choice.isEmpty()){
            Map<String,String> choices=opts("ROLL","投掷骰子");
            if(has(f.actor,Role.LEGS))choices.put("LEGS","大长腿：固定前进 5 格");
            if(has(f.actor,Role.FLIP_FLOP))for(Racer other:active())if(!other.id.equals(f.actor))choices.put(other.id,"换位 · "+label(other.id));
            ask(f,"MAIN_ACTION","请选择本次行动",choices,"ROLL");return;
        }
        if(f.choice.equals("ROLL"))push(f("ROLL",f.actor));
        else {Frame ability=af(f.actor,"main");ability.choice=f.choice;push(root("NO_DICE_MAIN"),ability,root("TURN_END"),f("END_TURN"));}
    }
    private void roll(Frame f){
        if(!alive(f.actor)){push(root("TURN_END"),f("END_TURN"));return;}
        s.rawDie=1+draw(6,"MAIN");
        if(has(f.actor,Role.MAGICIAN))s.rerolls.put(f.actor+":MAGICIAN",2);
        for(Racer a:active())if(role(a)==Role.DICEMONGER)s.rerolls.put(a.id+":DICEMONGER",1);
        emit("RollProposed",f.actor,"临时骰面 "+s.rawDie,Map.of("die",s.rawDie));push(f("REROLL",f.actor));
    }
    private void reroll(Frame f){
        if(!alive(f.actor)){push(root("TURN_END"),f("END_TURN"));return;}
        if(has(f.actor,Role.MAGICIAN))s.rerolls.putIfAbsent(f.actor+":MAGICIAN",2);
        for(Racer grant:active())if(role(grant)==Role.DICEMONGER)s.rerolls.putIfAbsent(grant.id+":DICEMONGER",1);
        Map<String,String> choices=opts("KEEP","保留 "+s.rawDie+" 点");
        for(var e:s.rerolls.entrySet())if(e.getValue()>0&&grantValid(e.getKey(),f.actor))choices.put(e.getKey(),"重掷 · "+label(e.getKey().split(":")[0])+"（剩余 "+e.getValue()+"）");
        if(f.choice.isEmpty()){
            if(choices.size()==1&&s.rerolls.isEmpty()){push(root("FINAL_ROLL"),f("FINAL"));return;}
            ask(f,"REROLL","临时骰面尚未生效",choices,"KEEP");return;
        }
        if(f.choice.equals("KEEP")){push(root("FINAL_ROLL"),f("FINAL"));return;}
        require(choices.containsKey(f.choice),"ILLEGAL_ACTION","重掷来源已失效");
        Frame a=af(f.choice.split(":")[0],"reroll");a.text=f.actor;a.choice=f.choice;
        push(root("REROLL"),a,f("REROLL",f.actor));
    }
    private boolean grantValid(String key,String roller){String[] k=key.split(":");return alive(k[0])&&r(k[0]).ability.equals(k[1])&&(k[1].equals("DICEMONGER")||k[0].equals(roller));}
    private void finalRoll(){
        if(!alive(s.active)){push(root("TURN_END"),f("END_TURN"));return;}
        emit("RollFinalized",s.active,"最终骰面 "+s.rawDie,Map.of("die",s.rawDie));
        List<Frame> out=new ArrayList<>();
        for(Racer a:priority()){
            Role role=role(a);boolean match=(role==Role.INCHWORM&&s.rawDie==1&&!a.id.equals(s.active))||(role==Role.LACKEY&&s.rawDie==6&&!a.id.equals(s.active))||(role==Role.SKIPPER&&s.rawDie==1)||(role==Role.GENIUS&&a.id.equals(s.active)&&s.prediction==s.rawDie)||(role==Role.SISYPHUS&&a.id.equals(s.active)&&s.rawDie==6);
            if(match){Frame af=af(a.id,"finalRoll");af.text=s.active;out.add(af);}
        }
        out.add(f("PLAN",s.active));out.add(root("TURN_END"));out.add(f("END_TURN"));push(out);
    }
    private void plan(Frame f){
        if(!alive(f.actor)||s.cancelled)return;
        Role role=role(r(f.actor));
        if((role==Role.ALCHEMIST&&s.rawDie<=2)||role==Role.ROCKET_SCIENTIST){
            Frame a=af(f.actor,"main");push(a);return;
        }
        Frame move=movement(f.actor,s.rawDie+modifier(f.actor),"ROLL_MAIN","MAIN_ACTION:"+f.actor+":ROLL");push(move);
    }
    private int modifier(String actor){
        Racer a=r(actor);int n=0;
        if(role(a)==Role.BLIMP){n+=a.position<15?3:-1;signal(a.id,Role.BLIMP,a.id);}
        if(role(a)==Role.HARE){n+=2;signal(a.id,Role.HARE,a.id);}
        if(role(a)==Role.PARTY_ANIMAL){int bonus=(int)active().stream().filter(x->!x.id.equals(actor)&&x.position==a.position).count();n+=bonus;if(bonus>0)signal(a.id,Role.PARTY_ANIMAL,actor);}
        for(Racer x:active()){if(role(x)==Role.COACH&&x.position==a.position){n++;signal(x.id,Role.COACH,actor);}if(role(x)==Role.GUNK&&!x.id.equals(actor)){n--;signal(x.id,Role.GUNK,actor);}}
        return n;
    }
    private void endTurn(){
        emit("TurnEnded",s.active,"本次行动结束");List<Frame> out=new ArrayList<>();
        Racer a=s.racers.get(s.active);
        if(a!=null&&Math.abs(a.position-s.turnStart)<=1)for(Racer x:priority())if(role(x)==Role.HECKLER)out.add(af(x.id,"turnEnd"));
        out.add(f("NEXT_TURN"));push(out);
    }
    private void startAbility(Frame f){
        if(!alive(f.actor))return;Racer a=r(f.actor);Role role=role(a);
        if(role!=Role.EGG&&role!=Role.TWIN&&role!=Role.SISYPHUS)return;
        if(a.initialized.add(role.name()))push(af(a.id,"raceStart"));
    }
    private void ability(Frame f){
        if(!alive(f.actor)||(!f.binding.isEmpty()&&!r(f.actor).binding.equals(f.binding)))return;
        Role role=Role.valueOf(f.ability);Racer a=r(f.actor);
        // Resolve target choices before admission; declining an option must not consume a guard receipt.
        if(f.choice.isEmpty()){
            Map<String,String> choices=new LinkedHashMap<>();String prompt="";boolean optional=false;
            switch(role){
                case CHEERLEADER -> {choices=opts("YES","发动：末位全体 +2，自己 +1");optional=true;prompt="是否发动拉拉队？";}
                case GENIUS -> {if(f.component.equals("turnStart")){for(int i=1;i<=6;i++)choices.put(""+i,"预测 "+i+" 点");prompt="预测本回合最终骰面";}}
                case HYPNOTIST -> {for(Racer x:active())if(!x.id.equals(a.id))choices.put(x.id,"传送 "+label(x.id)+" 到你的格子");optional=true;prompt="选择催眠目标";}
                case THIRD_WHEEL -> {for(Racer x:active())if(x.position!=a.position&&at(x.position).size()==2)choices.put(""+x.position,"传送到第 "+x.position+" 格");optional=true;prompt="选择恰好两人的地盘";}
                case MASTERMIND -> {for(Racer x:active())if(!x.id.equals(a.id))choices.put(x.id,label(x.id));prompt="预测本轮冠军角色";}
                case DUELIST -> {for(String id:f.targets)if(alive(id)&&r(id).position==a.position&&!id.equals(a.id))choices.put(id,"决斗 · "+label(id));optional=true;prompt="是否与同格角色决斗？";}
                case ALCHEMIST -> {choices=opts("YES","将基础步数改为 4");optional=true;prompt="炼金术士：是否替换步数？";}
                case ROCKET_SCIENTIST -> {choices=opts("YES","双倍原始点数，然后绊倒");optional=true;prompt="是否发动火箭？";}
                case EGG -> {
                    if(f.options.isEmpty()){List<String> pool=Arrays.stream(Role.values()).filter(x->x!=Role.EGG&&!a.visited.contains(x.name())).map(Enum::name).collect(Collectors.toCollection(ArrayList::new));for(int i=0;i<3&&!pool.isEmpty();i++)f.options.add(pool.remove(draw(pool.size(),"EGG_TRANSFORM")));}
                    for(String card:f.options)if(!a.visited.contains(card))choices.put(card,Role.valueOf(card).displayName);prompt="蛋蛋：选择变身角色";
                }
                case TWIN -> {for(String card:s.history)if(!a.visited.contains(card))choices.put(card,Role.valueOf(card).displayName);prompt="双胞胎：选择历史冠军模板";}
                default -> {}
            }
            if(!choices.isEmpty()){
                String fallback=choices.keySet().iterator().next();if(optional){choices.put("NO","放弃能力");fallback="NO";}
                ask(f,"ABILITY",prompt,choices,fallback);return;
            }
            if(role==Role.EGG||role==Role.TWIN||role==Role.HYPNOTIST||role==Role.THIRD_WHEEL||role==Role.MASTERMIND||role==Role.DUELIST)return;
        }
        if(f.choice.equals("NO")){
            if(role==Role.ALCHEMIST||role==Role.ROCKET_SCIENTIST)push(movement(a.id,s.rawDie+modifier(a.id),"ROLL_MAIN","MAIN_ACTION:"+a.id+":ROLL"));return;
        }
        if(role==Role.GENIUS&&f.component.equals("turnStart")){s.prediction=Integer.parseInt(f.choice);privateEvent(a.player,"PredictionDeclared",a.id,"预测已保存");return;}
        if(role==Role.MASTERMIND){if(alive(f.choice)&&!f.choice.equals(a.id)){a.forecast=f.choice;privateEvent(a.player,"ForecastDeclared",a.id,"冠军预测已保存");}return;}
        if(role==Role.DUELIST){if(!alive(f.choice)||r(f.choice).position!=a.position)return;f.targets=new ArrayList<>(List.of(f.choice));}
        if(role==Role.HYPNOTIST){if(!alive(f.choice)||f.choice.equals(a.id))return;f.targets=new ArrayList<>(List.of(f.choice));}
        if(role==Role.THIRD_WHEEL&&at(Integer.parseInt(f.choice)).size()!=2)return;
        if(role==Role.CHEERLEADER){int min=active().stream().mapToInt(x->x.position).min().orElse(0);f.targets=at(min).stream().map(x->x.id).collect(Collectors.toCollection(ArrayList::new));}
        if(role==Role.PARTY_ANIMAL)f.targets=active().stream().filter(x->!x.id.equals(a.id)).map(x->x.id).collect(Collectors.toCollection(ArrayList::new));
        if(role==Role.BABA_YAGA||role==Role.BANANA||role==Role.CENTAUR||role==Role.MOUTH){f.targets.removeIf(id->!alive(id));if(f.targets.isEmpty())return;}
        if(role==Role.SKIPPER&&!s.nextOverride.isEmpty())return;
        if(f.targets.isEmpty())f.targets.add(a.id);
        if(role==Role.SCOOCHER&&spatialCycleBlocked(a,Math.min(s.finish,a.position+1))){
            emit("TriggerSkippedByCycleRule",a.id,"循环已执行两轮，保留最后合法位置",Map.of("rule","TWO_ROUNDS_SPATIAL","sourceKey",f.source));return;
        }
        if(!admit(f))return;
        f.use=uid("use");emit("AbilityUseAccepted",a.id,Role.valueOf(f.ability).displayName+" 发动能力",Map.of("ability",f.ability,"component",f.component,"triggerActor",f.text.isEmpty()?s.active:f.text,"triggerMode",a.id.equals(f.text.isEmpty()?s.active:f.text)?"SELF":"OTHER"));
        Completion c=completion(f);
        switch(role){
            case CHEERLEADER -> {
                Frame group=group(f.targets,Collections.nCopies(f.targets.size(),2),"EFFECT_MOVE",c.source);
                Frame own=movement(a.id,1,"EFFECT_MOVE",c.source);own.completions.add(c);push(group,own);
            }
            case HYPNOTIST -> {Frame m=warp(f.choice,a.position,c.source);m.completions.add(c);push(m);}
            case THIRD_WHEEL -> {Frame m=warp(a.id,Integer.parseInt(f.choice),c.source);m.completions.add(c);push(m);}
            case PARTY_ANIMAL -> {
                List<Integer> amounts=f.targets.stream().map(id->Integer.compare(a.position,r(id).position)).toList();Frame m=group(f.targets,amounts,"EFFECT_MOVE",c.source);m.completions.add(c);push(m);
            }
            case LOVEABLE_LOSER -> {score(a.id,1,"小可怜");push(completionWindow(List.of(c)));}
            case SISYPHUS -> {
                if(f.component.equals("raceStart")){score(a.id,4,"西西弗斯开赛");push(completionWindow(List.of(c)));}
                else {s.cancelled=true;score(a.id,-1,"西西弗斯骰 6");Frame m=warp(a.id,0,c.source);m.completions.add(c);push(m);}
            }
            case EGG,TWIN -> {
                Frame completionFrame=completionWindow(List.of(c));for(Racer observer:active())completionFrame.observers.put(observer.id,observer.binding);
                a.visited.add(a.template);a.template=f.choice;a.ability=f.choice;a.binding=f.choice+":"+uid("binding");a.visited.add(f.choice);
                emit("Transformed",a.id,"变身为 "+Role.valueOf(f.choice).displayName,Map.of("template",f.choice));
                push(f("SYNC"),completionFrame,f("START_ABILITY",a.id));
            }
            case LEGS -> {Frame m=movement(a.id,5,"NO_DICE_MAIN",c.source);m.completions.add(c);push(m);}
            case FLIP_FLOP -> {
                if(!alive(f.choice))return;Frame m=group(List.of(a.id,f.choice),List.of(r(f.choice).position,a.position),"WARP",c.source);m.completions.add(c);push(m);
            }
            case ALCHEMIST -> {Frame m=movement(a.id,4+modifier(a.id),"ROLL_MAIN",c.source);m.completions.add(c);push(m);}
            case ROCKET_SCIENTIST -> {
                Frame m=movement(a.id,2*s.rawDie+modifier(a.id),"ROLL_MAIN",c.source);Frame trip=f("TRIP",a.id);trip.completions.add(c);push(m,trip);
            }
            case INCHWORM -> {s.cancelled=true;Frame m=movement(a.id,1,"EFFECT_MOVE",c.source);m.completions.add(c);push(m);}
            case LACKEY,HECKLER -> {Frame m=movement(a.id,2,"EFFECT_MOVE",c.source);m.completions.add(c);push(m);}
            case GENIUS -> {s.extras.add(a.id);emit("ExtraTurnRequested",a.id,"获得额外回合");push(completionWindow(List.of(c)));}
            case SKIPPER -> {s.nextOverride=a.id;emit("NextTurnRequested",a.id,"下个回合从船长开始");push(completionWindow(List.of(c)));}
            case BABA_YAGA,BANANA -> {
                for(String target:f.targets)if(alive(target)){r(target).trip=true;emit("Tripped",target,"被 "+label(a.id)+" 绊倒");}push(completionWindow(List.of(c)));
            }
            case CENTAUR -> {Frame m=group(f.targets,Collections.nCopies(f.targets.size(),-2),"EFFECT_MOVE",c.source);m.completions.add(c);push(m);}
            case MOUTH -> {
                String target=f.targets.getFirst();if(alive(target)&&r(target).position==a.position){r(target).status="ELIMINATED";s.eliminated.add(target);emit("Eliminated",target,"被大嘴巴淘汰");}
                if(!checkGap())push(f("SYNC"),completionWindow(List.of(c)));
            }
            case DUELIST -> {
                int d1=draw(6,"DUEL")+1,d2=draw(6,"DUEL")+1;String winner=d1>=d2?a.id:f.choice;
                emit("DuelRolled",a.id,"决斗 "+d1+" : "+d2,Map.of("first",d1,"second",d2,"winner",winner));
                Frame m=movement(winner,2,"DUEL_WIN_MOVE",c.source);m.completions.add(c);push(m);
            }
            case MAGICIAN,DICEMONGER -> {
                s.rerolls.compute(f.choice,(k,v)->v-1);int old=s.rawDie;s.rawDie=draw(6,"MAIN_REROLL")+1;
                emit("RollDiscarded",f.text,"废弃临时骰面 "+old);emit("RollProposed",f.text,"新临时骰面 "+s.rawDie,Map.of("die",s.rawDie));
                if(role==Role.DICEMONGER&&!a.id.equals(f.text)){Frame m=movement(a.id,1,"EFFECT_MOVE",c.source);m.completions.add(c);push(m);}else push(completionWindow(List.of(c)));
            }
            case SCOOCHER,ROMANTIC -> {Frame m=movement(a.id,1,"EFFECT_MOVE",c.source);m.completions.add(c);push(m);}
            default -> throw new IllegalStateException("No active component for "+role);
        }
    }
    private boolean admit(Frame f){
        String own="CHARACTER:"+f.actor+":"+f.ability+":"+f.component;
        String receipt=CycleGuard.receipt(f.source,f.actor,f.ability)+"/"+f.component+"/"+String.join(",",new TreeSet<>(f.targets));
        String reason=CycleGuard.admit(s,CycleGuard.effect(own,f.component,f.targets),receipt,null);
        if(!reason.isEmpty()){emit("TriggerSkippedByCycleRule",f.actor,"循环保护 "+reason,Map.of("rule",reason,"sourceKey",f.source,"effectKey",own,"distribution",CycleGuard.distribution(s)));return false;}return true;
    }
    private void sync(Frame f){
        List<Frame> continuation=new ArrayList<>();
        for(Racer a:priority()){
            if(!a.template.equals("COPYCAT"))continue;
            int max=active().stream().mapToInt(x->x.position).max().orElse(0);
            List<Racer> leaders=priority().stream().filter(x->x.position==max&&!x.id.equals(a.id)).toList();if(leaders.isEmpty())continue;
            String signature=leaders.stream().map(x->x.id+":"+x.ability).collect(Collectors.joining(","));
            String selected=a.copyTarget;
            if(f.actor.equals(a.id)&&!f.choice.isEmpty())selected=f.choice;
            else if(leaders.size()>1&&!signature.equals(a.copyCandidates)){
                Frame resume=f("SYNC",a.id);Map<String,String> choices=new LinkedHashMap<>();leaders.forEach(x->choices.put(x.id,label(x.id)));ask(resume,"COPYCAT","模仿猫：选择并列领先者",choices,leaders.getFirst().id);return;
            }else if(leaders.size()==1)selected=leaders.getFirst().id;
            final String selectedId=selected;
            if(leaders.stream().noneMatch(x->x.id.equals(selectedId)))selected=leaders.getFirst().id;
            Racer target=r(selected);a.copyTarget=selected;a.copyCandidates=signature;
            String ability=target.ability;
            if(ability.equals("COPYCAT"))continue;
            if(!a.ability.equals(ability)){
                signal(a.id,Role.COPYCAT,target.id);a.ability=ability;a.binding=ability+":"+uid("binding");emit("BindingChanged",a.id,"复制了 "+Role.valueOf(ability).displayName,Map.of("ability",ability));
                if(ability.equals("HUGE_BABY")){Frame normalize=group(List.of(),List.of(),"NORMALIZE","PASSIVE:"+a.id+":HUGE_BABY");continuation.add(normalize);}
            }
        }
        if(!continuation.isEmpty())push(continuation);
    }
    private void move(Frame f){
        if(f.stage==0){
            for(Racer a:active()){f.before.put(a.id,a.position);f.observers.put(a.id,a.binding);}
            Set<String> departing=new HashSet<>();
            for(int i=0;i<f.targets.size();i++)if(alive(f.targets.get(i))&&f.amounts.get(i)!=0)departing.add(f.targets.get(i));
            Set<String> seenDepartureSets=new HashSet<>();
            while(true){
                String key=String.join(",",new TreeSet<>(departing));
                if(!seenDepartureSets.add(key)){stopSpatialCycle(f,"PATH_DEPENDENCY");return;}
                Map<String,Integer> next=new LinkedHashMap<>();Set<String> actual=new HashSet<>();
                for(int i=0;i<f.targets.size();i++){
                    String id=f.targets.get(i);if(!alive(id))continue;Racer a=r(id);int amount=f.amounts.get(i);
                    int dest=f.mode.equals("WARP")?Math.max(0,Math.min(s.finish,amount)):path(a,amount,f.mode,departing);
                    if(!f.mode.equals("WARP")&&blocked(a,amount,dest))dest=a.position;
                    next.put(id,dest);if(dest!=a.position)actual.add(id);
                }
                f.planned=next;if(actual.equals(departing))break;departing=actual;
            }
            f.stage=1;
        }
        if(f.stage==1){
            if(!f.choice.isEmpty()){
                if(f.choice.equals("YES")&&alive(f.text)){
                    Frame follow=af(f.text,"follow");follow.source=f.source;follow.targets.add(f.text);
                    if(admit(follow)){
                        int dest=f.planned.get(f.token);f.planned.put(f.text,dest);f.followers.add(f.text);
                        follow.use=uid("use");f.completions.add(completion(follow));emit("AbilityUseAccepted",f.text,"吸盘鱼选择跟随",Map.of("ability","SUCKERFISH","triggerMode","OTHER"));
                    }
                }f.options.add(f.text);f.choice="";
            }
            if(!f.mode.equals("WARP")&&!f.mode.equals("NORMALIZE")){
                for(Racer fish:priority())if(role(fish)==Role.SUCKERFISH&&!f.options.contains(fish.id)&&f.planned.getOrDefault(fish.id,fish.position)==fish.position){
                    for(String leader:orderedKeys(f.planned)){
                        if(leader.equals(fish.id)||f.followers.contains(leader))continue;
                        int dest=f.planned.get(leader),start=f.before.get(leader);
                        if(dest==start||fish.position!=start||blocked(fish,dest-start,dest))continue;
                        String receipt=CycleGuard.receipt(f.source,fish.id,"SUCKERFISH")+"/follow/"+fish.id;
                        if(CycleGuard.exhausted(s,receipt)){emit("TriggerSkippedByCycleRule",fish.id,"循环保护：已跟随两次",Map.of("rule","TWO_ROUNDS_SOURCE","sourceKey",f.source));f.options.add(fish.id);break;}
                        f.text=fish.id;f.token=leader;
                        askAs(f,fish.id,"FOLLOW","跟随 "+label(leader)+" 到第 "+dest+" 格？",opts("YES","跟随","NO","不跟随"),"NO");return;
                    }
                }
            }
            f.stage=2;
        }
        Map<String,Integer> working=new LinkedHashMap<>(f.before);working.putAll(f.planned);
        // Spatial normalization is a pure working board until the whole batch has a legal final state.
        State guard=new State();guard.racers=s.racers;
        guard.effectCounts=new LinkedHashMap<>(s.effectCounts);guard.lastDistribution=new LinkedHashMap<>(s.lastDistribution);guard.distributionCounts=new LinkedHashMap<>(s.distributionCounts);
        List<String[]> repulsions=new ArrayList<>();
        boolean changed=true;int safety=0;
        while(changed){
            changed=false;
            if(++safety>150){stopSpatialCycle(f,"SPATIAL_CYCLE");return;}
            for(Racer baby:priority())if(role(baby)==Role.HUGE_BABY){
                int pos=working.get(baby.id);if(pos==0||pos==s.finish)continue;
                for(Racer target:priority())if(!target.id.equals(baby.id)&&working.get(target.id)==pos){
                    String key=CycleGuard.effect("PASSIVE:"+baby.id+":HUGE_BABY","repel",List.of(target.id));
                    String reason=CycleGuard.admit(guard,key,null,working);
                    if(!reason.isEmpty()){stopSpatialCycle(f,reason);return;}
                    working.put(target.id,pos-1);repulsions.add(new String[]{baby.id,target.id});changed=true;
                }
            }
        }
        s.effectCounts=guard.effectCounts;s.lastDistribution=guard.lastDistribution;s.distributionCounts=guard.distributionCounts;
        for(String[] repel:repulsions)signal(repel[0],Role.HUGE_BABY,repel[1]);
        f.after.putAll(working);
        boolean any=false;
        for(Racer a:active()){
            int old=a.position, dest=working.get(a.id);Integer direct=f.planned.get(a.id);
            int targetIndex=f.targets.indexOf(a.id);
            if(targetIndex>=0&&!f.mode.equals("WARP")&&!f.mode.equals("NORMALIZE")){
                int amount=f.amounts.get(targetIndex);
                if(role(a)==Role.LEAPTOAD&&direct!=null&&direct!=old&&direct!=Math.max(0,Math.min(s.finish,old+amount)))signal(a.id,Role.LEAPTOAD,a.id);
                if(direct!=null&&direct==old&&old+amount>=s.finish&&amount!=s.finish-old)for(Racer blocker:active())if(!blocker.id.equals(a.id)&&role(blocker)==Role.STICKLER)signal(blocker.id,Role.STICKLER,a.id);
            }
            if(direct!=null&&direct!=old&&!f.mode.equals("WARP")&&!f.mode.equals("NORMALIZE")){
                any=true;emit("MoveCommitted",a.id,"从 "+old+" 移动到 "+direct,Map.of("from",old,"to",direct,"sourceKey",f.source));
            }
            if(dest!=old&&(f.mode.equals("WARP")||direct==null||dest!=direct)){
                any=true;emit("WarpCommitted",a.id,"传送至 "+dest,Map.of("from",direct==null?old:direct,"to",dest,"sourceKey",f.source));
            }
            a.position=dest;
            if(dest!=old||(direct!=null&&direct!=old&&!f.mode.equals("WARP"))){a.arrivalToken=uid("arrival");f.arrivals.put(a.id,a.arrivalToken);}
        }
        // Completion anchors share the atomic arrival window, not a delayed post-arrival queue.
        List<Completion> committed=new ArrayList<>();
        for(Completion c:f.completions)if(alive(c.actor)&&s.completed.add(c.use)){committed.add(c);emit("AbilityUseCompleted",c.actor,Role.valueOf(c.ability).displayName+" 能力完成",Map.of("ability",c.ability,"sourceKey",c.source,"useId",c.use));}
        f.completions=committed;
        if(terminal(f))return;
        if(any||!committed.isEmpty()){
            Frame reaction=f("REACTIONS");reaction.before=f.before;reaction.after=f.after;reaction.planned=f.planned;reaction.mode=f.mode;reaction.source=f.source;reaction.observers=f.observers;reaction.arrivals=f.arrivals;reaction.completions=committed;
            push(f("SYNC"),reaction);
        }
    }
    private boolean spatialCycleBlocked(Racer mover,int destination){
        if(destination==0||destination==s.finish)return false;
        return active().stream().anyMatch(baby->!baby.id.equals(mover.id)&&role(baby)==Role.HUGE_BABY&&baby.position==destination&&s.effectCounts.getOrDefault(CycleGuard.effect("PASSIVE:"+baby.id+":HUGE_BABY","repel",List.of(mover.id)),0)>=2);
    }
    private void stopSpatialCycle(Frame frame,String reason){
        // No part of this atomic move has committed; discard its completions and feedback.
        emit("TriggerSkippedByCycleRule",frame.targets.isEmpty()?"":frame.targets.getFirst(),"循环已停止，保留最后合法位置",Map.of("rule",reason,"sourceKey",frame.source));
    }
    private int path(Racer a,int amount,String mode,Set<String> departing){
        int pos=a.position;
        if(role(a)!=Role.LEAPTOAD||!Set.of("ROLL_MAIN","TRACK_MOVE","DUEL_WIN_MOVE").contains(mode))return Math.max(0,Math.min(s.finish,pos+amount));
        int direction=Integer.signum(amount),steps=Math.abs(amount);
        for(int i=0;i<steps;i++){
            pos+=direction;
            while(pos>0&&pos<s.finish&&occupied(pos,a.id,departing))pos+=direction;
            pos=Math.max(0,Math.min(s.finish,pos));if(pos==0||pos==s.finish)break;
        }return pos;
    }
    private boolean occupied(int pos,String self,Set<String> departing){return active().stream().anyMatch(x->!x.id.equals(self)&&x.position==pos&&!departing.contains(x.id));}
    private boolean blocked(Racer a,int amount,int dest){return dest>=s.finish&&amount!=s.finish-a.position&&active().stream().anyMatch(x->!x.id.equals(a.id)&&role(x)==Role.STICKLER);}
    private boolean terminal(Frame move){
        List<Racer> finishing=active().stream().filter(x->x.position>=s.finish).sorted(Comparator.comparingInt(x->move.followers.contains(x.id)?100+s.order.indexOf(x.id):s.order.indexOf(x.id))).toList();
        for(Racer a:finishing){a.status="FINISHED";emit("Finished",a.id,"冲过终点");}
        for(Racer a:finishing){
            if(hasAward(a.id))continue;
            award(a,"NORMAL");
            if(s.awarded.size()==1){
                for(Racer mastermind:priority())if(role(mastermind)==Role.MASTERMIND&&mastermind.forecast.equals(a.id)&&!hasAward(mastermind.id)){
                    signal(mastermind.id,Role.MASTERMIND,a.id);award(mastermind,"MASTERMIND");endRace();return true;
                }
            }
            if(s.awarded.size()>=2){endRace();return true;}
        }
        return !finishing.isEmpty()&&checkGap();
    }
    private boolean hasAward(String racer){return s.awards.stream().anyMatch(a->a.race==s.race&&a.racer.equals(racer));}
    private void award(Racer a,String reason){
        int rank=s.awarded.size()+1;int points=new int[][]{{3,1},{4,2},{4,2},{5,3}}[s.race-1][rank-1];
        s.awarded.add(a.player);s.awards.add(new Award(s.race,rank,points,a,reason));score(a.id,points,"第 "+rank+" 名");
        emit("AwardClaimed",a.id,"获得第 "+rank+" 名 · +"+points+" 分",Map.of("player",a.player,"rank",rank,"points",points,"reason",reason));
        if(rank==1)s.history.add(a.template);
    }
    private void endRace(){
        if(!s.eliminated.isEmpty())s.starter=s.players.indexOf(r(s.eliminated.getFirst()).player);
        else {Racer last=active().stream().min(Comparator.comparingInt(x->x.position)).orElse(null);s.starter=last==null?(s.starter+1)%s.players.size():s.players.indexOf(last.player);}
        for(String id:s.order)s.used.add(r(id).card);
        s.frames.clear();s.decision=null;s.extras.clear();s.nextOverride="";s.yielded=false;s.phase="RACE_RESULT";
        emit("RaceEnded","","第 "+s.race+" 轮比赛结束");
    }
    private boolean checkGap(){
        if(s.awarded.size()>=2)return false;
        List<Racer> remaining=active().stream().filter(x->!hasAward(x.id)).toList();
        if(remaining.size()>1)return false;
        if(remaining.size()==1){
            Racer survivor=remaining.getFirst();survivor.status="FINISHED";
            // Automatic podiums preserve the actual position and never invent a finish-line move.
            award(survivor,"LAST_REMAINING");
        }
        emit("SurvivorsSettled","","剩余角色已结算，未产生的名次空缺");endRace();return true;
    }
    private List<String> orderedKeys(Map<String,?> map){return s.order.stream().filter(map::containsKey).toList();}
    private void reactions(Frame f){
        List<Frame> tracks=new ArrayList<>(),characters=new ArrayList<>();
        List<String> moved=orderedKeys(f.arrivals);
        boolean simultaneous=moved.size()>=2;
        for(String id:moved)if(alive(id)){
            int pos=f.after.get(id);
            if(s.track.containsKey(pos)){Frame track=f("TRACK",id);track.value=pos;track.token=f.arrivals.get(id);track.source="TRACK:"+s.trackId+":"+pos+":"+s.track.get(pos);tracks.add(track);}
        }
        tracks.sort(Comparator.comparingInt(x->x.value));
        for(Racer observer:priority()){
            if(!Objects.equals(f.observers.get(observer.id),observer.binding))continue;
            Role role=role(observer);String id=observer.id;
            if(role==Role.BABA_YAGA){
                List<String> targets=new ArrayList<>();
                for(Racer x:priority())if(!x.id.equals(id)&&Objects.equals(f.after.get(id),f.after.get(x.id))&&(moved.contains(id)||moved.contains(x.id))&&!(moved.contains(id)&&moved.contains(x.id)))targets.add(x.id);
                if(!targets.isEmpty()){Frame a=af(id,"arrival");a.text=moved.contains(id)?id:targets.getFirst();a.targets=targets;characters.add(a);}
            }
            if(role==Role.DUELIST){
                List<String> targets=new ArrayList<>();
                for(Racer x:priority())if(!x.id.equals(id)&&Objects.equals(f.after.get(id),f.after.get(x.id))&&(moved.contains(id)||moved.contains(x.id))&&!(moved.contains(id)&&moved.contains(x.id)))targets.add(x.id);
                if(!targets.isEmpty()){Frame a=af(id,"arrival");a.text=moved.contains(id)?id:targets.getFirst();a.targets=targets;characters.add(a);}
            }
            if(role==Role.MOUTH&&moved.contains(id)){
                int pos=f.after.get(id);List<String> occupants=orderedKeys(f.before).stream().filter(x->!x.equals(id)&&f.before.get(x)==pos&&!moved.contains(x)&&alive(x)).toList();
                if(occupants.size()==1){Frame a=af(id,"arrival");a.targets.add(occupants.getFirst());characters.add(a);}
            }
            if(!f.mode.equals("WARP")&&!f.mode.equals("NORMALIZE")){
                if(role==Role.CENTAUR&&f.planned.containsKey(id)&&!Objects.equals(f.planned.get(id),f.before.get(id))){
                    Map<Integer,List<String>> groups=new TreeMap<>();
                    for(Racer x:priority())if(!x.id.equals(id)&&passed(id,x.id,f))groups.computeIfAbsent(f.before.get(x.id),k->new ArrayList<>()).add(x.id);
                    for(List<String> targets:groups.values()){Frame a=af(id,"passed");a.targets=targets;characters.add(a);}
                }
                if(role==Role.BANANA)for(String mover:orderedKeys(f.planned))if(!mover.equals(id)&&alive(mover)&&!Objects.equals(f.planned.get(mover),f.before.get(mover))&&passed(mover,id,f)){
                    Frame a=af(id,"passed");a.text=mover;a.targets.add(mover);characters.add(a);
                }
            }
            if(role==Role.ROMANTIC&&!simultaneous)for(String arrival:moved){int pos=f.after.get(arrival);long count=f.after.values().stream().filter(v->v==pos).count();if(count==2){Frame a=af(id,"arrival");a.text=arrival;a.source=f.source;characters.add(a);}}
            if(role==Role.SCOOCHER)for(Completion c:f.completions)if(!c.actor.equals(id)){Frame a=af(id,"completed");a.source=c.source;a.text=c.actor;characters.add(a);}
        }
        // Frames were collected in the frozen actor-first action ring. Within each actor, component order is stable.
        tracks.addAll(characters);push(tracks);
    }
    private boolean passed(String a,String b,Frame f){
        if(!f.before.containsKey(a)||!f.before.containsKey(b))return false;
        int before=Integer.compare(f.before.get(a),f.before.get(b));
        int after=Integer.compare(f.planned.getOrDefault(a,f.before.get(a)),f.planned.getOrDefault(b,f.before.get(b)));
        return before!=0&&after!=0&&before!=after;
    }
    private void track(Frame f){
        if(!alive(f.actor)||r(f.actor).position!=f.value||!r(f.actor).arrivalToken.equals(f.token))return;
        String effect=s.track.get(f.value);if(effect==null)return;
        String reason=CycleGuard.admit(s,CycleGuard.effect(f.source,"arrival",List.of(f.actor)),null,null);
        if(!reason.isEmpty()){emit("TriggerSkippedByCycleRule",f.actor,"地图循环保护 "+reason,Map.of("rule",reason));return;}
        String[] parts=effect.split(":");int n=Integer.parseInt(parts[1]);
        switch(parts[0]){
            case "SCORE" -> score(f.actor,n,"测试地图奖励");
            case "TRIP" -> {r(f.actor).trip=true;emit("Tripped",f.actor,"测试地图绊倒格");}
            case "MOVE" -> push(movement(f.actor,n,"TRACK_MOVE",f.source));
            default -> throw new IllegalStateException("Unknown track effect "+effect);
        }
    }
    private void complete(Frame f){
        Frame window=f("REACTIONS");if(f.observers.isEmpty()){for(Racer a:active())window.observers.put(a.id,a.binding);}else window.observers.putAll(f.observers);
        for(Completion c:f.completions)if(alive(c.actor)&&s.completed.add(c.use)){
            window.completions.add(c);emit("AbilityUseCompleted",c.actor,Role.valueOf(c.ability).displayName+" 能力完成",Map.of("ability",c.ability,"sourceKey",c.source,"useId",c.use));
        }
        push(window);
    }
    private Frame completionWindow(List<Completion> completions){Frame f=f("COMPLETE");f.completions.addAll(completions);return f;}
    private Completion completion(Frame f){return new Completion(f.actor,f.ability,f.component,f.use);}
    // Actual passive effects also notify Scoocher, after the current atomic operation commits.
    private void signal(String actor,Role ability,String initiator){emit("RoleTriggered",actor,ability.displayName+" 效果生效",Map.of("ability",ability.name(),"triggerActor",initiator,"triggerMode",actor.equals(initiator)?"SELF":"OTHER"));
        Frame window=f("REACTIONS");for(Racer a:active())window.observers.put(a.id,a.binding);
        window.completions.add(new Completion(actor,ability.name(),"passive",uid("passive")));push(window);
    }
    private void pause(String reason){s.phase="ENGINE_PAUSED";s.pauseReason=reason;s.yielded=false;emit("EnginePaused","","已保存现场并暂停："+reason);}
    private void score(String actor,int delta,String reason){Racer a=r(actor);s.scores.merge(a.player,delta,Integer::sum);emit("ScoreChanged",actor,reason+"："+(delta>=0?"+":"")+delta,Map.of("player",a.player,"delta",delta,"total",s.scores.get(a.player)));}
    private void ask(Frame f,String kind,String prompt,Map<String,String> options,String fallback){askAs(f,f.actor,kind,prompt,options,fallback);}
    private void askAs(Frame f,String actor,String kind,String prompt,Map<String,String> options,String fallback){
        Decision d=new Decision();d.id=uid("decision");d.player=r(actor).player;d.actor=actor;d.kind=kind;d.prompt=prompt;d.options.putAll(options);d.defaultOption=fallback;d.resume=f;s.decision=d;
        emit("DecisionRequested",actor,"等待 "+label(actor)+" 选择",Map.of("decisionId",d.id,"kind",kind));
    }
    private int draw(int bound,String purpose){return random.next(s,bound,purpose);}
    private String uid(String prefix){return prefix+"-"+(++s.serial);}
    private Racer r(String id){return s.racers.get(id);}
    private boolean alive(String id){return id!=null&&s.racers.containsKey(id)&&r(id).status.equals("ACTIVE");}
    private boolean has(String id,Role role){return alive(id)&&r(id).ability.equals(role.name());}
    private Role role(Racer a){return Role.valueOf(a.ability);}
    private List<Racer> active(){return s.order.stream().map(s.racers::get).filter(Objects::nonNull).filter(x->x.status.equals("ACTIVE")).toList();}
    private List<Racer> priority(){
        List<Racer> result=new ArrayList<>();int anchor=Math.max(0,s.order.indexOf(s.active));
        for(int i=0;i<s.order.size();i++){String id=s.order.get((anchor+i)%s.order.size());if(alive(id))result.add(r(id));}return result;
    }
    private List<Racer> at(int position){return active().stream().filter(x->x.position==position).toList();}
    private String label(String id){Racer a=r(id);return a==null?id:Role.valueOf(a.template).displayName+"（"+id+"）";}
    private Frame af(String actor,String component){Frame f=f("ABILITY",actor);f.ability=r(actor).ability;f.binding=r(actor).binding;f.component=component;return f;}
    private static Frame f(String kind){return new Frame(kind);}
    private static Frame f(String kind,String actor){Frame f=f(kind);f.actor=actor;return f;}
    private static Frame root(String name){Frame f=f("ROOT");f.text=name;return f;}
    private static Frame movement(String actor,int amount,String kind,String source){return group(List.of(actor),List.of(amount),kind,source);}
    private static Frame warp(String actor,int pos,String source){return movement(actor,pos,"WARP",source);}
    private static Frame group(List<String> actors,List<Integer> amounts,String kind,String source){Frame f=f("MOVE");f.targets.addAll(actors);f.amounts.addAll(amounts);f.mode=kind;f.source=source;return f;}
    private void push(Frame... frames){push(Arrays.asList(frames));}
    private void push(List<Frame> frames){s.frames.addAll(0,frames);}
    private void emit(String type,String actor,String text){emit(type,actor,text,Map.of());}
    private void emit(String type,String actor,String text,Map<String,Object> data){Event e=new Event();e.seq=++s.seq;e.gameId=s.id;e.eventId=s.id+":"+e.seq;e.rootActionId=s.series;e.commandVersion=s.version+1;if(data.get("ability")!=null)e.sourceRef=Role.valueOf(data.get("ability").toString()).sourceRef;e.type=type;e.actor=actor;e.text=text;e.race=s.race;e.turn=s.turnNo;e.series=s.series;e.data.putAll(data);e.source=Objects.toString(data.get("sourceKey"),"");s.events.add(e);}
    private void privateEvent(String player,String type,String actor,String text){emit(type,actor,text);s.events.getLast().visibility=player;}
    private static Map<String,String> opts(String... pairs){Map<String,String> m=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)m.put(pairs[i],pairs[i+1]);return m;}
    public static String str(Map<String,Object> p,String key){return Objects.toString(p.get(key),"");}
    public static List<String> list(Object value){if(!(value instanceof List<?> l))return List.of();return l.stream().map(Objects::toString).toList();}
}
