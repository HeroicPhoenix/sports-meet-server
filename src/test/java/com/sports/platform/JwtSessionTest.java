package com.sports.platform;
import com.sports.domain.RuleException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.util.*;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "app.jwt.secret=integration-test-only-jwt-secret-32-bytes-minimum",
 "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/sports_meet_it?createDatabaseIfNotExist=true&connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false",
 "app.seed-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","spring.task.scheduling.enabled=false","debug=false","logging.level.org.springframework=ERROR"})
@Transactional
class JwtSessionTest {
 @Autowired Accounts accounts;@Autowired JwtTokens jwt;@Autowired JdbcTemplate db;@Autowired StringRedisTemplate redis;
 @Test void renewalDoesNotExtendIdleAndAllTokensShareRevocation(){
  accounts.mutex();String name="jwt_"+UUID.randomUUID().toString().substring(0,8),id=accounts.create(name,"Testing123!","JWT测试","USER");
  var login=accounts.login(Map.of("username",name,"password","Testing123!"),"jwt-test");String token=(String)login.get("token"),refresh=(String)login.get("refreshToken"),key="sports:session:"+jwt.parse(token).session();
  try{
   assertEquals(id,accounts.authenticate(token));assertTrue(redis.getExpire(key)>1790);assertFalse(redis.opsForValue().get(key).contains(refresh));
   redis.expire(key,Duration.ofSeconds(120));var renewed=accounts.refresh(refresh);String next=(String)renewed.get("token");assertEquals(id,accounts.authenticate(next));assertTrue(redis.getExpire(key)<=120);
   assertThrows(RuleException.class,()->accounts.refresh(refresh.substring(0,37)+"A".repeat(43)));
   String record=redis.opsForValue().get(key);
   redis.opsForValue().set(key,record.replace(jwt.keyVersion(),"old-signing-key"),Duration.ofSeconds(120));
   assertThrows(RuleException.class,()->accounts.authenticate(next));assertThrows(RuleException.class,()->accounts.refresh(refresh));
   redis.opsForValue().set(key,record,Duration.ofSeconds(120));
   accounts.touch(next);assertTrue(redis.getExpire(key)>1790);
   accounts.logout(token);assertThrows(RuleException.class,()->accounts.authenticate(next));assertThrows(RuleException.class,()->accounts.refresh(refresh));assertThrows(RuleException.class,()->accounts.touch(next));assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
  }finally{redis.delete(key);}
 }
 @Test void disabledChangedPasswordAndIdleSessionCannotRefresh(){
  accounts.mutex();String name="jwt_"+UUID.randomUUID().toString().substring(0,8),id=accounts.create(name,"Testing123!","JWT测试","USER");
  var login=accounts.login(Map.of("username",name,"password","Testing123!"),"jwt-test");String token=(String)login.get("token"),refresh=(String)login.get("refreshToken"),key="sports:session:"+jwt.parse(token).session();
  try{
   db.update("UPDATE app_user SET enabled=FALSE WHERE id=?",id);assertThrows(RuleException.class,()->accounts.authenticate(token));assertThrows(RuleException.class,()->accounts.refresh(refresh));
   db.update("UPDATE app_user SET enabled=TRUE,auth_version=auth_version+1 WHERE id=?",id);assertThrows(RuleException.class,()->accounts.authenticate(token));assertThrows(RuleException.class,()->accounts.refresh(refresh));
   db.update("UPDATE app_user SET auth_version=auth_version-1 WHERE id=?",id);redis.delete(key);assertThrows(RuleException.class,()->accounts.refresh(refresh));assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
  }finally{redis.delete(key);}
 }
 @Test void rememberedSessionHasFixedThirtyDayLifetimeAndStillRevokes(){
  accounts.mutex();String name="remember_"+UUID.randomUUID().toString().substring(0,8);accounts.create(name,"Testing123!","记住登录","USER");
  var login=accounts.login(Map.of("username",name,"password","Testing123!","rememberMe",true),"remember-test");String token=(String)login.get("token"),refresh=(String)login.get("refreshToken"),key="sports:session:"+jwt.parse(token).session();
  try{assertTrue(redis.getExpire(key)>29*86400);assertTrue(((Number)login.get("rememberUntil")).longValue()>System.currentTimeMillis()+29*86400000L);
   redis.expire(key,Duration.ofSeconds(120));accounts.touch(token);assertTrue(redis.getExpire(key)<=120);assertEquals(login.get("rememberUntil"),accounts.refresh(refresh).get("rememberUntil"));
   accounts.logout(token);assertThrows(RuleException.class,()->accounts.refresh(refresh));
  }finally{redis.delete(key);}
 }
}
