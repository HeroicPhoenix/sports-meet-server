package com.sports.platform;
import com.sports.domain.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.jwt.secret=integration-test-only-jwt-secret-32-bytes-minimum",
 "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/sports_meet_it?createDatabaseIfNotExist=true&connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false",
 "app.seed-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","spring.task.scheduling.enabled=false","debug=false","logging.level.org.springframework=ERROR"})
class PersistenceTest {
 @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
 @Autowired PlatformService platform;@Autowired Accounts accounts;@Autowired JdbcTemplate db;@Autowired TransactionTemplate tx;@Autowired Json json;
 String a,b,rid,gid;Map<String,String> byMember;
 Object cmd(String user,String type,Map<String,Object> p,Long version){return platform.handle(user,UUID.randomUUID().toString(),type,p,version);}
 long roomVersion(){return db.queryForObject("SELECT version FROM room WHERE id=?",Long.class,rid);}
 State state(){return json.read(db.queryForObject("SELECT snapshot FROM game_instance WHERE id=?",String.class,gid),State.class);}
 @BeforeEach void setup(){
  String suffix=UUID.randomUUID().toString().substring(0,7);
  tx.executeWithoutResult(t->{accounts.mutex();a=accounts.create("it_"+suffix+"a","Testing123!","A","USER");b=accounts.create("it_"+suffix+"b","Testing123!","B","USER");});
  Map<String,Object> room=(Map<String,Object>)cmd(a,"ROOM_CREATE",Map.of("name","Integration "+suffix),null);rid=(String)room.get("roomId");cmd(b,"ROOM_JOIN",Map.of("code",room.get("code")),null);
  cmd(a,"ROOM_READY",Map.of("ready",true),roomVersion());cmd(b,"ROOM_READY",Map.of("ready",true),roomVersion());cmd(a,"ROOM_START",Map.of(),roomVersion());gid=db.queryForObject("SELECT active_game FROM room WHERE id=?",String.class,rid);
  byMember=new HashMap<>();for(var m:platform.members(rid))byMember.put((String)m.get("memberId"),(String)m.get("userId"));
 }
 @AfterEach void cleanup(){db.execute("DROP TRIGGER IF EXISTS qa_fail_event");try{cmd(a,"ROOM_ABORT",Map.of("reason","Integration test cleanup"),roomVersion());}catch(Exception ignored){}for(String u:List.of(a,b))try{cmd(u,"ROOM_LEAVE",Map.of(),roomVersion());}catch(Exception ignored){}}
 @Test void transactionRollsBackEveryGameTableAndRetriesSameId(){
  State before=state();String user=byMember.get(before.draftOrder.get(before.draftCursor));String id=UUID.randomUUID().toString();Map<String,Object> p=Map.of("command","PICK_DRAFT","args",Map.of("card",before.display.getFirst()));
  String hash=db.queryForObject("SELECT state_hash FROM game_instance WHERE id=?",String.class,gid);long events=db.queryForObject("SELECT COUNT(*) FROM game_event WHERE game_id=?",Long.class,gid),outbox=db.queryForObject("SELECT COUNT(*) FROM outbox",Long.class);
  db.execute("CREATE TRIGGER qa_fail_event BEFORE INSERT ON game_event FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='intentional integration failure'");
  assertThrows(Exception.class,()->platform.handle(user,id,"GAME",p,before.version));
  assertEquals(hash,db.queryForObject("SELECT state_hash FROM game_instance WHERE id=?",String.class,gid));assertEquals(events,db.queryForObject("SELECT COUNT(*) FROM game_event WHERE game_id=?",Long.class,gid));assertEquals(outbox,db.queryForObject("SELECT COUNT(*) FROM outbox",Long.class));assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM command_receipt WHERE command_id=?",Integer.class,id));assertEquals(before.version,state().version);assertEquals(before.rngCursor,state().rngCursor);
  db.execute("DROP TRIGGER qa_fail_event");platform.handle(user,id,"GAME",p,before.version);assertEquals(before.version+1,state().version);
 }
 @Test void wrongControllerAndForgedDiceCannotChangeState(){
  State before=state();String actor=byMember.get(before.draftOrder.getFirst()),other=actor.equals(a)?b:a;
  var wrong=assertThrows(RuleException.class,()->cmd(other,"GAME",Map.of("command","PICK_DRAFT","args",Map.of("card",before.display.getFirst())),before.version));assertEquals("NOT_CONTROLLER",wrong.code);
  var forged=assertThrows(RuleException.class,()->cmd(actor,"GAME",Map.of("command","PICK_DRAFT","args",Map.of("card",before.display.getFirst(),"die",6)),before.version));assertEquals("ILLEGAL_FIELD",forged.code);assertEquals(before.version,state().version);
 }
 @Test void uniqueRoomsAndLastAdmin(){
  assertThrows(RuleException.class,()->cmd(a,"ROOM_CREATE",Map.of("name","duplicate"),null));
  String admin=db.queryForObject("SELECT id FROM app_user WHERE username='admin'",String.class);
  var failure=assertThrows(RuleException.class,()->cmd(admin,"USER_UPDATE",Map.of("userId",admin,"enabled",false),null));assertEquals("LAST_ADMIN",failure.code);
 }
 @Test void memberCanLeaveRunningGameWithExplicitAbort(){
  var refusal=assertThrows(RuleException.class,()->cmd(b,"ROOM_LEAVE",Map.of(),roomVersion()));assertEquals("GAME_IN_PROGRESS",refusal.code);
  cmd(b,"ROOM_LEAVE",Map.of("confirmAbort",true),roomVersion());assertNull(accounts.user(b).get("current_room"));assertEquals("LOBBY",db.queryForObject("SELECT status FROM room WHERE id=?",String.class,rid));assertNotNull(state());assertEquals(1,platform.members(rid).size());
 }
 @Test void expiredDecisionIsConsumedOnce(){
  while(state().phase.equals("DRAFT")){State current=state();String actor=byMember.get(current.draftOrder.get(current.draftCursor));cmd(actor,"GAME",Map.of("command","PICK_DRAFT","args",Map.of("card",current.display.getFirst())),current.version);}
  for(String player:new ArrayList<>(state().players)){State current=state();cmd(byMember.get(player),"GAME",Map.of("command","SELECT_RACERS","args",Map.of("cards",current.hands.get(player).subList(0,2))),current.version);}
  State before=state();assertNotNull(before.decision);String id=gid+":"+before.decision.id;
  db.update("UPDATE game_decision SET deadline=DATE_SUB(CURRENT_TIMESTAMP(6),INTERVAL 1 SECOND) WHERE id=?",id);
  platform.background();platform.background();assertEquals(before.version+1,state().version);assertEquals("RESOLVED",db.queryForObject("SELECT status FROM game_decision WHERE id=?",String.class,id));
 }

