package com.sports.platform;

import com.sports.domain.RuleException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.sql.Timestamp;
import static com.sports.domain.RuleException.require;
import static com.sports.platform.Accounts.str;

@Service
public class PlatformService {
    private final com.sports.game.SpeechSettings speech;
    private final JdbcTemplate db;private final TransactionTemplate tx;private final Accounts accounts;private final Json json;private final SeedVault vault;private final Map<String,GameModule> modules=new LinkedHashMap<>();
    private static final Set<String> READS=Set.of("SYNC","ROOM_LIST","USER_LIST","CATALOG","EVENTS","COMMAND_STATUS","ADMIN_AUDIT","GAME_HISTORY","REPLAY_VERIFY","GAME_DIAGNOSTICS","SPEECH_GET","ROLE_GET","REPLAY_FRAMES","ROOM_POLICY","REGISTRATION_CODES");
    public PlatformService(JdbcTemplate db,TransactionTemplate tx,Accounts accounts,Json json,SeedVault vault,List<GameModule> games,com.sports.game.SpeechSettings speech){this.speech=speech;this.db=db;this.tx=tx;this.accounts=accounts;this.json=json;this.vault=vault;games.forEach(g->modules.put(g.type(),g));}
    public Object handle(String user,String commandId,String type,Map<String,Object> p,Long expected){
        if(READS.contains(type))return read(user,type,p);
        require(commandId!=null&&commandId.matches("[A-Za-z0-9_:.\\-]{8,100}"),"VALIDATION","需要有效 commandId");
        try{return tx.execute(t->{
            if(!type.equals("GAME"))accounts.mutex();
            String roomId=Objects.toString(accounts.user(user).get("current_room"),"");
            if(type.equals("GAME")){require(!roomId.isEmpty(),"NOT_ROOM_MEMBER","请先加入房间");lockRoom(roomId);require(roomId.equals(db.queryForObject("SELECT current_room FROM app_user WHERE id=? FOR UPDATE",String.class,user)),"NOT_ROOM_MEMBER","你已切换或退出房间");requireMember(user,roomId);}

            Map<String,Object> request=new LinkedHashMap<>();request.put("type",type);request.put("params",p);request.put("expectedVersion",expected);
            String hash=json.hash(request);
            List<Map<String,Object>> receipts=db.queryForList("SELECT * FROM command_receipt WHERE requester=? AND command_id=?",user,commandId);
            if(!receipts.isEmpty()){require(hash.equals(receipts.getFirst().get("request_hash")),"IDEMPOTENCY_KEY_REUSED","同一 commandId 不能更改参数");return json.read((String)receipts.getFirst().get("result_json"),Object.class);}
            Object result;String gameId=null;
            switch(type){
                case "ADMIN_REGISTRATION_POLICY" -> {result=accounts.saveRegistrationPolicy(user,p);audit(user,type,"REGISTRATION",p);}
                case "REGISTRATION_CODES_GENERATE" -> {result=accounts.generateRegistrationCodes(user,p);audit(user,type,str(map(result),"batchId"),Map.of("count",p.get("count")));}
                case "ADMIN_ROOM_POLICY" -> {
                    accounts.requireAdmin(user);Map<String,Object> policy=roomPolicy();
                    require(p.get("idleMinutes") instanceof Number,"VALIDATION","请输入整数分钟");double input=((Number)p.get("idleMinutes")).doubleValue();require(input>=1&&input<=10080&&input==Math.rint(input),"VALIDATION","超时时间为 1～10080 整数分钟");
                    require(p.containsKey("version")&&number(p.get("version"))==number(policy.get("version")),"VERSION_CONFLICT","房间配置已变化，请重新加载");
                    db.update("UPDATE room_policy SET idle_minutes=?,version=version+1 WHERE id=1",(int)input);
                    int closed=expireWaitingRooms();audit(user,type,"ALL",Map.of("idleMinutes",(int)input,"closed",closed));notifyRoom(null);result=Map.of("policy",roomPolicy(),"closed",closed);
                }
                case "ADMIN_ROOMS_CLOSE_ALL" -> {
                    accounts.requireAdmin(user);require(Boolean.TRUE.equals(p.get("confirmAll")),"CONFIRM_REQUIRED","请确认解散全部房间");int closed=0;
                    for(String id:db.queryForList("SELECT id FROM room WHERE status<>'CLOSED' ORDER BY id",String.class))if(closeRoom(id,user,"管理员解散全部房间"))closed++;
                    result=Map.of("closed",closed);audit(user,type,"ALL",Map.of("closed",closed));notifyRoom(null);
                }
                case "ROLE_SAVE" -> {accounts.requireAdmin(user);result=speech.saveRoles(p);audit(user,type,"SPORTS_MEET",Map.of("version",map(result).get("version")));notifyRoom(null);}
                case "SPEECH_SAVE" -> {accounts.requireAdmin(user);result=speech.save(p);audit(user,type,"SPORTS_MEET",Map.of("version",map(result).get("version")));notifyRoom(null);}
                case "USER_UPDATE" -> {String target=str(p,"userId");if(target.isEmpty())target=user;accounts.update(user,target,p);notifyRoom(null);result=Map.of("updated",true);}
                case "USER_CREATE" -> {accounts.requireAdmin(user);String id=accounts.create(str(p,"username"),str(p,"password"),str(p,"nickname"),p.containsKey("role")?str(p,"role"):"USER");audit(user,type,id,Map.of());result=Map.of("userId",id);}
                case "ROOM_CREATE" -> {require(roomId.isEmpty(),"ALREADY_IN_ROOM","请先退出当前房间");result=createRoom(user,p);}
                case "ROOM_JOIN" -> {result=joinRoom(user,p,roomId);}
                case "ROOM_READY","ROOM_LEAVE","ROOM_KICK","ROOM_START","ROOM_LOBBY","ROOM_ABORT","ROOM_CONFIG" -> {
                    String targetRoom=str(p,"roomId");if(targetRoom.isEmpty())targetRoom=roomId;
                    require(!targetRoom.isEmpty(),"NOT_ROOM_MEMBER","请先加入房间");Map<String,Object> room=lockRoom(targetRoom);
                    boolean admin=accounts.admin(user);requireMemberOrAdmin(user,targetRoom,admin);
                    require(expected!=null&&expected==number(room.get("version")),"VERSION_CONFLICT","房间已变化，请同步后重试");
                    boolean owner=room.get("owner_id").equals(user)||admin;String status=str(room,"status");
                    switch(type){
                        case "ROOM_READY" -> {require(status.equals("LOBBY"),"ILLEGAL_PHASE","对局中不能修改准备状态");requireMember(user,targetRoom);db.update("UPDATE room_member SET ready=? WHERE room_id=? AND user_id=? AND active=TRUE",Boolean.TRUE.equals(p.get("ready")),targetRoom,user);}
                        case "ROOM_CONFIG" -> {require(owner,"FORBIDDEN","只有房主可以配置房间");require(status.equals("LOBBY"),"ILLEGAL_PHASE","只能在大厅配置");int seconds=(int)number(p.getOrDefault("decisionSeconds",0));require(seconds==0||(seconds>=15&&seconds<=300),"VALIDATION","选择时限为关闭或 15～300 秒");db.update("UPDATE room SET decision_seconds=? WHERE id=?",seconds,targetRoom);db.update("UPDATE room_member SET ready=FALSE WHERE room_id=?",targetRoom);}
                        case "ROOM_LEAVE" -> {requireMember(user,targetRoom);if(status.equals("PLAYING")){require(Boolean.TRUE.equals(p.get("confirmAbort")),"GAME_IN_PROGRESS","退出会终止当前对局，请明确确认");abortRoomGame(room,targetRoom,user,"玩家主动退出房间");}leave(user,targetRoom);}
                        case "ROOM_KICK" -> {require(owner,"FORBIDDEN","只有房主或超级管理员可以踢人");if(status.equals("PLAYING")){require(Boolean.TRUE.equals(p.get("confirmAbort")),"GAME_IN_PROGRESS","移除成员会终止当前对局，请明确确认");abortRoomGame(room,targetRoom,user,"房主移除成员");}String target=str(p,"userId");require(!target.equals(room.get("owner_id")),"ILLEGAL_TARGET","不能踢出房主");requireMember(target,targetRoom);leave(target,targetRoom);}
                        case "ROOM_START" -> {
                            require(owner,"FORBIDDEN","只有房主可以开始游戏");require(status.equals("LOBBY"),"ILLEGAL_PHASE","房间不是准备阶段");require(!waitingExpired(room),"ROOM_UNAVAILABLE","房间等待超时，请创建新房间");
                            List<Map<String,Object>> members=members(targetRoom);require(members.size()>=number(module(str(room,"game_type")).catalog().get("minPlayers"))&&members.size()<=number(module(str(room,"game_type")).catalog().get("maxPlayers")),"PLAYER_COUNT","房间人数不符合游戏要求");
                            require(members.stream().allMatch(m->bool(m.get("ready"))),"NOT_ALL_READY","所有玩家（包括房主）准备后才能开始");
                            require(members.stream().allMatch(m->bool(m.get("enabled"))),"USER_DISABLED","有成员账号被停用，请先处理");
                            GameModule module=module(str(room,"game_type"));gameId=UUID.randomUUID().toString();byte[] seed=vault.create();
                            String snapshot=module.create(gameId,members.stream().map(m->str(m,"memberId")).toList(),seed);
                            Map<String,Object> meta=module.metadata(snapshot);
                            db.update("INSERT INTO game_instance(id,room_id,game_type,phase,snapshot,state_hash,seed_cipher,rules_hash,track_hash,engine_version) VALUES(?,?,?,?,?,?,?,?,?,?)",gameId,targetRoom,module.type(),meta.get("phase"),snapshot,json.hash(json.read(snapshot,Object.class)),vault.encrypt(seed),meta.get("rulesHash"),meta.get("trackHash"),meta.get("engineVersion"));
                            db.update("UPDATE room SET status='PLAYING',active_game=?,waiting_since=NULL WHERE id=?",gameId,targetRoom);persist(gameId,snapshot,module,"CREATE","SYSTEM",Map.of());
                        }
                        case "ROOM_ABORT" -> {require(owner,"FORBIDDEN","只有房主或超级管理员可以终止本局");require(status.equals("PLAYING"),"ILLEGAL_PHASE","没有正在进行的对局");db.update("UPDATE room SET status='LOBBY',active_game=NULL,waiting_since=CURRENT_TIMESTAMP(6) WHERE id=?",targetRoom);db.update("UPDATE game_instance SET needs_resume=FALSE,lifecycle=CASE WHEN lifecycle='COMPLETED' THEN lifecycle ELSE 'ABORTED' END WHERE id=?",room.get("active_game"));db.update("UPDATE game_decision SET status='CANCELLED' WHERE game_id=? AND status='OPEN'",room.get("active_game"));db.update("UPDATE room_member SET ready=FALSE WHERE room_id=?",targetRoom);audit(user,type,targetRoom,Map.of("reason",str(p,"reason")));}
                        case "ROOM_LOBBY" -> {require(owner,"FORBIDDEN","只有房主可以返回大厅");require(status.equals("PLAYING"),"ILLEGAL_PHASE","当前已在大厅");Map<String,Object> game=game(str(room,"active_game"));require(str(game,"phase").equals("MATCH_RESULT"),"GAME_IN_PROGRESS","四轮游戏结束后才能返回大厅");db.update("UPDATE room SET status='LOBBY',active_game=NULL,waiting_since=CURRENT_TIMESTAMP(6) WHERE id=?",targetRoom);db.update("UPDATE room_member SET ready=FALSE WHERE room_id=?",targetRoom);}
                    }
                    db.update("UPDATE room SET version=version+1 WHERE id=?",targetRoom);notifyRoom(targetRoom);result=Map.of("roomId",targetRoom);
                }
                case "GAME" -> {
                    Map<String,Object> room=room(roomId);gameId=str(room,"active_game");require(!gameId.isEmpty()&&str(room,"status").equals("PLAYING"),"NO_GAME","当前没有游戏");
                    Map<String,Object> game=game(gameId);require(expected!=null&&expected==number(game.get("version")),"VERSION_CONFLICT","对局已更新，请按最新状态操作");
                    String cmd=str(p,"command");Map<String,Object> args=map(p.get("args"));validateGameArgs(cmd,args);
                    GameModule module=module(str(game,"game_type"));String member=memberId(user,roomId);
                    String after=executeEngine(module,str(game,"snapshot"),member,cmd,args,vault.decrypt(str(game,"seed_cipher")));
                    persist(gameId,after,module,cmd,member,args);notifyRoom(roomId);result=Map.of("gameId",gameId,"version",module.metadata(after).get("version"));
                }
                case "ADMIN_ROOM_CLOSE" -> {
                    accounts.requireAdmin(user);String rid=str(p,"roomId");result=Map.of("closed",closeRoom(rid,user,"管理员解散房间"));
                }
                case "ADMIN_RESUME" -> {
                    accounts.requireAdmin(user);gameId=str(p,"gameId");Map<String,Object> game=game(gameId);String rid=str(game,"room_id");lockRoom(rid);game=game(gameId);require(gameId.equals(room(rid).get("active_game")),"NO_GAME","已结束或已终止的游戏不能恢复");GameModule module=module(str(game,"game_type"));String after=module.execute(str(game,"snapshot"),"SYSTEM","RESUME",Map.of(),vault.decrypt(str(game,"seed_cipher")));persist(gameId,after,module,"RESUME","SYSTEM",Map.of());notifyRoom(rid);audit(user,type,gameId,Map.of("reason",str(p,"reason")));result=Map.of("resumed",true);
                }
                default -> throw new RuleException("UNKNOWN_COMMAND","未知命令类型");
            }
            // Credentials are never persisted in command logs; hashed request still protects idempotency.
            Map<String,Object> safeRequest=type.startsWith("USER_")?Map.of("type",type,"fields",p.keySet()):request;
            db.update("INSERT INTO command_receipt(requester,command_id,request_hash,command_type,game_id,request_json,result_json) VALUES(?,?,?,?,?,?,?)",user,commandId,hash,type,gameId,json.write(safeRequest),json.write(result));return result;
        });}catch(EngineFault fault){
            tx.executeWithoutResult(t->{String rid=Objects.toString(accounts.user(user).get("current_room"),"");if(rid.isEmpty())return;Map<String,Object> room=lockRoom(rid);String gid=str(room,"active_game");if(gid.isEmpty())return;Map<String,Object> g=game(gid);if(expected==null||number(g.get("version"))!=expected)return;GameModule module=module(str(g,"game_type"));String reason="ENGINE_FAULT/"+fault.getCause().getClass().getSimpleName();String paused=module.execute(str(g,"snapshot"),"SYSTEM","PAUSE",Map.of("reason",reason),vault.decrypt(str(g,"seed_cipher")));persist(gid,paused,module,"PAUSE","SYSTEM",Map.of("reason",reason));notifyRoom(rid);});
            throw new RuleException("ENGINE_PAUSED","引擎异常，原事务已回滚并保存故障现场，请联系管理员查看诊断");
        }
    }
    private static class EngineFault extends RuntimeException {EngineFault(Throwable cause){super(cause);}}
    private String executeEngine(GameModule module,String snapshot,String actor,String command,Map<String,Object> params,byte[] seed){try{return module.execute(snapshot,actor,command,params,seed);}catch(RuleException e){throw e;}catch(RuntimeException e){throw new EngineFault(e);}}
    public Object read(String user,String type,Map<String,Object> p){return tx.execute(t->{
        switch(type){
            case "SYNC": return sync(user);
            case "SPEECH_GET": accounts.requireAdmin(user);accounts.mutex();return speech.read();
            case "ROLE_GET": accounts.requireAdmin(user);accounts.mutex();return speech.catalog();
            case "ROOM_POLICY": return roomPolicy();
            case "REGISTRATION_CODES": return accounts.registrationCodes(user,p);
            case "REPLAY_FRAMES": {
                String gid=str(p,"gameId");Map<String,Object> g=authorizeGameRead(user,gid);String member=historicalMember(user,str(g,"room_id"));long after=number(p.getOrDefault("afterVersion",-1));
                var rows=db.queryForList("SELECT version,snapshot FROM game_checkpoint WHERE game_id=? AND version>? ORDER BY version LIMIT 50",gid,after);
                GameModule module=module(str(g,"game_type"));List<Object> frames=new ArrayList<>();
                for(var row:rows)frames.add(present(module.view(str(row,"snapshot"),member),str(g,"room_id")));
                long through=rows.isEmpty()?after:number(rows.getLast().get("version"));
                return Map.of("frames",frames,"throughVersion",through,"hasMore",through<number(g.get("version")));
            }
            case "CATALOG": {accounts.mutex();String rid=str(accounts.user(user),"current_room");Object roles=rid.isEmpty()?speech.roles():speech.forRoom(rid).get("roles");return modules.values().stream().map(m->{var c=new LinkedHashMap<String,Object>(m.catalog());c.put("roles",roles);return c;}).toList();}
            case "ROOM_LIST": return rooms();
            case "USER_LIST": accounts.requireAdmin(user);return accounts.users();
            case "ADMIN_AUDIT": accounts.requireAdmin(user);return db.queryForList("SELECT * FROM admin_audit ORDER BY id DESC LIMIT 200");
            case "COMMAND_STATUS": {List<Map<String,Object>> rows=db.queryForList("SELECT result_json FROM command_receipt WHERE requester=? AND command_id=?",user,str(p,"commandId"));return rows.isEmpty()?Map.of("found",false):Map.of("found",true,"result",json.read(str(rows.getFirst(),"result_json"),Object.class));}
            case "GAME_HISTORY": {
                if(accounts.admin(user))return db.queryForList("SELECT id,room_id,phase,lifecycle,version,updated_at FROM game_instance ORDER BY updated_at DESC LIMIT 40");
                return db.queryForList("SELECT DISTINCT g.id,g.room_id,g.phase,g.lifecycle,g.version,g.updated_at FROM game_instance g JOIN room_member m ON g.room_id=m.room_id WHERE m.user_id=? ORDER BY g.updated_at DESC LIMIT 40",user);
            }
            case "EVENTS": {
                String gid=str(p,"gameId");Map<String,Object> g=authorizeGameRead(user,gid);String member=historicalMember(user,str(g,"room_id"));long cursor=number(p.getOrDefault("afterSeq",0));
                List<Map<String,Object>> rows=db.queryForList("SELECT seq,visibility,event_json FROM game_event WHERE game_id=? AND seq>? ORDER BY seq LIMIT 250",gid,cursor);
                long through=rows.isEmpty()?number(g.get("seq")):number(rows.getLast().get("seq"));
                return Map.of("events",rows.stream().filter(e->str(e,"visibility").equals("PUBLIC")||str(e,"visibility").equals(member)).map(e->json.read(str(e,"event_json"),Object.class)).toList(),"throughSeq",through,"hasMore",through<number(g.get("seq")));
            }
            case "GAME_DIAGNOSTICS": {
                accounts.requireAdmin(user);Map<String,Object> g=game(str(p,"gameId"));Map<String,Object> raw=json.map(str(g,"snapshot"));raw.remove("deck");raw.remove("draws");return Map.of("snapshot",raw,"stateHash",g.get("state_hash"),"outboxPending",db.queryForObject("SELECT COUNT(*) FROM outbox WHERE status='READY'",Integer.class));
            }
            case "REPLAY_VERIFY": return replay(user,str(p,"gameId"));
            default: throw new RuleException("UNKNOWN_COMMAND","未知查询");
        }
    });}
    public byte[] debugExport(String user,String gid){return tx.execute(t->{
        accounts.requireAdmin(user);
        Map<String,Object> initial=authorizeGameRead(user,gid);String rid=str(initial,"room_id");Map<String,Object> room=lockRoom(rid);Map<String,Object> g=game(gid);
        var game=new LinkedHashMap<String,Object>(g);game.remove("seed_cipher");
        var roomInfo=new LinkedHashMap<String,Object>();for(String key:List.of("id","name","owner_id","game_type","status","presentation_json"))roomInfo.put(key,room.get(key));
        var players=(List<?>)json.map(str(g,"snapshot")).getOrDefault("players",List.of());
        var members=db.queryForList("SELECT m.id AS member_id,m.user_id,m.seat,u.nickname FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? ORDER BY m.seat,m.id",rid).stream().filter(m->players.contains(str(m,"member_id"))).toList();
        Map<String,Object> bundle=new LinkedHashMap<>();bundle.put("format","sports-meet-debug");bundle.put("formatVersion",1);bundle.put("exportedAt",java.time.Instant.now().toString());bundle.put("game",game);bundle.put("room",roomInfo);bundle.put("members",members);
        bundle.put("notes",List.of("完整内部状态仅用于诊断，可能包含选秀牌堆及私密决策", "不包含账号凭证、服务器密钥或seed_cipher；随机结果可用于排查，但不提供原始随机种子", "JSON数据库列保留原始JSON字符串；房间名称和成员昵称为导出时的资料"));
        bundle.put("events",db.queryForList("SELECT * FROM game_event WHERE game_id=? ORDER BY seq",gid));
        bundle.put("checkpoints",db.queryForList("SELECT * FROM game_checkpoint WHERE game_id=? ORDER BY version",gid));
        bundle.put("randomDraws",db.queryForList("SELECT * FROM game_random_draw WHERE game_id=? ORDER BY cursor_before",gid));
        bundle.put("decisions",db.queryForList("SELECT * FROM game_decision WHERE game_id=? ORDER BY id",gid));
        bundle.put("commands",db.queryForList("SELECT * FROM command_receipt WHERE game_id=? AND command_type IN ('GAME','ROOM_START','ADMIN_RESUME') ORDER BY created_at,command_id",gid));
        try{var bytes=new java.io.ByteArrayOutputStream();try(var gzip=new java.util.zip.GZIPOutputStream(bytes)){gzip.write(json.write(bundle).getBytes(java.nio.charset.StandardCharsets.UTF_8));}return bytes.toByteArray();}catch(java.io.IOException e){throw new IllegalStateException(e);}
    });}
    private Object createRoom(String user,Map<String,Object> p){
        String name=str(p,"name").trim();require(!name.isEmpty()&&name.length()<=64,"VALIDATION","房间名称为 1～64 个字符");String type=p.containsKey("gameType")?str(p,"gameType"):"SPORTS_MEET";module(type);
        String id=UUID.randomUUID().toString(),code;do{code=UUID.randomUUID().toString().substring(0,6).toUpperCase(Locale.ROOT);}while(db.queryForObject("SELECT COUNT(*) FROM room WHERE code=?",Integer.class,code)>0);
        db.update("INSERT INTO room(id,code,name,owner_id,game_type,presentation_json) VALUES(?,?,?,?,?,?)",id,code,name,user,type,json.write(speech.snapshot()));addMember(user,id);notifyRoom(null);return Map.of("roomId",id,"code",code);
    }
    private Object joinRoom(String user,Map<String,Object> p,String current){
        String code=str(p,"code").trim().toUpperCase(Locale.ROOT);List<Map<String,Object>> rows=db.queryForList("SELECT * FROM room WHERE code=?",code);require(!rows.isEmpty(),"NOT_FOUND","房间不存在");String id=str(rows.getFirst(),"id");
        
        Map<String,Object> room=lockRoom(id);if(current.equals(id))return Map.of("roomId",id);
        require(str(room,"status").equals("LOBBY"),"ROOM_UNAVAILABLE","房间正在游戏或已关闭");require(members(id).size()<number(module(str(room,"game_type")).catalog().get("maxPlayers")),"ROOM_FULL","房间已满");
        require(!waitingExpired(room),"ROOM_UNAVAILABLE","房间等待超时，已不可加入");
        if(!current.isEmpty()){
            Map<String,Object> previous=lockRoom(current);
            if(str(previous,"status").equals("PLAYING"))abortRoomGame(previous,current,user,"玩家切换房间");
            leave(user,current);db.update("UPDATE room SET version=version+1 WHERE id=?",current);
        }
        addMember(user,id);db.update("UPDATE room SET version=version+1 WHERE id=?",id);notifyRoom(null);return Map.of("roomId",id);
    }
    private void addMember(String user,String room){
        int seat=db.queryForObject("SELECT COALESCE(MAX(seat),0)+1 FROM room_member WHERE room_id=?",Integer.class,room);
        db.update("INSERT INTO room_member(id,room_id,user_id,seat) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE active=TRUE,ready=FALSE,seat=VALUES(seat),joined_at=CURRENT_TIMESTAMP(6)",UUID.randomUUID().toString(),room,user,seat);
        db.update("UPDATE app_user SET current_room=?,last_room=? WHERE id=?",room,room,user);
    }
    private void abortRoomGame(Map<String,Object> room,String rid,String actor,String reason){
        db.update("UPDATE room SET status='LOBBY',active_game=NULL,waiting_since=CURRENT_TIMESTAMP(6) WHERE id=?",rid);db.update("UPDATE game_instance SET needs_resume=FALSE,lifecycle=CASE WHEN lifecycle='COMPLETED' THEN lifecycle ELSE 'ABORTED' END WHERE id=?",room.get("active_game"));db.update("UPDATE game_decision SET status='CANCELLED' WHERE game_id=? AND status='OPEN'",room.get("active_game"));db.update("UPDATE room_member SET ready=FALSE WHERE room_id=?",rid);audit(actor,"GAME_ABORTED_BY_MEMBERSHIP",rid,Map.of("reason",reason));
    }
    private void leave(String user,String rid){
        db.update("UPDATE room_member SET active=FALSE,ready=FALSE WHERE room_id=? AND user_id=?",rid,user);db.update("UPDATE app_user SET current_room=NULL,last_room=? WHERE id=?",rid,user);
        List<Map<String,Object>> members=members(rid);if(members.isEmpty())closeRoom(rid,user,"最后一名成员退出，空房自动解散");else if(room(rid).get("owner_id").equals(user))db.update("UPDATE room SET owner_id=? WHERE id=?",members.getFirst().get("userId"),rid);notifyRoom(null);
    }
    public Map<String,Object> sync(String user){
        accounts.mutex(); // Membership changes and SYNC must observe the same committed room.
        Map<String,Object> u=accounts.user(user);Map<String,Object> result=new LinkedHashMap<>();result.put("user",accounts.publicUser(u));var presentation=speech.snapshot();result.put("presentation",presentation);result.put("speech",presentation.get("speech"));result.put("roomPolicy",roomPolicy());result.put("room",null);result.put("game",null);result.put("lastRoom",null);
        String last=str(u,"last_room");if(!last.isEmpty()){List<Map<String,Object>> rows=db.queryForList("SELECT id,code,name,status FROM room WHERE id=?",last);if(!rows.isEmpty())result.put("lastRoom",rows.getFirst());}
        String rid=str(u,"current_room");if(!rid.isEmpty()){
            Map<String,Object> room=lockRoom(rid);requireMember(user,rid);presentation=speech.forRoom(rid);result.put("presentation",presentation);result.put("speech",presentation.get("speech"));Map<String,Object> view=new LinkedHashMap<>(room);view.remove("presentation_json");view.put("members",members(rid));view.put("myMemberId",memberId(user,rid));result.put("room",view);
            String gid=str(room,"active_game");if(!gid.isEmpty()){Map<String,Object> game=game(gid);result.put("game",present(module(str(game,"game_type")).view(str(game,"snapshot"),memberId(user,rid)),rid));}
        }return result;
    }
    private Map<String,Object> present(Object value,String rid){var out=new LinkedHashMap<String,Object>(map(value));out.put("presentation",speech.forRoom(rid));return out;}
    public List<Map<String,Object>> rooms(){return db.queryForList("SELECT r.id,r.code,r.name,r.owner_id,r.status,r.game_type,r.version,r.waiting_since,COUNT(m.id) member_count FROM room r LEFT JOIN room_member m ON r.id=m.room_id AND m.active=TRUE WHERE r.status<>'CLOSED' GROUP BY r.id ORDER BY r.created_at DESC LIMIT 100");}
    public List<Map<String,Object>> members(String room){return db.queryForList("SELECT m.id memberId,m.user_id userId,m.seat,m.ready,u.username,u.nickname,u.avatar,u.enabled FROM room_member m JOIN app_user u ON u.id=m.user_id WHERE m.room_id=? AND m.active=TRUE ORDER BY m.seat",room);}
    private String memberId(String user,String rid){requireMember(user,rid);return db.queryForObject("SELECT id FROM room_member WHERE room_id=? AND user_id=? AND active=TRUE",String.class,rid,user);}
    private String historicalMember(String user,String rid){List<String> rows=db.queryForList("SELECT id FROM room_member WHERE room_id=? AND user_id=?",String.class,rid,user);return rows.isEmpty()?"":rows.getFirst();}
    private void requireMember(String user,String rid){require(db.queryForObject("SELECT COUNT(*) FROM room_member WHERE room_id=? AND user_id=? AND active=TRUE",Integer.class,rid,user)>0,"NOT_ROOM_MEMBER","你已不在此房间");}
    private void requireMemberOrAdmin(String user,String rid,boolean admin){if(!admin)requireMember(user,rid);}
    private Map<String,Object> authorizeGameRead(String user,String gid){Map<String,Object> g=game(gid);require(!historicalMember(user,str(g,"room_id")).isEmpty()||accounts.admin(user),"FORBIDDEN","无权查看此游戏");return g;}
    private Map<String,Object> room(String id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM room WHERE id=?",id);require(!rows.isEmpty(),"NOT_FOUND","房间不存在");return rows.getFirst();}
    private Map<String,Object> lockRoom(String id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM room WHERE id=? FOR UPDATE",id);require(!rows.isEmpty(),"NOT_FOUND","房间不存在");return rows.getFirst();}
    private Map<String,Object> game(String id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM game_instance WHERE id=?",id);require(!rows.isEmpty(),"NOT_FOUND","对局不存在");return rows.getFirst();}
    private GameModule module(String type){GameModule m=modules.get(type);require(m!=null,"GAME_NOT_INSTALLED","游戏模块尚未安装");return m;}
    private void persist(String gid,String snapshot,GameModule module,String command,String actor,Map<String,Object> payload){
        Map<String,Object> meta=json.map(json.write(module.metadata(snapshot)));long version=number(meta.get("version"));String hash=json.hash(json.read(snapshot,Object.class));
        int changed=db.update("UPDATE game_instance SET snapshot=?,state_hash=?,version=?,seq=?,phase=?,needs_resume=? WHERE id=? AND version=?",snapshot,hash,version,meta.get("seq"),meta.get("phase"),meta.get("yielded"),gid,version==0?0:version-1);
        require(changed==1,"VERSION_CONFLICT","写入版本冲突");
        if("MATCH_RESULT".equals(meta.get("phase"))){db.update("UPDATE game_instance SET lifecycle='COMPLETED' WHERE id=?",gid);db.update("UPDATE room SET waiting_since=COALESCE(waiting_since,CURRENT_TIMESTAMP(6)) WHERE active_game=?",gid);}
        db.update("INSERT INTO game_checkpoint(game_id,version,snapshot,state_hash,command_type,actor,payload) VALUES(?,?,?,?,?,?,?)",gid,version,snapshot,hash,command,actor,json.write(payload));
        for(Object item:(List<?>)meta.get("events")){Map<String,Object> e=map(item);db.update("INSERT INTO game_event(game_id,seq,version,visibility,event_json) VALUES(?,?,?,?,?)",gid,e.get("seq"),version,e.get("visibility"),json.write(e));}
        for(Object item:(List<?>)meta.get("draws")){Map<String,Object> d=map(item);db.update("INSERT INTO game_random_draw(game_id,cursor_before,cursor_after,version,purpose,bound_value,result_value) VALUES(?,?,?,?,?,?,?)",gid,d.get("cursorBefore"),d.get("cursorAfter"),version,d.get("purpose"),d.get("bound"),d.get("value"));}
        Map<String,Object> decision=map(meta.get("decision"));String did=decision.isEmpty()?"":gid+":"+decision.get("id");
        db.update("UPDATE game_decision SET status='RESOLVED' WHERE game_id=? AND status='OPEN' AND id<>?",gid,did);
        if(!decision.isEmpty()){
            int seconds=db.queryForObject("SELECT r.decision_seconds FROM room r JOIN game_instance g ON r.id=g.room_id WHERE g.id=?",Integer.class,gid);
            Timestamp deadline=seconds==0?null:new Timestamp(System.currentTimeMillis()+seconds*1000L);
            db.update("INSERT IGNORE INTO game_decision(id,game_id,controller_id,actor_id,status,deadline,decision_json) VALUES(?,?,?,?,'OPEN',?,?)",did,gid,decision.get("player"),decision.get("actor"),deadline,json.write(decision));
        }
    }
    public Map<String,Object> roomPolicy(){return db.queryForMap("SELECT idle_minutes idleMinutes,version FROM room_policy WHERE id=1");}
    private boolean waitingExpired(Map<String,Object> room){
        return db.queryForObject("SELECT COUNT(*) FROM room JOIN room_policy p ON p.id=1 WHERE room.id=? AND waiting_since<=TIMESTAMPADD(MINUTE,-p.idle_minutes,CURRENT_TIMESTAMP(6))",Integer.class,room.get("id"))>0;
    }
    private boolean closeRoom(String rid,String actor,String reason){
        Map<String,Object> room=lockRoom(rid);if(str(room,"status").equals("CLOSED"))return false;String active=str(room,"active_game");
        if(!active.isEmpty()){
            db.update("UPDATE game_instance SET needs_resume=FALSE,lifecycle=CASE WHEN lifecycle='COMPLETED' THEN lifecycle ELSE 'ABORTED' END WHERE id=?",active);
            db.update("UPDATE game_decision SET status='CANCELLED' WHERE game_id=? AND status='OPEN'",active);
        }
        db.update("UPDATE app_user SET last_room=?,current_room=NULL WHERE current_room=?",rid,rid);
        db.update("UPDATE room_member SET active=FALSE,ready=FALSE WHERE room_id=?",rid);
        db.update("UPDATE room SET status='CLOSED',active_game=NULL,waiting_since=NULL,version=version+1 WHERE id=?",rid);
        audit(actor,"ROOM_DISSOLVED",rid,Map.of("reason",reason));notifyRoom(null);return true;
    }
    private int expireWaitingRooms(){
        int closed=0;
        for(String rid:db.queryForList("SELECT r.id FROM room r JOIN room_policy p ON p.id=1 WHERE r.status<>'CLOSED' AND r.waiting_since<=TIMESTAMPADD(MINUTE,-p.idle_minutes,CURRENT_TIMESTAMP(6)) ORDER BY r.id",String.class)){
            Map<String,Object> room=lockRoom(rid);if(waitingExpired(room)&&closeRoom(rid,"SYSTEM","等待开局超时自动解散"))closed++;
        }return closed;
    }
    public void expireRooms(){tx.executeWithoutResult(t->{accounts.mutex();expireWaitingRooms();});}
    public void background(){
        List<Map<String,Object>> candidates=db.queryForList("SELECT g.id FROM game_instance g JOIN room r ON r.active_game=g.id WHERE r.status='PLAYING' AND (g.needs_resume=TRUE OR EXISTS(SELECT 1 FROM game_decision d WHERE d.game_id=g.id AND d.status='OPEN' AND d.deadline<=CURRENT_TIMESTAMP(6))) LIMIT 20");
        for(var candidate:candidates){try{tx.executeWithoutResult(t->{String gid=str(candidate,"id");Map<String,Object> g=game(gid);String rid=str(g,"room_id");Map<String,Object> room=lockRoom(rid);if(!gid.equals(room.get("active_game")))return;g=game(gid);GameModule module=module(str(g,"game_type"));String command;Map<String,Object> p=Map.of();
            if(bool(g.get("needs_resume")))command="CONTINUE";
            else {List<Map<String,Object>> due=db.queryForList("SELECT * FROM game_decision WHERE game_id=? AND status='OPEN' AND deadline<=CURRENT_TIMESTAMP(6)",gid);if(due.isEmpty())return;Map<String,Object> d=json.map(str(due.getFirst(),"decision_json"));command="DECIDE";p=Map.of("decisionId",d.get("id"),"option",d.get("defaultOption"));}
            String after=module.execute(str(g,"snapshot"),"SYSTEM",command,p,vault.decrypt(str(g,"seed_cipher")));persist(gid,after,module,command,"SYSTEM",p);notifyRoom(rid);
        });}catch(Exception e){org.slf4j.LoggerFactory.getLogger(getClass()).error("Background game continuation failed: {}",candidate.get("id"),e);}}
    }
    private Object replay(String user,String gid){
        accounts.requireAdmin(user);Map<String,Object> g=game(gid);lockRoom(str(g,"room_id"));g=game(gid);GameModule module=module(str(g,"game_type"));byte[] seed=vault.decrypt(str(g,"seed_cipher"));
        List<Map<String,Object>> checkpoints=db.queryForList("SELECT * FROM game_checkpoint WHERE game_id=? ORDER BY version",gid);require(!checkpoints.isEmpty(),"NOT_FOUND","没有检查点");
        String initial=str(checkpoints.getFirst(),"snapshot");Map<String,Object> initialData=json.map(initial);List<String> players=((List<?>)initialData.get("players")).stream().map(Object::toString).toList();
        String state=module.recreate(initial,players,seed);require(json.hash(json.read(state,Object.class)).equals(checkpoints.getFirst().get("state_hash")),"REPLAY_MISMATCH","初始洗牌和检查点校验失败");
        for(int i=1;i<checkpoints.size();i++){var cp=checkpoints.get(i);state=module.execute(state,str(cp,"actor"),str(cp,"command_type"),json.map(str(cp,"payload")),seed);require(json.hash(json.read(state,Object.class)).equals(cp.get("state_hash")),"REPLAY_MISMATCH","重放不一致，版本 "+cp.get("version"));}
        return Map.of("verified",true,"checkpoints",checkpoints.size(),"version",g.get("version"),"stateHash",json.hash(json.read(state,Object.class)));
    }
    public void notifyRoom(String room){db.update("INSERT INTO outbox(room_id) VALUES(?)",room);}
    private void audit(String actor,String action,String target,Map<String,Object> detail){db.update("INSERT INTO admin_audit(actor,action,target,detail_json) VALUES(?,?,?,?)",actor,action,target,json.write(detail));}
    public static long number(Object n){return n instanceof Number x?x.longValue():Long.parseLong(Objects.toString(n,"0"));}
    public static boolean bool(Object b){return Boolean.TRUE.equals(b)||(b instanceof Number n&&n.intValue()==1);}
    public static Map<String,Object> map(Object value){return value instanceof Map<?,?> m?(Map<String,Object>)m:new LinkedHashMap<>();}
    private void validateGameArgs(String cmd,Map<String,Object> args){
        Set<String> keys=switch(cmd){case "PICK_DRAFT"->Set.of("card");case "SELECT_RACERS"->Set.of("cards");case "DECIDE"->Set.of("decisionId","option");case "NEXT_RACE"->Set.of();default->throw new RuleException("ILLEGAL_ACTION","客户端不允许此游戏命令");};
        require(keys.containsAll(args.keySet()),"ILLEGAL_FIELD","不能提交骰点、位置、分数或未声明参数");
    }
}
