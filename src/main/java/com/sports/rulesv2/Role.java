package com.sports.rulesv2;
import java.util.*;
public enum Role {
 ALCHEMIST("炼金术士", "我的投掷结果为1或2时，可以改为前进4格", "SRC-07-R01"),
 BLIMP("飞艇", "赛程前半段（<15），我的投掷移动步数+3。赛程后半段（≥15），我的投掷移动步数-1", "SRC-07-R02"),
 COACH("教练", "停留在我地盘中的所有选手（包括我），投掷移动步数+1", "SRC-07-R03"),
 BABA_YAGA("芭芭雅嗄", "任何选手停留在我的地盘，或者我停留在任何选手的地盘，对方被绊倒", "SRC-07-R04"),
 CENTAUR("半人马", "我超过任何对手时，对方后退2格", "SRC-07-R05"),
 COPYCAT("模仿猫", "我复制目前处于第一名的选手的能力。若有多名选手，我可以选择其中1名", "SRC-07-R06"),
 BANANA("香蕉人", "任何超过我的选手，对方被绊倒", "SRC-07-R07"),
 CHEERLEADER("拉拉队", "我的回合开始时，可以让最落后地盘中的所有选手前进2格，且我前进1格", "SRC-07-R08"),
 DICEMONGER("骰子商人", "我为所有选手提供1次额外的重新投掷机会。若对手使用该机会，则我前进1格", "SRC-07-R09"),
 DUELIST("决斗者", "任何选手与我处于同一地盘时，可以与其决斗。双方各投掷1个骰子，点数高者前进2格，平局时我获胜", "SRC-07-R10"),
 GENIUS("天才", "我的回合开始时，预测我的投掷结果，若猜对则进行额外1个回合", "SRC-07-R11"),
 HECKLER("乐子人", "任何选手回合开始前后的距离相差不超过1格时，我前进2格", "SRC-07-R12"),
 EGG("蛋蛋", "比赛开始时，抽取3名新角色，选择1名变成TA", "SRC-07-R13"),
 GUNK("黏糊糊", "对手的投掷移动步数-1", "SRC-07-R14"),
 HUGE_BABY("巨婴", "除起点与终点外，任何选手不得停留在我的地盘，若停留则传送至我的身后，且过程中不算作与我停留在一起", "SRC-07-R15"),
 FLIP_FLOP("人字拖", "我可以放弃投掷骰子，改为与任意一名对手交换位置", "SRC-07-R16"),
 HARE("飞兔", "我的回合开始时，若我是第一名且孤身一人，则跳过回合。我的投掷移动步数+2", "SRC-07-R17"),
 HYPNOTIST("催眠大师", "我的回合开始时，可以将任意1名对手传送到我的地盘", "SRC-07-R18"),
 INCHWORM("蠕虫", "对手投掷出1时，跳过TA的回合，改为我前进1格", "SRC-07-R19"),
 LEGS("大长腿", "我可以放弃投掷骰子，改为前进5格", "SRC-07-R20"),
 MASTERMIND("幕后黑手", "我的第一回合开始时，预测第一名选手。若猜对则比赛立刻结束，且我获得第二名", "SRC-07-R21"),
 LACKEY("狗腿子", "对手投掷出6时，在TA移动前，我前进2格", "SRC-07-R22"),
 LOVEABLE_LOSER("小可怜", "我的回合开始时，若我是最后一名且孤身一人，则分数+1", "SRC-07-R23"),
 MOUTH("大嘴巴", "我停留在任何选手的地盘，且对方孤身一人，吃掉对方（直接淘汰）", "SRC-07-R24"),
 LEAPTOAD("跳跳蛙", "我主动移动（投掷骰子、地图效果、对决胜利）时，跳过其他选手的地盘", "SRC-07-R25"),
 MAGICIAN("魔术师", "我有2次额外的重新投掷机会", "SRC-07-R26"),
 PARTY_ANIMAL("派对高手", "我的回合开始时，所有对手向我移动1格。每有1名其他选手在我的地盘，我的投掷移动步数+1", "SRC-07-R27"),
 ROCKET_SCIENTIST("火箭专家", "我可以前进双倍的“投掷结果”步数，然后绊倒", "SRC-07-R28"),
 SISYPHUS("西西弗斯", "比赛开始时，分数+4。若我的投掷结果为6，则分数-1，并传送回起点", "SRC-07-R29"),
 SUCKERFISH("吸盘鱼", "我的地盘中若有任意对手移动，我可以选择跟随TA", "SRC-07-R30"),
 ROMANTIC("恋爱脑", "任何选手停留在某个地盘时，若地盘中恰好有2名选手，则我前进1格。若玩家同时移动，不会触发我的效果", "SRC-07-R31"),
 SKIPPER("船长", "任何选手投掷出1时，下个回合由我开始继续游戏", "SRC-07-R32"),
 THIRD_WHEEL("电灯泡", "我的回合开始时，我可以传送到任何恰好有2名选手的地盘", "SRC-07-R33"),
 SCOOCHER("蹭蹭狗", "任何选手发动能力时，我前进1格", "SRC-07-R34"),
 STICKLER("死脑筋", "对手必须移动与终点距离恰好相同的步数才可以冲线，否则不能移动", "SRC-07-R35"),
 TWIN("双胞胎", "比赛开始时，从之前所有比赛获胜的选手中，选择1名变成TA", "SRC-07-R36");
 public final String displayName, description, sourceRef;
 Role(String name,String description,String source) {this.displayName=name;this.description=description;this.sourceRef=source;}
 public static final Set<Role> PASSIVE=Set.of(BLIMP,COACH,COPYCAT,GUNK,HUGE_BABY,HARE,MASTERMIND,LEAPTOAD,STICKLER);
 public static final Set<Role> PROTECTED=Set.of(SCOOCHER,ROMANTIC,SUCKERFISH);
 public String nature() {return PASSIVE.contains(this)?"P":Set.of(DICEMONGER,GENIUS,MAGICIAN,PARTY_ANIMAL).contains(this)?"M":"A";}
}