 String extraUser(){return tx.execute(t->{accounts.mutex();String name="life_"+UUID.randomUUID().toString().substring(0,8);return accounts.create(name,"Testing123!",name,"USER");});}
 Map<String,Object> extraRoom(String user){return (Map<String,Object>)cmd(user,"ROOM_CREATE",Map.of("name","Lifecycle test"),null);}
 String admin(){return db.queryForObject("SELECT id FROM app_user WHERE username='admin'",String.class);}
 @Test void joinSwitchesAtomicallyAndInvalidDestinationKeepsMembership(){
  String c=extraUser();var target=extraRoom(c);String dest=(String)target.get("roomId");
  assertThrows(RuleException.class,()->cmd(a,"ROOM_JOIN",Map.of("code","NOTFOUND"),null));assertEquals(rid,accounts.user(a).get("current_room"));assertEquals("ACTIVE",db.queryForObject("SELECT lifecycle FROM game_instance WHERE id=?",String.class,gid));
  cmd(a,"ROOM_JOIN",Map.of("code",target.get("code")),null);
  assertEquals(dest,accounts.user(a).get("current_room"));assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM room_member WHERE user_id=? AND active=TRUE",Integer.class,a));assertEquals("ABORTED",db.queryForObject("SELECT lifecycle FROM game_instance WHERE id=?",String.class,gid));assertEquals(b,db.queryForObject("SELECT owner_id FROM room WHERE id=?",String.class,rid));
  cmd(b,"ROOM_JOIN",Map.of("code",target.get("code")),null);assertEquals("CLOSED",db.queryForObject("SELECT status FROM room WHERE id=?",String.class,rid));
  cmd(admin(),"ADMIN_ROOM_CLOSE",Map.of("roomId",dest),null);
 }
 @Test void concurrentJoinsLeaveExactlyOneMembership() throws Exception {
  String c=extraUser(),d=extraUser(),traveller=extraUser();var one=extraRoom(c);var two=extraRoom(d);
  try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
   var go=new java.util.concurrent.CountDownLatch(1);
   var x=pool.submit(()->{try{go.await();return cmd(traveller,"ROOM_JOIN",Map.of("code",one.get("code")),null);}catch(InterruptedException e){throw new RuntimeException(e);}});
   var y=pool.submit(()->{try{go.await();return cmd(traveller,"ROOM_JOIN",Map.of("code",two.get("code")),null);}catch(InterruptedException e){throw new RuntimeException(e);}});go.countDown();x.get();y.get();
  }
  assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM room_member WHERE user_id=? AND active=TRUE",Integer.class,traveller));assertEquals(accounts.user(traveller).get("current_room"),db.queryForObject("SELECT room_id FROM room_member WHERE user_id=? AND active=TRUE",String.class,traveller));
  for(var room:List.of(one,two))cmd(admin(),"ADMIN_ROOM_CLOSE",Map.of("roomId",room.get("roomId")),null);
 }
 @Test void timeoutChangeAppliesImmediatelyAndPlayingRoomSurvives(){
  String c=extraUser();var room=extraRoom(c);String id=(String)room.get("roomId");
  db.update("UPDATE room SET waiting_since=DATE_SUB(CURRENT_TIMESTAMP(6),INTERVAL 2 MINUTE) WHERE id=?",id);
  var policy=platform.roomPolicy();
  assertThrows(RuleException.class,()->cmd(a,"ADMIN_ROOM_POLICY",Map.of("idleMinutes",1,"version",policy.get("version")),null));
  try{
   cmd(admin(),"ADMIN_ROOM_POLICY",Map.of("idleMinutes",1,"version",policy.get("version")),null);
   assertEquals("CLOSED",db.queryForObject("SELECT status FROM room WHERE id=?",String.class,id));assertNull(accounts.user(c).get("current_room"));assertEquals("PLAYING",db.queryForObject("SELECT status FROM room WHERE id=?",String.class,rid));
   assertThrows(RuleException.class,()->cmd(admin(),"ADMIN_ROOM_POLICY",Map.of("idleMinutes",60,"version",policy.get("version")),null));
  }finally{db.update("UPDATE room_policy SET idle_minutes=60,version=version+1 WHERE id=1");}
 }
 @Test void scheduledExpirationIgnoresRecentActivityAndPreservesHistory(){
  String c=extraUser();var room=extraRoom(c);String id=(String)room.get("roomId");
  db.update("UPDATE room SET waiting_since=DATE_SUB(CURRENT_TIMESTAMP(6),INTERVAL 61 MINUTE) WHERE id=?",id);
  cmd(c,"ROOM_READY",Map.of("ready",true),0L);platform.expireRooms();
  assertEquals("CLOSED",db.queryForObject("SELECT status FROM room WHERE id=?",String.class,id));assertNull(accounts.user(c).get("current_room"));assertNotNull(state());
 }
 @Test void adminCanDissolveAllButOrdinaryUserCannotAndCompletedGamesStayCompleted(){
  assertThrows(RuleException.class,()->cmd(a,"ADMIN_ROOMS_CLOSE_ALL",Map.of("confirmAll",true),null));assertThrows(RuleException.class,()->cmd(admin(),"ADMIN_ROOMS_CLOSE_ALL",Map.of(),null));
  db.update("UPDATE game_instance SET lifecycle='COMPLETED' WHERE id=?",gid);
  String c=extraUser();extraRoom(c);cmd(admin(),"ADMIN_ROOMS_CLOSE_ALL",Map.of("confirmAll",true),null);
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM room WHERE status<>'CLOSED'",Integer.class));assertNull(accounts.user(a).get("current_room"));assertNull(accounts.user(c).get("current_room"));assertEquals("COMPLETED",db.queryForObject("SELECT lifecycle FROM game_instance WHERE id=?",String.class,gid));assertNotNull(state());
 }
 @Test void sessionsExpireAfterThirtyIdleMinutesAndOnlyActivityRenews(){
  String username=(String)accounts.user(a).get("username");String token=(String)accounts.login(Map.of("username",username,"password","Testing123!"),"idle-it").get("token");String key="sports:session:"+json.map(new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]),java.nio.charset.StandardCharsets.UTF_8)).get("jti");
  try{assertTrue(redis.getExpire(key)>1790);redis.expire(key,java.time.Duration.ofSeconds(120));assertEquals(a,accounts.authenticate(token));assertTrue(redis.getExpire(key)<=120);accounts.touch(token);assertTrue(redis.getExpire(key)>1790);redis.delete(key);assertThrows(RuleException.class,()->accounts.authenticate(token));assertThrows(RuleException.class,()->accounts.touch(token));assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));}finally{accounts.logout(token);}
 }

 @Test void druidIsTheActualPoolAndUsesReadCommitted() throws Exception {
  var pool=assertInstanceOf(com.alibaba.druid.pool.DruidDataSource.class,db.getDataSource());
  assertEquals(12,pool.getMaxActive());assertEquals(30000,pool.getMaxWait());
  for(int i=0;i<2;i++)try(var connection=pool.getConnection()){
   assertEquals(java.sql.Connection.TRANSACTION_READ_COMMITTED,connection.getTransactionIsolation());
   try(var statement=connection.createStatement();var result=statement.executeQuery("SELECT @@transaction_isolation")){
    assertTrue(result.next());assertEquals("READ-COMMITTED",result.getString(1));
   }
  }
 }

 @Test void debugExportContainsCompleteHistoryButNoCredentialsAndEnforcesVisibility() throws Exception {
  String admin=db.queryForObject("SELECT id FROM app_user WHERE role='ADMIN' LIMIT 1",String.class);
  assertEquals("FORBIDDEN",assertThrows(RuleException.class,()->platform.debugExport(a,gid)).code);
  String outsider=tx.execute(t->{accounts.mutex();return accounts.create("export_"+UUID.randomUUID().toString().substring(0,8),"Testing123!","外部用户","USER");});
  assertEquals("FORBIDDEN",assertThrows(RuleException.class,()->platform.debugExport(outsider,gid)).code);
  byte[] live=platform.debugExport(admin,gid);assertTrue(live.length>0);
  cmd(a,"ROOM_ABORT",Map.of("reason","保存故障现场"),roomVersion());
  assertEquals("FORBIDDEN",assertThrows(RuleException.class,()->platform.debugExport(a,gid)).code);
  byte[] bytes=platform.debugExport(admin,gid);String text;
  try(var gzip=new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(bytes))){text=new String(gzip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);}
  var export=json.map(text);assertEquals("sports-meet-debug",export.get("format"));var game=(Map<?,?>)export.get("game");assertEquals(gid,game.get("id"));assertFalse(game.containsKey("seed_cipher"));assertEquals(db.queryForObject("SELECT snapshot FROM game_instance WHERE id=?",String.class,gid),game.get("snapshot"));
  for(var table:Map.of("events","game_event","checkpoints","game_checkpoint","randomDraws","game_random_draw","decisions","game_decision").entrySet())assertEquals(db.queryForObject("SELECT COUNT(*) FROM "+table.getValue()+" WHERE game_id=?",Integer.class,gid),((List<?>)export.get(table.getKey())).size());
  assertEquals(2,((List<?>)export.get("members")).size());assertFalse(text.contains("password_hash"));assertFalse(text.contains("Testing123!"));assertFalse(text.contains("integration-test-only-jwt-secret"));assertFalse(text.contains("refreshToken"));
 }
}
