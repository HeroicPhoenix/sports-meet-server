package com.sports.platform;
import com.sports.domain.RuleException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.jwt.secret=integration-test-only-jwt-secret-32-bytes-minimum",
 "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/sports_meet_it?createDatabaseIfNotExist=true&connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false",
 "app.seed-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","spring.task.scheduling.enabled=false","debug=false","logging.level.org.springframework=ERROR"})
@Transactional
class RegistrationTest {
 @Autowired Accounts accounts;@Autowired PlatformService platform;@Autowired JdbcTemplate db;@Autowired TransactionTemplate tx;
 String admin(){return db.queryForObject("SELECT id FROM app_user WHERE role='ADMIN' LIMIT 1",String.class);}
 String name(){return "reg_"+UUID.randomUUID().toString().substring(0,8);}
 Map<String,Object> input(String name,String code){return Map.of("username",name,"password","Testing123!","nickname",name,"registrationCode",code);}
 void policy(boolean enabled,boolean code){accounts.mutex();db.update("UPDATE registration_policy SET enabled=?,code_required=? WHERE id=1",enabled,code);}
 @SuppressWarnings("unchecked") String code(){return ((List<String>)((Map<?,?>)accounts.generateRegistrationCodes(admin(),Map.of("count",1))).get("codes")).getFirst();}
 @Test void closedRegistrationBlocksEvenValidCodeButAdminCanCreate(){policy(false,true);String code=code();assertEquals("REGISTRATION_CLOSED",assertThrows(RuleException.class,()->accounts.register(input(name(),code),name())).code);assertNull(db.queryForObject("SELECT used_by FROM registration_code WHERE code=?",String.class,code));assertNotNull(accounts.create(name(),"Testing123!","管理员创建","USER"));}
 @Test void failedRegistrationDoesNotConsumeAndSuccessfulRegistrationRecordsUserAndTime(){policy(true,true);String code=code(),taken=name();accounts.create(taken,"Testing123!","existing","USER");assertThrows(RuleException.class,()->accounts.register(input(taken,code),name()));assertNull(db.queryForObject("SELECT used_by FROM registration_code WHERE code=?",String.class,code));}
 @Test void consumesCodeAndRejectsReuse(){policy(true,true);String code=code();String id=accounts.register(input(name(),code.toLowerCase(Locale.ROOT)),name());var row=db.queryForMap("SELECT * FROM registration_code WHERE code=?",code);assertEquals(id,row.get("used_by"));assertNotNull(row.get("used_at"));
  var listed=(Map<?,?>)accounts.registrationCodes(admin(),Map.of("status","used"));
  var visible=((List<Map<String,Object>>)listed.get("items")).stream().filter(r->r.get("code").equals(code)).findFirst().orElseThrow();
  assertTrue(Math.abs(System.currentTimeMillis()-((Number)visible.get("used_at")).longValue())<10000);
  assertEquals("INVALID_REGISTRATION_CODE",assertThrows(RuleException.class,()->accounts.register(input(name(),code),name())).code);}
 @Test void authorizationBoundsVersionAndIdempotency(){policy(true,false);String ordinary=accounts.create(name(),"Testing123!","ordinary","USER");assertThrows(RuleException.class,()->platform.read(ordinary,"REGISTRATION_CODES",Map.of()));assertThrows(RuleException.class,()->accounts.generateRegistrationCodes(ordinary,Map.of("count",1)));assertThrows(RuleException.class,()->accounts.generateRegistrationCodes(admin(),Map.of("count",501)));assertThrows(RuleException.class,()->accounts.generateRegistrationCodes(admin(),Map.of("count",1.5)));String command=UUID.randomUUID().toString();Object first=platform.handle(admin(),command,"REGISTRATION_CODES_GENERATE",Map.of("count",3),null);assertEquals(first,platform.handle(admin(),command,"REGISTRATION_CODES_GENERATE",Map.of("count",3),null));var p=new HashMap<>(accounts.registrationPolicy());p.put("codeRequired",true);accounts.saveRegistrationPolicy(admin(),p);assertThrows(RuleException.class,()->accounts.saveRegistrationPolicy(admin(),p));}
 @Test void openRegistrationDoesNotConsumeOptionalCode(){policy(true,false);String code=code();assertNotNull(accounts.register(input(name(),code),name()));assertNull(db.queryForObject("SELECT used_by FROM registration_code WHERE code=?",String.class,code));}
 @Test @Transactional(propagation=Propagation.NOT_SUPPORTED) void concurrentRegistrationHasExactlyOneWinner() throws Exception {
  var before=accounts.registrationPolicy();String[] names={name(),name()};String code=tx.execute(t->{policy(true,true);return code();});
  try(var pool=Executors.newFixedThreadPool(2)){
   var gate=new CountDownLatch(1);List<Future<Boolean>> futures=new ArrayList<>();
   for(String name:names)futures.add(pool.submit(()->{gate.await();try{accounts.register(input(name,code),name);return true;}catch(RuleException e){assertEquals("INVALID_REGISTRATION_CODE",e.code);return false;}}));
   gate.countDown();int winners=0;for(var f:futures)if(f.get(20,TimeUnit.SECONDS))winners++;assertEquals(1,winners);
   assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM app_user WHERE username IN (?,?)",Integer.class,names[0],names[1]));
  }finally{tx.executeWithoutResult(t->{accounts.mutex();db.update("DELETE FROM registration_code WHERE code=?",code);db.update("DELETE FROM app_user WHERE username IN (?,?)",names[0],names[1]);db.update("UPDATE registration_policy SET enabled=?,code_required=?,version=? WHERE id=1",before.get("enabled"),before.get("codeRequired"),before.get("version"));});}
 }
}
