package com.sports.platform;
import com.sports.game.SpeechSettings;
import com.sports.domain.RuleException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.jwt.secret=integration-test-only-jwt-secret-32-bytes-minimum",
 "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/sports_meet_it?createDatabaseIfNotExist=true&connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false",
 "app.seed-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","spring.task.scheduling.enabled=false","debug=false","logging.level.org.springframework=ERROR"})
@Transactional
class RoleConfigurationTest {
 @Autowired Json json;@Autowired Accounts accounts;@Autowired PlatformService platform;@Autowired SpeechSettings settings;@Autowired JdbcTemplate db;
 Object command(String user,String type,Map<String,Object> p){return platform.handle(user,UUID.randomUUID().toString(),type,p,null);}
 String user(String role){return accounts.create("role_"+UUID.randomUUID().toString().substring(0,8),"Testing123!","角色测试",role);}
 Map<String,Object> create(String user){return PlatformService.map(command(user,"ROOM_CREATE",Map.of("name","配置快照测试")));}
 @Test void changesOnlyApplyToRoomsCreatedAfterSaveAndSurviveReinitialization(){
  accounts.mutex();String admin=user("ADMIN"),first=user("USER"),second=user("USER");
  String oldId=(String)create(first).get("roomId");var before=settings.forRoom(oldId);
  var catalog=settings.catalog();var roles=settings.roles();roles.getFirst().put("name","新版炼金术士");roles.getFirst().put("description","新版技能说明");
  command(admin,"ROLE_SAVE",Map.of("version",catalog.get("version"),"roles",roles));
  var speech=settings.read();var lines=PlatformService.map(speech.get("roles"));lines.put("ALCHEMIST",Map.of("self","自己发动","other","别人发动","trip","摔倒了"));
  command(admin,"SPEECH_SAVE",Map.of("version",speech.get("version"),"roles",lines));
  String newId=(String)create(second).get("roomId");
  assertEquals(before,settings.forRoom(oldId));assertEquals(before,platform.sync(first).get("presentation"));
  var catalogView=(List<?>)platform.read(first,"CATALOG",Map.of());assertEquals(before.get("roles"),PlatformService.map(catalogView.getFirst()).get("roles"));
  assertEquals("新版炼金术士",settings.roles().getFirst().get("name"));assertEquals(json.hash(settings.snapshot()),json.hash(settings.forRoom(newId)));
  var latest=settings.snapshot();settings.run(null);assertEquals(latest,settings.snapshot());assertEquals(before,settings.forRoom(oldId));
  // Late joiners still receive the room's creation snapshot.
  String late=user("USER");command(late,"ROOM_JOIN",Map.of("code",db.queryForObject("SELECT code FROM room WHERE id=?",String.class,oldId)));
  assertEquals(before,platform.sync(late).get("presentation"));
  assertThrows(RuleException.class,()->command(admin,"ROLE_SAVE",Map.of("version",catalog.get("version"),"roles",roles)));
 }
 @Test void unauthorizedEditsAreRejected(){accounts.mutex();String ordinary=user("USER");var c=settings.catalog();assertThrows(RuleException.class,()->command(ordinary,"ROLE_SAVE",c));assertThrows(RuleException.class,()->command(ordinary,"SPEECH_SAVE",settings.read()));}
 @Test void invalidRoleInputDoesNotChangeDatabase(){accounts.mutex();String admin=user("ADMIN");var original=settings.snapshot();var roles=settings.roles();roles.getFirst().put("name"," ");assertThrows(RuleException.class,()->command(admin,"ROLE_SAVE",Map.of("version",settings.catalog().get("version"),"roles",roles)));assertEquals(original,settings.snapshot());}
 @Test void missingRoleIsNeverRegeneratedFromCode(){
  accounts.mutex();db.update("DELETE FROM role_definition WHERE id='ALCHEMIST'");
  assertThrows(IllegalStateException.class,()->settings.run(null));
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM role_definition WHERE id='ALCHEMIST'",Integer.class));
 }
 @Test void displayMetadataIsReadOnlyFromDatabase(){
  accounts.mutex();db.update("UPDATE role_definition SET original_name='数据库旧名称',nature='M' WHERE id='ALCHEMIST'");
  var role=settings.roles().stream().filter(r->r.get("id").equals("ALCHEMIST")).findFirst().orElseThrow();
  assertEquals("数据库旧名称",role.get("originalName"));assertEquals("M",role.get("nature"));
 }

 @Test void loserSpeechMigrationUpgradesDefaultsButPreservesCustomTextAndRoomSnapshot() throws Exception {
  accounts.mutex();
  db.update("UPDATE role_definition SET speech_self='看我的！',speech_other='我也来啦！' WHERE id='LOVEABLE_LOSER'");
  String room=(String)create(user("USER")).get("roomId");var before=settings.forRoom(room);
  String sql=new org.springframework.core.io.ClassPathResource("db/migration/V8__loveable_loser_speech.sql").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
  for(String statement:sql.split(";"))if(!statement.isBlank())db.execute(statement);
  assertEquals("我好可怜",db.queryForObject("SELECT speech_self FROM role_definition WHERE id='LOVEABLE_LOSER'",String.class));
  assertEquals("我好可怜",db.queryForObject("SELECT speech_other FROM role_definition WHERE id='LOVEABLE_LOSER'",String.class));
  assertEquals(before,settings.forRoom(room));
  db.update("UPDATE role_definition SET speech_self='管理员台词',speech_other='' WHERE id='LOVEABLE_LOSER'");
  for(String statement:sql.split(";"))if(!statement.isBlank())db.execute(statement);
  assertEquals("管理员台词",db.queryForObject("SELECT speech_self FROM role_definition WHERE id='LOVEABLE_LOSER'",String.class));
  assertEquals("",db.queryForObject("SELECT speech_other FROM role_definition WHERE id='LOVEABLE_LOSER'",String.class));
 }

 @Test void assetNameCorrectionPreservesAdministratorNameAndRoomSnapshot() throws Exception {
  accounts.mutex();db.update("UPDATE role_definition SET name='芭芭雅嗄',original_name='芭芭雅嗄' WHERE id='BABA_YAGA'");
  String room=(String)create(user("USER")).get("roomId");var before=settings.forRoom(room);
  String sql=new org.springframework.core.io.ClassPathResource("db/migration/V9__baba_yaga_asset_spelling.sql").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
  for(String statement:sql.split(";"))if(!statement.isBlank())db.execute(statement);
  assertEquals("芭芭雅嘎",db.queryForObject("SELECT name FROM role_definition WHERE id='BABA_YAGA'",String.class));
  assertEquals("芭芭雅嗄",db.queryForObject("SELECT original_name FROM role_definition WHERE id='BABA_YAGA'",String.class));
  assertEquals(before,settings.forRoom(room));
  db.update("UPDATE role_definition SET name='管理员改名' WHERE id='BABA_YAGA'");
  for(String statement:sql.split(";"))if(!statement.isBlank())db.execute(statement);
  assertEquals("管理员改名",db.queryForObject("SELECT name FROM role_definition WHERE id='BABA_YAGA'",String.class));
 }

}
